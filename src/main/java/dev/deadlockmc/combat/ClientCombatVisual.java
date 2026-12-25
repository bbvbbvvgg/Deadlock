package dev.deadlockmc.combat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import java.util.HashMap;
import java.util.Map;

/** Client presentation only. Entity IDs are scoped to this world/connection and cleared on disconnect. */
@Environment(EnvType.CLIENT)
public final class ClientCombatVisual {
    public static final int FIRE=0,RELOAD=1,LIGHT=2,HEAVY=3,PARRY=4,STUN=5;
    private static final Map<Integer,long[]> clocks=new HashMap<>();
    private static long now(){var w=MinecraftClient.getInstance().world;return w==null?0:w.getTime();}
    static void event(int id,int type,int duration){
        if(type<0||type>5||id<0)return;long t=now();
        if(clocks.size()>256)clocks.entrySet().removeIf(e->e.getValue()[12]+160<t);
        var a=clocks.computeIfAbsent(id,k->new long[13]);
        a[2*type]=t;a[2*type+1]=Math.max(1,Math.min(160,duration));a[12]=t;
    }
    static void reset(){clocks.clear();}
    /** 1 at impulse, falls to zero. Reload uses its own duration; no gameplay authority here. */
    public static float amount(int id,int type,float partialTick){
        var a=clocks.get(id);if(a==null||type<0||type>5||a[type*2+1]==0)return 0;
        double age=now()+partialTick-a[type*2];if(age<0)return 0;
        return (float)Math.max(0,1-age/a[type*2+1]);
    }
    public static float recoil(int id,float partialTick){return amount(id,FIRE,partialTick);}
    public static float reload(int id,float partialTick){float n=amount(id,RELOAD,partialTick);return (float)Math.sin(n*Math.PI);}
    private ClientCombatVisual(){}
}
