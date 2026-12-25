package dev.deadlockmc.items;

import net.minecraft.nbt.*;
import net.minecraft.world.PersistentState;
import java.util.*;

final class ShopState extends PersistentState {
    long round=-1; final Map<UUID,ShopBuild> builds=new HashMap<>();
    static ShopState read(NbtCompound tag){ShopState s=new ShopState();s.round=tag.getLong("round");
        var list=tag.getList("actors",NbtElement.COMPOUND_TYPE);
        for(int i=0;i<list.size();i++){NbtCompound row=list.getCompound(i);if(!row.containsUuid("id"))continue;
            List<ShopBuild.Held> held=new ArrayList<>();Map<String,Long> timers=new HashMap<>();
            var h=row.getList("held",NbtElement.COMPOUND_TYPE);for(int j=0;j<h.size();j++){var item=h.getCompound(j);held.add(new ShopBuild.Held(item.getString("k"),item.getInt("r")));}
            var t=row.getCompound("timers");t.getKeys().forEach(k->timers.put(k,t.getLong(k)));
            ShopBuild b=new ShopBuild(Catalog.get());b.restore(held,timers);NbtCompound egg=row.getCompound("egg");b.egg.aliveTicks=b.egg.owned?Math.max(0,Math.min(1728000,egg.getInt("time"))):0;
            int[] deck=egg.getIntArray("deck");for(int k=0;k<EggProgress.KEYS.length;k++){if(k<deck.length)b.egg.deck[k]=Math.max(0,Math.min(EggProgress.TICKETS[k],deck[k]));
                double bonus=egg.getDouble(EggProgress.KEYS[k]);if(Double.isFinite(bonus)&&bonus>0)b.egg.permanent[k]=Math.min(100000,bonus);}s.builds.put(row.getUuid("id"),b);
        }return s;
    }
    @Override public NbtCompound writeNbt(NbtCompound tag){tag.putLong("round",round);NbtList list=new NbtList();
        builds.forEach((id,b)->{NbtCompound a=new NbtCompound();a.putUuid("id",id);NbtList h=new NbtList();
            for(var item:b.held()){NbtCompound n=new NbtCompound();n.putString("k",item.id());n.putInt("r",item.refund());h.add(n);}
            NbtCompound egg=new NbtCompound();egg.putInt("time",b.egg.aliveTicks);egg.putIntArray("deck",b.egg.deck);
            for(int k=0;k<EggProgress.KEYS.length;k++)if(b.egg.permanent[k]!=0)egg.putDouble(EggProgress.KEYS[k],b.egg.permanent[k]);a.put("egg",egg);
            NbtCompound t=new NbtCompound();b.timers().forEach(t::putLong);a.put("held",h);a.put("timers",t);list.add(a);
        });tag.put("actors",list);return tag;
    }
}
