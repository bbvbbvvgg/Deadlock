package dev.deadlockmc.items;

import dev.deadlockmc.api.ClientState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import java.util.*;

@Environment(EnvType.CLIENT)
public final class ClientItemsModule {
    record Slot(String id,int refund,long ready){}
    record Snapshot(boolean near,int flex,int souls,List<Slot> slots,String message,int eggValue){}
    static Snapshot state=new Snapshot(false,0,0,List.of(),"",0);
    static final Identifier EMBLEMS=new Identifier("deadlockmc","textures/items/emblems.png");
    static final List<Catalog.Item> ALL=List.copyOf(Catalog.get().all());
    static final Map<String,Integer> IDS=new HashMap<>();
    static KeyBinding shop; static final KeyBinding[] keys=new KeyBinding[4];
    static long clock;
    static String keyText(KeyBinding k){return k.getBoundKeyLocalizedText().getString();}
    static void send(int op,String id){if(!ClientPlayNetworking.canSend(ItemsModule.ACTION))return;var b=PacketByteBufs.create();b.writeByte(op);b.writeString(id,80);ClientPlayNetworking.send(ItemsModule.ACTION,b);}
    static void icon(DrawContext c,Catalog.Item i,int x,int y){Integer n=IDS.get(i.id());if(n!=null)c.drawTexture(EMBLEMS,x,y,0f+n%16*16,0f+n/16*16,16,16,256,160);}
    static List<Slot> activeSlots(){return state.slots.stream().filter(s->Catalog.get().find(s.id).active()).toList();}
    static int color(Catalog.Category c){return switch(c){case WEAPON->0xffe6a56c;case VITALITY->0xff97c69a;case SPIRIT->0xffc19dd6;};}
    static void note(DrawContext ctx,int x,int y,int c,String text){ctx.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,Text.literal(text),x,y,c);}
    public static void initClient(){
        for(int i=0;i<ALL.size();i++)IDS.put(ALL.get(i).id(),i);
        // Literal binding names remain legible even when only this feature branch is installed.
        shop=bind("curiosity shop",GLFW.GLFW_KEY_B);int[] choices={GLFW.GLFW_KEY_Z,GLFW.GLFW_KEY_C,GLFW.GLFW_KEY_N,GLFW.GLFW_KEY_M};
        for(int i=0;i<4;i++)keys[i]=bind("active item "+(i+1),choices[i]);
        ClientPlayNetworking.registerGlobalReceiver(ItemsModule.STATE,(client,handler,buf,reply)->{
            boolean open=buf.readBoolean(),near=buf.readBoolean();int flex=buf.readVarInt(),souls=buf.readVarInt();String message=buf.readString(160);
            int n=buf.readVarInt();if(n<0||n>12)return;List<String> ids=new ArrayList<>();List<Integer> refunds=new ArrayList<>(),times=new ArrayList<>();
            for(int j=0;j<n;j++){String id=buf.readString(80);int refund=buf.readVarInt(),time=buf.readVarInt();if(Catalog.get().find(id)==null)return;ids.add(id);refunds.add(refund);times.add(time);}
            int eggValue=buf.isReadable()?buf.readVarInt():0;
            client.execute(()->{List<Slot> slots=new ArrayList<>();for(int j=0;j<n;j++)slots.add(new Slot(ids.get(j),refunds.get(j),clock+times.get(j)));
                state=new Snapshot(near,Math.max(0,Math.min(3,flex)),Math.max(0,souls),List.copyOf(slots),message,Math.max(0,eggValue));
                if(open&&!(client.currentScreen instanceof ShopScreen))client.setScreen(new ShopScreen());});
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->state=new Snapshot(false,0,0,List.of(),"",0));
        ClientTickEvents.END_CLIENT_TICK.register(client->{clock++;
            while(shop.wasPressed())if(client.player!=null&&client.currentScreen==null)send(ItemsModule.OPEN,"");
            for(int i=0;i<keys.length;i++)while(keys[i].wasPressed())if(client.player!=null&&client.currentScreen==null&&ClientState.get().participating()){
                List<Slot> act=activeSlots();if(i<act.size())send(ItemsModule.USE,act.get(i).id);}
        });
        HudRenderCallback.EVENT.register((context,delta)->renderHud(context));
    }
    private static KeyBinding bind(String name,int key){return KeyBindingHelper.registerKeyBinding(new KeyBinding("deadlock: "+name,InputUtil.Type.KEYSYM,key,"deadlock · shop"));}
    private static void renderHud(DrawContext c){var mc=MinecraftClient.getInstance();var p=ClientState.get();
        if(mc.options.hudHidden||mc.options.debugEnabled||mc.currentScreen!=null||mc.player==null||!p.active()||!p.participating())return;
        int x=5,y=5,w=112;int accent=p.team()==0?0xffdda460:0xff9ca6e0;
        c.fill(x,y,x+w,y+35,0xdb171d22);c.fill(x,y,x+2,y+35,accent);
        note(c,x+6,y+4,accent,"GEAR  /  LV "+p.level()+"  ·  "+p.abilityPoints()+" AP");
        note(c,x+6,y+15,0xffbbf3c8,p.souls()+" souls");
        note(c,x+6,y+25,state.near()?0xffd0c78a:0xff9aaba7,"["+keyText(shop)+"] "+(state.near()?"shop in range":"browse shop"));
        var act=activeSlots();for(int i=0;i<act.size();i++){Slot slot=act.get(i);var def=Catalog.get().find(slot.id);int ix=x+i*28;
            c.fill(ix,y+37,ix+26,y+61,0xd0181e22);icon(c,def,ix+1,y+38);
            long cd=Math.max(0,slot.ready-clock);if(cd>0){c.fill(ix+1,y+38,ix+18,y+54,0xad111318);note(c,ix+2,y+41,0xffffb274,Long.toString((cd+19)/20));}
            note(c,ix+17,y+49,0xffcfc7ab,keyText(keys[i]));}
    }
    private ClientItemsModule(){}
}
