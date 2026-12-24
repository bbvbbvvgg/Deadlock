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
            ShopBuild b=new ShopBuild(Catalog.get());b.restore(held,timers);s.builds.put(row.getUuid("id"),b);
        }return s;
    }
    @Override public NbtCompound writeNbt(NbtCompound tag){tag.putLong("round",round);NbtList list=new NbtList();
        builds.forEach((id,b)->{NbtCompound a=new NbtCompound();a.putUuid("id",id);NbtList h=new NbtList();
            for(var item:b.held()){NbtCompound n=new NbtCompound();n.putString("k",item.id());n.putInt("r",item.refund());h.add(n);}
            NbtCompound t=new NbtCompound();b.timers().forEach(t::putLong);a.put("held",h);a.put("timers",t);list.add(a);
        });tag.put("actors",list);return tag;
    }
}
