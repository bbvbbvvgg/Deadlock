package dev.deadlockmc.platform;

import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.entity.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.world.*;
import org.slf4j.*;
import java.util.*;

/** One match per server, strictly confined to a dedicated dimension and enrolled heroes. */
public final class ArenaServer implements MatchAccess {
    static final Logger LOG=LoggerFactory.getLogger("deadlockmc");
    public static final RegistryKey<World> ARENA=RegistryKey.of(RegistryKeys.WORLD,new Identifier("deadlockmc","cursed_apple"));
    private MinecraftServer server;
    private SavedMatch state;
    private final Map<UUID,Integer> npcs=new HashMap<>();
    private final Set<UUID> waiting=new HashSet<>();
    private int finishTicks;
    private long ticks;
    public void install() {
        ServerLifecycleEvents.SERVER_STARTED.register(this::bind);
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{if(state!=null){state.markDirty();} });
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{npcs.clear();waiting.clear();state=null;server=null;});
        ServerTickEvents.END_SERVER_TICK.register(this::advance);
        ServerPlayConnectionEvents.JOIN.register((h,sender,s)->onJoin(h.player));
        ServerLivingEntityEvents.ALLOW_DEATH.register((who,src,amount)->beforeDeath(who,src));
        ServerLivingEntityEvents.AFTER_DEATH.register((who,src)->{
            if(state!=null && world()!=null && who.getWorld()==world() && state.game.playing()){
                MatchEngine.Member m=state.game.member(who.getUuid());
                if(m!=null && m.bot())recordDeath(who,src);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->ArenaCommands.install(dispatcher,this));
    }
    private void bind(MinecraftServer s) {
        server=s; npcs.clear();waiting.clear();ticks=0;finishTicks=0;
        state=s.getOverworld().getPersistentStateManager().getOrCreate(SavedMatch::read,SavedMatch::new,"deadlockmc_match_v1");
        if(state.game.playing()){
            if(world()==null){LOG.error("Saved match dimension no longer available; ending round without touching overworld.");stop();}
            else {Services.find(WorldHooks.class).ifPresent(r->r.onMatchStart(world()));}
        }
        LOG.info("Deadlock match: phase={} round={} roster={} arena={}",phase(),roundId(),state.game.members().size(),world()!=null);
    }
    public MatchEngine.Phase phase(){return state==null?MatchEngine.Phase.LOBBY:state.game.phase();}
    @Override public boolean active(){return state!=null && state.game.playing();}
    @Override public long tick(){return state==null?0:state.game.tick();}
    @Override public long roundId(){return state==null?0:state.game.round();}
    @Override public ServerWorld world(){return server==null?null:server.getWorld(ARENA);}
    private MatchEngine.Member member(LivingEntity e){return state==null||e==null?null:state.game.member(e.getUuid());}
    @Override public boolean participant(LivingEntity e){
        MatchEngine.Member m=member(e);return active() && m!=null && e.getWorld()==world() && e.isAlive() && !m.down(tick());
    }
    @Override public int team(LivingEntity e){
        if(e==null || state==null || e.getWorld()!=world())return -1;
        var m=member(e);return m!=null?m.team():npcs.getOrDefault(e.getUuid(),-1);
    }
    @Override public String hero(LivingEntity e){var m=member(e);return m==null?"":m.hero();}
    public Collection<String> heroes(){return Services.find(HeroCatalog.class).map(HeroCatalog::ids).orElse(List.of("abrams"));}
    boolean validHero(String id){return MatchEngine.validHero(id) && heroes().contains(id);}
    @Override public boolean selectHero(LivingEntity e,String id){
        if(!validHero(id) || state==null || !state.game.pick(e.getUuid(),id))return false;
        state.markDirty();if(e instanceof ServerPlayerEntity p)sync(p);return true;
    }
    @Override public int souls(LivingEntity e){var m=member(e);return m==null?0:m.souls();}
    @Override public boolean spendSouls(LivingEntity e,int n){return participant(e) && state.game.debit(e.getUuid(),n);}
    @Override public void refundSouls(LivingEntity e,int n){if(participant(e))state.game.refund(e.getUuid(),n);}
    @Override public void addSouls(LivingEntity e,int n){if(participant(e))state.game.credit(e.getUuid(),n);}
    @Override public int level(LivingEntity e){var m=member(e);return m==null?1:m.level();}
    @Override public int abilityPoints(LivingEntity e){var m=member(e);return m==null?0:Math.max(0,MatchProgression.totalAbilityPoints(m.earned())-state.spentPoints.getOrDefault(m.id(),0));}
    @Override public boolean spendAbilityPoints(LivingEntity e,int n){
        if(!participant(e)||n<=0||n>abilityPoints(e))return false;
        state.spentPoints.merge(e.getUuid(),n,Integer::sum);state.markDirty();return true;
    }
    @Override public void registerBot(LivingEntity e,int team,String id){
        if(e!=null && active() && e.getWorld()==world() && validHero(id) && state.game.join(e.getUuid(),team,id,true))state.markDirty();
    }
    @Override public void registerNpc(LivingEntity e,int team){if(e!=null && active() && e.getWorld()==world() && team>=-1 && team<=1)npcs.put(e.getUuid(),team);}
    @Override public void unregisterActor(LivingEntity e){
        if(e==null)return;npcs.remove(e.getUuid());var p=member(e);if(p!=null&&p.bot()){state.game.leave(p.id());state.spentPoints.remove(p.id());state.markDirty();}
    }
    @Override public Collection<LivingEntity> participants(){
        if(!active() || world()==null)return List.of();
        List<LivingEntity> out=new ArrayList<>();for(var p:state.game.members()){
            Entity e=world().getEntity(p.id());if(e instanceof LivingEntity le && participant(le))out.add(le);
        }return List.copyOf(out);
    }

    private void stashOnce(ServerPlayerEntity p) {
        UUID id=p.getUuid();if(state.stashes.containsKey(id))return;
        // Return any carried cursor stack to the old inventory before taking its snapshot.
        p.closeHandledScreen();
        state.stashes.put(id,PlayerStash.capture(p));
        state.returns.put(id,new SavedMatch.Destination(p.getWorld().getRegistryKey().getValue().toString(),p.getX(),p.getY(),p.getZ(),p.getYaw(),p.getPitch()));
        state.markDirty();PlayerStash.enter(p);
    }
    private void sendToBase(ServerPlayerEntity p,int t) {
        ServerWorld arena=world();if(arena==null)return;
        BlockPos pos=Services.find(SpawnProvider.class).map(r->r.spawn(t)).orElse(new BlockPos(0,81,t==0?-100:100));
        arena.getChunk(pos);p.teleport(arena,pos.getX()+.5,pos.getY(),pos.getZ()+.5,t==0?0:180,0);
        p.setVelocity(0,0,0);p.fallDistance=0;p.setFireTicks(0);
    }
    private void respawn(ServerPlayerEntity p,int team) {
        ServerWorld arena=world();var pos=state.rejuvenations.remove(p.getUuid());boolean placed=false;
        if(arena!=null && pos!=null && ARENA.getValue().toString().equals(pos.world()) && Double.isFinite(pos.x()) && Double.isFinite(pos.y()) && Double.isFinite(pos.z())){
            var foot=BlockPos.ofFloored(pos.x(),pos.y(),pos.z());
            if(!arena.isOutOfHeightLimit(foot)&&arena.getWorldBorder().contains(foot)&&arena.isChunkLoaded(foot)){
                var body=p.getDimensions(EntityPose.STANDING).getBoxAt(pos.x(),pos.y(),pos.z());
                // Never revive in lava, a solid block, or over the void. Ground may have changed during the wait.
                boolean floor=false;for(int d=0;d<4;d++){var below=foot.down(d+1);if(!arena.getBlockState(below).getCollisionShape(arena,below).isEmpty()){floor=true;break;}}
                if(floor && !arena.getFluidState(foot).isIn(FluidTags.LAVA) && arena.isSpaceEmpty(p,body)){
                    p.teleport(arena,pos.x(),pos.y(),pos.z(),pos.yaw(),pos.pitch());placed=true;
                }
            }
        }
        if(!placed)sendToBase(p,team);p.setVelocity(0,0,0);p.fallDistance=0;p.setFireTicks(0);
        p.changeGameMode(GameMode.ADVENTURE);p.setHealth(p.getMaxHealth());p.timeUntilRegen=40;state.markDirty();
    }
    private void enter(ServerPlayerEntity p) {
        var m=member(p);if(m==null)return;
        stashOnce(p);sendToBase(p,m.team());
        if(m.down(tick())){waiting.add(m.id());p.changeGameMode(GameMode.SPECTATOR);}
        else {p.changeGameMode(GameMode.ADVENTURE);p.setHealth(p.getMaxHealth());}
        sync(p);
    }
    private void restore(ServerPlayerEntity p) {
        var id=p.getUuid();var backup=state.stashes.get(id);var pos=state.returns.get(id);
        if(backup==null && pos==null){sync(p);return;}
        if(pos!=null){
            Identifier name=Identifier.tryParse(pos.world());ServerWorld dest=name==null?null:server.getWorld(RegistryKey.of(RegistryKeys.WORLD,name));
            if(dest!=null)p.teleport(dest,pos.x(),pos.y(),pos.z(),pos.yaw(),pos.pitch());
            else {dest=server.getOverworld();BlockPos sp=dest.getSpawnPos();p.teleport(dest,sp.getX()+.5,sp.getY()+1,sp.getZ()+.5,0,0);}
        }
        if(backup!=null)PlayerStash.restore(p,backup);
        state.stashes.remove(id);state.returns.remove(id);state.rejuvenations.remove(id);waiting.remove(id);state.markDirty();sync(p);
    }
    private void onJoin(ServerPlayerEntity p) {
        if(state==null)return;var m=member(p);
        if(active() && m!=null){
            // Preserve location and damage on reconnect. Disconnect must not provide a free fountain.
            if(!state.stashes.containsKey(p.getUuid())||p.getWorld()!=world())enter(p);
            else if(m.down(tick())){waiting.add(m.id());p.changeGameMode(GameMode.SPECTATOR);sync(p);}
            else {if(p.isSpectator())respawn(p,m.team());sync(p);}
        } else if(state.stashes.containsKey(p.getUuid()))restore(p);else sync(p);
    }
    public boolean join(ServerPlayerEntity p,int t,String hero) {
        if(state==null || state.game.phase()==MatchEngine.Phase.FINISHED || !validHero(hero))return false;
        if(t!=0 && t!=1)return false;
        if(member(p)!=null)return member(p).team()==t;
        if(active() && world()==null)return false;
        if(state.game.size(t)>=MatchEngine.CAPACITY){
            var replacement=state.game.members().stream().filter(m->m.team()==t&&m.bot()).findFirst().orElse(null);
            if(replacement==null)return false;
            state.game.leave(replacement.id());state.spentPoints.remove(replacement.id());
            Entity e=world()==null?null:world().getEntity(replacement.id());if(e!=null)e.discard();
        }
        if(!state.game.join(p.getUuid(),t,hero,false))return false;
        state.markDirty();if(active())enter(p);else sync(p);return true;
    }
    public int nextTeam(){
        if(state==null)return 0;long a=state.game.members().stream().filter(p->!p.bot()&&p.team()==0).count(),b=state.game.members().stream().filter(p->!p.bot()&&p.team()==1).count();
        return a<=b?0:1;
    }
    public boolean leave(ServerPlayerEntity p){
        if(state==null||!state.game.leave(p.getUuid()))return false;state.spentPoints.remove(p.getUuid());state.markDirty();restore(p);
        if(active() && state.game.members().stream().noneMatch(m->!m.bot()))stop();return true;
    }
    public boolean start() { return start(false); }
    public boolean start(boolean exhibition) {
        ServerWorld arena=world();if(state==null || arena==null || !(exhibition?state.game.startExhibition():state.game.start()))return false;
        npcs.clear();waiting.clear();finishTicks=0;
        try {
            Services.find(WorldHooks.class).ifPresent(w->w.onMatchStart(arena));
            for(var p:server.getPlayerManager().getPlayerList())if(member(p)!=null)enter(p);
            announce("match started: the hidden king vs the archmother");state.markDirty();return true;
        }catch(RuntimeException problem){LOG.error("Arena start failed; rolling back round",problem);stop();return false;}
    }
    @Override public void win(int t){
        if(state==null||!state.game.win(t))return;state.markDirty();finishTicks=0;announce((t==0?"the hidden king":"the archmother")+" wins!");for(var p:server.getPlayerManager().getPlayerList())if(member(p)!=null){p.changeGameMode(GameMode.SPECTATOR);sync(p);}
    }
    public void stop(){
        if(state==null)return;
        ServerWorld arena=world();boolean hadRound=phase()!=MatchEngine.Phase.LOBBY;
        try { if(hadRound && arena!=null)Services.find(WorldHooks.class).ifPresent(w->w.onMatchStop(arena)); }
        finally {
            state.game.reset();state.spentPoints.clear();state.rejuvenations.clear();npcs.clear();waiting.clear();finishTicks=0;
            for(var p:server.getPlayerManager().getPlayerList())if(state.stashes.containsKey(p.getUuid()))restore(p);
            state.markDirty();
        }
    }
    private static UUID attackerId(DamageSource s){return s.getAttacker() instanceof LivingEntity a?a.getUuid():null;}
    @Override public long respawnTicksRemaining(LivingEntity actor){var m=member(actor);return m==null||!active()?0:Math.max(0,m.reviveAt()-tick());}
    private long recordDeath(LivingEntity victim,DamageSource cause){
        var m=member(victim);if(!active()||m==null||m.down(tick())||victim.getWorld()!=world())return -1;
        boolean quick=Services.find(ObjectiveProgress.class).map(x->x.consumeRejuvenation(victim)).orElse(false);
        long at=state.game.death(m.id(),attackerId(cause),quick);
        if(at>=0){if(quick && victim instanceof ServerPlayerEntity)state.rejuvenations.put(m.id(),new SavedMatch.Destination(ARENA.getValue().toString(),victim.getX(),victim.getY(),victim.getZ(),victim.getYaw(),victim.getPitch()));state.markDirty();}return at;
    }
    private boolean beforeDeath(LivingEntity who,DamageSource cause){
        if(!(who instanceof ServerPlayerEntity p)||!active()||who.getWorld()!=world())return true;
        var m=member(p);if(m==null)return true;
        long at=recordDeath(p,cause);if(at<0 && !m.down(tick()))return true;
        p.setHealth(Math.max(1,p.getMaxHealth()));p.setAbsorptionAmount(0);p.clearStatusEffects();p.setFireTicks(0);
        p.changeGameMode(GameMode.SPECTATOR);if(!state.rejuvenations.containsKey(m.id()))sendToBase(p,m.team());waiting.add(p.getUuid());sync(p);state.markDirty();
        p.sendMessage(Text.translatable("ui.deadlockmc.platform.respawn_in",Math.max(1,(state.game.member(p.getUuid()).reviveAt()-tick()+19)/20)),false);
        return false;
    }
    private void advance(MinecraftServer s){
        if(state==null || server!=s)return;++ticks;
        if(phase()==MatchEngine.Phase.FINISHED){if(++finishTicks>=200)stop();return;}
        if(!active())return;
        state.game.advance();if(state.game.takeDirty())state.markDirty();
        for(var p:s.getPlayerManager().getPlayerList()){
            var m=member(p);if(m==null)continue;
            if(waiting.contains(p.getUuid())&&!m.down(tick())){
                waiting.remove(p.getUuid());respawn(p,m.team());
                p.sendMessage(Text.translatable("ui.deadlockmc.platform.respawned"),true);
            }
            if(ticks%20==0 && waiting.contains(p.getUuid()) && m.down(tick()))
                p.sendMessage(Text.translatable("ui.deadlockmc.platform.respawn_in",Math.max(1,(m.reviveAt()-tick()+19)/20)),true);
            if(ticks%10==0)sync(p);
        }
    }
    private void announce(String msg){for(var p:server.getPlayerManager().getPlayerList())if(member(p)!=null)p.sendMessage(Text.literal("[deadlock] "+msg),false);}
    private void sync(ServerPlayerEntity p){
        if(p==null || !ServerPlayNetworking.canSend(p,ModsWire.SNAPSHOT))return;
        var m=member(p);PacketByteBuf b=PacketByteBufs.create();
        b.writeBoolean(active());b.writeBoolean(participant(p));b.writeInt(m==null?-1:m.team());b.writeString(m==null?"":m.hero(),48);
        b.writeVarInt(souls(p));b.writeVarInt(level(p));b.writeVarInt(abilityPoints(p));b.writeVarLong(tick());ServerPlayNetworking.send(p,ModsWire.SNAPSHOT,b);
        if(!ServerPlayNetworking.canSend(p,ModsWire.HUD))return;
        boolean scoped=m!=null&&phase()!=MatchEngine.Phase.LOBBY&&world()!=null&&p.getWorld()==world();
        PacketByteBuf h=PacketByteBufs.create();h.writeBoolean(scoped);
        if(scoped){
            h.writeVarLong(tick());h.writeVarInt(m.team());h.writeVarInt(state.game.winner()+1);h.writeVarLong(respawnTicksRemaining(p));
            h.writeVarInt(m.kills());h.writeVarInt(m.deaths());
            for(int t=0;t<2;t++){
                int k=0,alive=0;for(var q:state.game.members()){if(t!=q.team())continue;
                    k+=q.kills();Entity e=world().getEntity(q.id());if(!q.down(tick())&&e!=null&&e.isAlive())alive++;}
                h.writeVarInt(k);h.writeVarInt(alive);h.writeVarInt(state.game.size(t));
            }
        }
        ServerPlayNetworking.send(p,ModsWire.HUD,h);
    }
    boolean enrolled(LivingEntity e){return member(e)!=null;}
    boolean openLobby(ServerPlayerEntity p) {
        if(!ServerPlayNetworking.canSend(p,ModsWire.LOBBY))return false;
        PacketByteBuf b=PacketByteBufs.create();List<String> ids=heroes().stream().filter(MatchEngine::validHero).limit(128).toList();
        b.writeVarInt(ids.size());for(String h:ids)b.writeString(h,48);b.writeBoolean(world()!=null);b.writeBoolean(active());b.writeInt(nextTeam());
        ServerPlayNetworking.send(p,ModsWire.LOBBY,b);return true;
    }
    public String status(){return state==null?"server not ready":"phase="+phase()+" round="+roundId()+" time="+tick()/20+"s amber="+state.game.size(0)+" sapphire="+state.game.size(1)+" winner="+state.game.winner();}
}
