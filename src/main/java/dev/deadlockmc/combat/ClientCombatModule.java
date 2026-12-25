package dev.deadlockmc.combat;

import dev.deadlockmc.api.ClientState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public final class ClientCombatModule {
    private static KeyBinding reload,melee,parry,alt;
    private static int sent=-1,lease,tick,impact=-1,impactTick,kickTick=-10;
    private static boolean q,wasActive;
    private record Display(String name,int ammo,int cap,int reload,int parry,boolean charging,boolean stunned){}
    private static Display display;
    private static KeyBinding bind(String name,int code){return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.deadlockmc.combat."+name,InputUtil.Type.KEYSYM,code,"category.deadlockmc.combat"));}
    private static boolean active(MinecraftClient c){return c.player!=null&&c.world!=null&&c.player.isAlive()&&!c.player.isSpectator()&&ClientState.get().active()&&ClientState.get().participating();}
    private static void send(int intent){
        if(!ClientPlayNetworking.canSend(CombatWire.INTENT))return;
        var b=PacketByteBufs.create();b.writeByte(intent);ClientPlayNetworking.send(CombatWire.INTENT,b);
    }
    private static void reset(){ClientCombatVisual.reset();display=null;sent=-1;lease=0;q=false;wasActive=false;impact=-1;kickTick=-10;}
    public static void initClient(){
        reload=bind("reload",GLFW.GLFW_KEY_R);melee=bind("melee",GLFW.GLFW_KEY_V);
        parry=bind("parry",GLFW.GLFW_KEY_G);alt=bind("alternate",GLFW.GLFW_KEY_X);
        ClientPreAttackCallback.EVENT.register((mc,p,clicks)->{
            if(!active(mc)||mc.currentScreen!=null)return false;
            if(clicks>0&&!alt.isPressed()){send(CombatWire.PRIMARY);sent=CombatWire.PRIMARY;lease=tick+6;}
            return true; // Only consume vanilla mining/melee inside the active match.
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->reset());
        ClientPlayNetworking.registerGlobalReceiver(CombatWire.STATE,(mc,h,b,response)->{
            var next=new Display(b.readString(64),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean());
            mc.execute(()->display=next);
        });
        ClientPlayNetworking.registerGlobalReceiver(CombatWire.POSE,(mc,h,b,response)->{
            int id=b.readVarInt(),pose=b.readUnsignedByte(),duration=b.readVarInt();
            mc.execute(()->ClientCombatVisual.event(id,pose,duration));
        });
        ClientPlayNetworking.registerGlobalReceiver(CombatWire.TRAIL,(mc,h,b,response)->{
            double x=b.readDouble(),y=b.readDouble(),z=b.readDouble();float dx=b.readFloat(),dy=b.readFloat(),dz=b.readFloat();int style=b.readUnsignedByte(),id=b.readVarInt();boolean fresh=b.readBoolean();
            mc.execute(()->{
                if(mc.world==null||mc.player==null||!Double.isFinite(x+y+z+dx+dy+dz))return;
                if(fresh)ClientCombatVisual.event(id,ClientCombatVisual.FIRE,4);
                double len=Math.sqrt(dx*dx+dy*dy+dz*dz);int n=Math.max(2,Math.min(14,(int)(len*.64)));
                var type=switch(style){case 1->net.minecraft.particle.ParticleTypes.ELECTRIC_SPARK;case 2->net.minecraft.particle.ParticleTypes.WAX_OFF;case 3->net.minecraft.particle.ParticleTypes.END_ROD;default->net.minecraft.particle.ParticleTypes.CRIT;};
                for(int j=1;j<=n;j++){double f=(double)j/n;mc.world.addParticle(type,x+dx*f,y+dy*f,z+dz*f,0,0,0);}
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(CombatWire.IMPACT,(mc,h,b,response)->{
            int code=b.readUnsignedByte();mc.execute(()->{
                if(!active(mc))return;
                if(code==5){
                    if(kickTick!=tick){kickTick=tick;mc.player.setPitch(Math.max(-89f,mc.player.getPitch()-.28f));}
                }else{impact=code;impactTick=tick;}
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            tick++;boolean in=active(c);
            if(!in||c.currentScreen!=null||!c.isWindowFocused()){
                if(wasActive){send(CombatWire.CANCEL);sent=-1;q=false;wasActive=false;}
                while(reload.wasPressed()){}while(parry.wasPressed()){}while(melee.wasPressed()){}while(alt.wasPressed()){}
                if(!in)display=null;return;
            }
            wasActive=true;
            int mode=alt.isPressed()?CombatWire.ALT:c.options.attackKey.isPressed()?CombatWire.PRIMARY:CombatWire.RELEASE;
            if(mode!=sent||(mode!=CombatWire.RELEASE&&tick>=lease)){send(mode);sent=mode;lease=tick+6;}
            if(reload.wasPressed())send(CombatWire.RELOAD);
            if(parry.wasPressed())send(CombatWire.PARRY);
            boolean pressed=melee.isPressed(),edge=melee.wasPressed();
            if(!q&&(pressed||edge))send(CombatWire.PRESS_MELEE);
            if((q||edge)&&!pressed)send(CombatWire.RELEASE_MELEE);
            q=pressed;
        });
        HudRenderCallback.EVENT.register((ctx,dt)->{
            var c=MinecraftClient.getInstance();var d=display;
            if(!active(c)||d==null||c.options.hudHidden||c.currentScreen!=null)return;
            int w=c.getWindow().getScaledWidth(),h=c.getWindow().getScaledHeight(),x=Math.round(w*dev.deadlockmc.api.ClientAim.x()),y=Math.round(h*dev.deadlockmc.api.ClientAim.y());
            var bounds=AmmoHudLayout.fit(w,h);int top=bounds.top(),left=bounds.left();
            ctx.fill(left,top,bounds.right(),bounds.bottom(),0xbb141923);
            String line=d.ammo()+" / "+d.cap();ctx.drawTextWithShadow(c.textRenderer,line,left+4,top+2,d.ammo()==0?0xffff6565:0xfff3e5b3);
            String detail=d.stunned()?"×  stun":d.charging()?"››  melee":d.reload()>0?"↻  "+seconds(d.reload()):d.parry()>0?"◈  "+seconds(d.parry()):d.name();
            ctx.drawTextWithShadow(c.textRenderer,c.textRenderer.trimToWidth(detail,Math.max(0,bounds.right()-left-8)),left+4,top+12,0xffbbcad6);
            if(!c.options.getPerspective().isFirstPerson()){
                int size=tick-kickTick<=1?5:3;
                ctx.fill(x-1,y-1,x+2,y+2,0xaa192225);ctx.fill(x,y,x+1,y+1,0xfff0eed8);
                ctx.fill(x-size-2,y,x-size,y+1,0xccf0eed8);ctx.fill(x+size+1,y,x+size+3,y+1,0xccf0eed8);
            }
            int age=tick-impactTick;
            if(impact>0&&age<6){int col=impact==2?0xffffa53a:impact>=3?0xff67e8ed:0xfff9f4dc;
                ctx.fill(x-6,y-6,x-3,y-5,col);ctx.fill(x+3,y-6,x+6,y-5,col);ctx.fill(x-6,y+5,x-3,y+6,col);ctx.fill(x+3,y+5,x+6,y+6,col);}
            if(tick-kickTick<=1){
                ctx.fill(x-9,y,x-5,y+1,0xccaee6de);ctx.fill(x+5,y,x+9,y+1,0xccaee6de);}
        });
    }
    private static String seconds(int ticks){return (ticks/20)+"."+((ticks%20)/2);}
    private ClientCombatModule(){}
}
