package dev.deadlockmc.platform;

import java.util.*;

/** Server-thread-owned, deterministic match aggregate. No wall-clock time, Minecraft or static game state. */
public final class MatchEngine {
    public enum Phase { LOBBY, RUNNING, FINISHED }
    public static final int CAPACITY = 6, STARTING_SOULS = 600;
    public static final int MAX_SOULS = 2_000_000;
    public static final int SCHEMA = 1;
    public record Member(UUID id, int team, String hero, int souls, int earned, int kills, int deaths, long reviveAt, boolean bot) {
        public int level() { return MatchProgression.level(earned); }
        public boolean down(long tick) { return reviveAt > tick; }
    }
    public record Snapshot(int schema, Phase phase, long tick, int winner, long round, List<Member> roster) {
        public Snapshot { roster = List.copyOf(roster); }
    }

    private Phase phase = Phase.LOBBY;
    private long tick, round;
    private int winner = -1;
    private final Map<UUID, Member> roster = new LinkedHashMap<>();
    private boolean dirty;

    public Phase phase() { return phase; }
    public long tick() { return tick; }
    public long round() { return round; }
    public int winner() { return winner; }
    public Collection<Member> members() { return Collections.unmodifiableCollection(roster.values()); }
    public Member member(UUID id) { return roster.get(id); }
    public int size(int team) { return (int)roster.values().stream().filter(m -> m.team == team).count(); }
    public boolean takeDirty() { boolean old=dirty; dirty=false; return old; }
    public boolean playing() { return phase == Phase.RUNNING; }
    public static boolean validHero(String id) { return id != null && id.matches("[a-z][a-z0-9_]{0,47}"); }

    public boolean join(UUID id, int side, String hero, boolean bot) {
        if(id == null || phase == Phase.FINISHED || side < 0 || side > 1 || !validHero(hero)) return false;
        Member old=roster.get(id);
        if(old != null) return old.team == side && old.bot == bot;
        if(size(side) >= CAPACITY) return false;
        roster.put(id,new Member(id,side,hero,STARTING_SOULS,0,0,0,0,bot)); dirty=true; return true;
    }
    public int nextTeam() { return size(0) <= size(1) ? 0 : 1; }
    public boolean leave(UUID id) { if(roster.remove(id)==null) return false; dirty=true; return true; }
    public boolean pick(UUID id, String hero) {
        Member m=roster.get(id);
        if(m==null || !validHero(hero) || phase!=Phase.LOBBY) return false;
        roster.put(id,new Member(id,m.team,hero,m.souls,m.earned,m.kills,m.deaths,m.reviveAt,m.bot)); dirty=true; return true;
    }
    public boolean start() { return start(false); }
    public boolean startExhibition() { return start(true); }
    private boolean start(boolean allowEmpty) {
        if(phase != Phase.LOBBY || (!allowEmpty && roster.isEmpty())) return false;
        phase=Phase.RUNNING; tick=0; winner=-1; round++; dirty=true; return true;
    }
    public void advance() {
        if(!playing()) return;
        ++tick;
        // Passive income is deliberately infrequent and deterministic. Active last hits remain important.
        if(tick % 100 == 0) { for(UUID id: List.copyOf(roster.keySet())) credit(id, 4); }
        if(tick % 20 == 0) dirty=true;
    }
    public boolean win(int team) {
        if(!playing() || (team!=0 && team!=1)) return false;
        phase=Phase.FINISHED; winner=team; dirty=true; return true;
    }
    public void reset() { roster.clear(); tick=0; winner=-1; phase=Phase.LOBBY; dirty=true; }
    public boolean credit(UUID id, int amount) {
        Member m=roster.get(id);
        if(m==null || amount<=0 || !playing()) return false;
        roster.put(id,new Member(id,m.team,m.hero,boundedPlus(m.souls,amount),boundedPlus(m.earned,amount),m.kills,m.deaths,m.reviveAt,m.bot)); dirty=true; return true;
    }
    private static int boundedPlus(int a, int b) { return (int)Math.min((long)MAX_SOULS,(long)a+b); }
    public boolean refund(UUID id,int amount) {
        Member m=roster.get(id);
        if(m==null || amount<=0 || !playing()) return false;
        roster.put(id,new Member(id,m.team,m.hero,boundedPlus(m.souls,amount),m.earned,m.kills,m.deaths,m.reviveAt,m.bot)); dirty=true; return true;
    }
    public boolean debit(UUID id,int amount) {
        Member m=roster.get(id);
        if(m==null || amount<=0 || amount>m.souls || !playing()) return false;
        roster.put(id,new Member(id,m.team,m.hero,m.souls-amount,m.earned,m.kills,m.deaths,m.reviveAt,m.bot)); dirty=true; return true;
    }
    /** Returns the new revive tick or -1 on replay/invalid death. Non-hero objectives never call this. */
    public long death(UUID victim,UUID killer){return death(victim,killer,false);}
    public long death(UUID victim, UUID killer, boolean rejuvenated) {
        Member m=roster.get(victim);
        if(m==null || !playing() || m.down(tick)) return -1;
        long duration=Math.min(600L,100L+20L*(m.level()-1));
        long revive=tick+(rejuvenated?60:duration);
        roster.put(victim,new Member(victim,m.team,m.hero,m.souls,m.earned,m.kills,m.deaths+(rejuvenated?0:1),revive,m.bot));
        Member k=roster.get(killer);
        if(!rejuvenated && k!=null && k.team!=m.team) {
            roster.put(k.id,new Member(k.id,k.team,k.hero,k.souls,k.earned,k.kills+1,k.deaths,k.reviveAt,k.bot));
            credit(k.id,150 + 10*m.level());
        }
        dirty=true; return revive;
    }
    public Snapshot snapshot() { return new Snapshot(SCHEMA,phase,tick,winner,round,List.copyOf(roster.values())); }
    public static MatchEngine load(Snapshot s) {
        if(s.schema()!=SCHEMA || s.phase()==null || s.tick()<0 || s.round()<0 || s.roster().size()>2*CAPACITY ||
                (s.phase()==Phase.FINISHED ? s.winner()<0 || s.winner()>1 : s.winner()!=-1))
            throw new IllegalArgumentException("Invalid match snapshot header");
        MatchEngine g=new MatchEngine();
        for(Member m:s.roster()) {
            if(m==null || m.id==null || !validHero(m.hero) || m.team<0 || m.team>1 || g.size(m.team)>=CAPACITY ||
                    m.souls<0 || m.souls>MAX_SOULS || m.earned<0 || m.earned>MAX_SOULS || m.kills<0 ||
                    m.deaths<0 || m.reviveAt<0 || g.roster.putIfAbsent(m.id,m)!=null)
                throw new IllegalArgumentException("Invalid roster in match snapshot");
        }
        g.phase=s.phase; g.tick=s.tick; g.winner=s.winner; g.round=s.round;
        return g;
    }
}
