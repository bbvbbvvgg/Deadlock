package dev.deadlockmc.platform;

import net.minecraft.nbt.*;
import net.minecraft.world.PersistentState;
import java.util.*;

/** One save per server, kept in overworld's PersistentStateManager; coordinates belong to arena dimension. */
final class SavedMatch extends PersistentState {
    final MatchEngine game;
    // Return positions survive disconnect, restart and prior round cleanup. Keep until the player returns.
    record Destination(String world,double x,double y,double z,float yaw,float pitch) {}
    final Map<UUID,Integer> spentPoints = new HashMap<>();
    final Map<UUID,NbtCompound> stashes = new HashMap<>();
    final Map<UUID,Destination> returns = new LinkedHashMap<>();
    final Map<UUID,Destination> rejuvenations = new LinkedHashMap<>();
    SavedMatch() { this(new MatchEngine()); }
    SavedMatch(MatchEngine game) { this.game=game; }
    @Override public NbtCompound writeNbt(NbtCompound n) {
        MatchEngine.Snapshot s=game.snapshot();
        n.putInt("schema",s.schema()); n.putString("phase",s.phase().name()); n.putLong("tick",s.tick()); n.putInt("winner",s.winner()); n.putLong("round",s.round());
        NbtList roster=new NbtList();
        for(MatchEngine.Member m:s.roster()) {
            NbtCompound p=new NbtCompound();
            p.putUuid("id",m.id()); p.putInt("team",m.team()); p.putString("hero",m.hero()); p.putInt("souls",m.souls());
            p.putInt("earned",m.earned()); p.putInt("kills",m.kills()); p.putInt("deaths",m.deaths()); p.putLong("reviveAt",m.reviveAt()); p.putBoolean("bot",m.bot());
            roster.add(p);
        }
        n.put("roster",roster);
        n.put("returns",positionsNbt(returns));n.put("rejuvenations",positionsNbt(rejuvenations));
        NbtList points=new NbtList();spentPoints.forEach((id,count)->{NbtCompound p=new NbtCompound();p.putUuid("id",id);p.putInt("spent",count);points.add(p);});n.put("points",points);
        NbtList storage=new NbtList();stashes.forEach((id,backup)->{NbtCompound p=new NbtCompound();p.putUuid("id",id);p.put("backup",backup.copy());storage.add(p);});n.put("stashes",storage);
        return n;
    }
    private static NbtList positionsNbt(Map<UUID,Destination> src){
        NbtList list=new NbtList();src.forEach((id,d)->{NbtCompound p=new NbtCompound();p.putUuid("id",id);p.putString("world",d.world);p.putDouble("x",d.x);p.putDouble("y",d.y);p.putDouble("z",d.z);p.putFloat("yaw",d.yaw);p.putFloat("pitch",d.pitch);list.add(p);});return list;
    }
    private static void readPositions(NbtCompound n,String key,Map<UUID,Destination> out){
        NbtList list=n.getList(key,NbtElement.COMPOUND_TYPE);for(int i=0;i<list.size();i++){var p=list.getCompound(i);out.put(p.getUuid("id"),new Destination(p.getString("world"),p.getDouble("x"),p.getDouble("y"),p.getDouble("z"),p.getFloat("yaw"),p.getFloat("pitch")));}
    }
    static SavedMatch read(NbtCompound n) {
        List<MatchEngine.Member> members=new ArrayList<>();
        NbtList roster=n.getList("roster",NbtElement.COMPOUND_TYPE);
        for(int i=0;i<roster.size();i++){
            NbtCompound p=roster.getCompound(i);
            members.add(new MatchEngine.Member(p.getUuid("id"),p.getInt("team"),p.getString("hero"),p.getInt("souls"),p.getInt("earned"),p.getInt("kills"),p.getInt("deaths"),p.getLong("reviveAt"),p.getBoolean("bot")));
        }
        SavedMatch out=new SavedMatch(MatchEngine.load(new MatchEngine.Snapshot(n.getInt("schema"),MatchEngine.Phase.valueOf(n.getString("phase")),n.getLong("tick"),n.getInt("winner"),n.getLong("round"),members)));
        readPositions(n,"returns",out.returns);readPositions(n,"rejuvenations",out.rejuvenations);
        NbtList points=n.getList("points",NbtElement.COMPOUND_TYPE);
        for(int i=0;i<points.size();i++){NbtCompound p=points.getCompound(i);out.spentPoints.put(p.getUuid("id"),Math.max(0,p.getInt("spent")));}
        NbtList storage=n.getList("stashes",NbtElement.COMPOUND_TYPE);
        for(int i=0;i<storage.size();i++){NbtCompound p=storage.getCompound(i);out.stashes.put(p.getUuid("id"),p.getCompound("backup").copy());}
        return out;
    }
}
