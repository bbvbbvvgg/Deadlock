package dev.deadlockmc.world;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.registry.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import java.util.*;

/** One vanilla item display per objective, instead of dozens of marker entities per model. */
final class WorldArt {
    private static final Map<String,Item> ITEMS=new HashMap<>();
    static void register(){
        for(String kind:List.of("guardian","walker","gatekeeper","shrine","patron","weakened"))for(String side:List.of("amber","sapphire"))add(kind+"_"+side);
        add("midboss");add("crystal");
    }
    static void add(String key){ITEMS.put(key,Registry.register(Registries.ITEM,new Identifier("deadlockmc","world/"+key),new Item(new Item.Settings())));}
    static NbtList vec(float... vals){var a=new NbtList();for(float v:vals)a.add(NbtFloat.of(v));return a;}
    static DisplayEntity.ItemDisplayEntity show(ServerWorld w,WorldModule.Actor a,String token){
        String key;float scale;
        if(a.role==WorldModule.Role.OBJECTIVE){
            key=new String[]{"guardian","walker","gatekeeper","shrine","patron","weakened"}[a.tier]+"_"+(a.team==0?"amber":"sapphire");
            scale=new float[]{1.9f,2.4f,1.65f,1.7f,2.8f,1.75f}[a.tier];
        }else if(a.role==WorldModule.Role.BOSS){key="midboss";scale=2.7f;}else if(a.role==WorldModule.Role.CRYSTAL){key="crystal";scale=.9f;}else return null;
        var d=EntityType.ITEM_DISPLAY.create(w);if(d==null)return null;
        d.refreshPositionAndAngles(a.e.getX(),a.e.getY()+scale*.5,a.e.getZ(),a.team==1?0:180,0);
        NbtCompound n=new NbtCompound();d.writeNbt(n);
        n.put("item",new ItemStack(ITEMS.get(key)).writeNbt(new NbtCompound()));n.putString("item_display","fixed");n.putFloat("view_range",1.3f);
        n.putFloat("width",5f);n.putFloat("height",6f);NbtCompound transform=new NbtCompound();
        transform.put("translation",vec(0,0,0));transform.put("scale",vec(scale,scale,scale));transform.put("left_rotation",vec(0,0,0,1));transform.put("right_rotation",vec(0,0,0,1));n.put("transformation",transform);
        d.readNbt(n);d.addCommandTag(WorldModule.ACTOR);d.addCommandTag(token);
        if(!w.spawnEntity(d))return null;a.e.setInvisible(true);
        // Keep the hurt core fixed inside its shell; native knockback must not separate the display.
        var kb=a.e.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);if(kb!=null)kb.setBaseValue(1);
        return d;
    }
}
