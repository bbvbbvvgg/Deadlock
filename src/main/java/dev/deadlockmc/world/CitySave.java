package dev.deadlockmc.world;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.world.PersistentState;
import java.util.*;

final class CitySave extends PersistentState {
    int cityVersion;
    long round=-1;
    final Set<UUID> reviveCredits=new HashSet<>();
    Set<String> destroyed=new HashSet<>();
    Set<Long> ownedTickets=new HashSet<>();
    static CitySave read(NbtCompound n){
        var s=new CitySave();s.cityVersion=n.getInt("City");s.round=n.getLong("Round");
        var a=n.getList("Down",8);for(int i=0;i<a.size();i++)s.destroyed.add(a.getString(i));
        var credits=n.getList("ReviveCredits",8);for(int i=0;i<credits.size();i++)try{s.reviveCredits.add(UUID.fromString(credits.getString(i)));}catch(IllegalArgumentException ignored){}
        for(long t:n.getLongArray("Tickets"))s.ownedTickets.add(t);
        return s;
    }
    public NbtCompound writeNbt(NbtCompound n){
        n.putInt("City",cityVersion);n.putLong("Round",round);
        var a=new NbtList();for(var id:destroyed)a.add(NbtString.of(id));n.put("Down",a);
        var credits=new NbtList();for(var id:reviveCredits)credits.add(NbtString.of(id.toString()));n.put("ReviveCredits",credits);
        n.putLongArray("Tickets",ownedTickets.stream().mapToLong(Long::longValue).toArray());return n;
    }
}
