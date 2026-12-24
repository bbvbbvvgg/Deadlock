package dev.deadlockmc.heroes;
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
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;

@Environment(EnvType.CLIENT)
public final class ClientHeroesModule {
 private record Slot(int waitTicks,int rank,int charges,boolean passive){}
 private static Map<Integer,String> visible=Map.of();private static Slot[] slots;private static String own="";private static long stamp;private static int rage;
 private static long clientTick;
 public static String actor(int id){return visible.get(id);}
 public static void initClient(){
  KeyBinding pick=key("roster",GLFW.GLFW_KEY_J);KeyBinding[] skill=new KeyBinding[4];for(int i=0;i<4;i++)skill[i]=key("ability_"+(i+1),GLFW.GLFW_KEY_1+i);
  ClientPlayNetworking.registerGlobalReceiver(HeroesModule.STATE,(client,handler,b,reply)->{int n=b.readVarInt();if(n<0||n>12)return;Map<Integer,String> m=new HashMap<>();for(int i=0;i<n;i++)m.put(b.readVarInt(),b.readString(48));String me="";Slot[] s=null;int r=0;if(b.readBoolean()){me=b.readString(48);s=new Slot[4];for(int i=0;i<4;i++)s[i]=new Slot(b.readVarInt(),b.readUnsignedByte(),b.readUnsignedByte(),b.readBoolean());r=b.readUnsignedByte();}final String my=me;final Slot[] ss=s;final int rr=r;client.execute(()->{visible=Map.copyOf(m);own=my;slots=ss;stamp=clientTick;rage=rr;});});
  ClientPlayConnectionEvents.DISCONNECT.register((h,c)->{visible=Map.of();own="";slots=null;});
  ClientTickEvents.END_CLIENT_TICK.register(c->{clientTick++;if(c.player==null)return;while(pick.wasPressed())if(c.currentScreen==null&&ClientPlayNetworking.canSend(HeroesModule.PICK))c.setScreen(new RosterScreen());for(int i=0;i<4;i++)while(skill[i].wasPressed())if(c.currentScreen==null&&slots!=null&&ClientPlayNetworking.canSend(HeroesModule.ACT)){var b=PacketByteBufs.create();b.writeByte(i);b.writeByte(Screen.hasControlDown()?1:0);ClientPlayNetworking.send(HeroesModule.ACT,b);}});
  HudRenderCallback.EVENT.register((d,t)->{var c=MinecraftClient.getInstance();if(slots==null||c.player==null||c.options.hudHidden||c.currentScreen!=null)return;var h=HeroRoster.get(own);if(h==null)return;int W=c.getWindow().getScaledWidth(),H=c.getWindow().getScaledHeight();int w=Math.min(260,W-10),left=(W-w)/2,y=H-62;for(int i=0;i<4;i++){int x=left+i*w/4;var s=slots[i];int ticks=(int)Math.max(0,s.waitTicks()-(clientTick-stamp));String badge=s.passive()?"P":ticks>0?Integer.toString((ticks+19)/20):s.charges()>1?"×"+s.charges():"●";String title=h.skills().get(i).name();d.fill(x,y,x+w/4-2,y+20,0xc0151921);d.fill(x,y,x+w/4-2,y+2,0xff000000|h.color());d.drawText(c.textRenderer,""+(i+1)+" "+badge+" "+"•".repeat(s.rank()),x+3,y+3,ticks>0?0xffffa695:0xffade7c6,false);d.drawText(c.textRenderer,c.textRenderer.trimToWidth(title,w/4-6),x+3,y+11,0xffece6d8,false);}if(own.equals("shiv"))d.drawText(c.textRenderer,"rage "+rage+"%",left,y-10,0xffff8c67,false);});
 }
 private static KeyBinding key(String n,int k){return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.deadlockmc.heroes."+n,InputUtil.Type.KEYSYM,k,"category.deadlockmc.heroes"));}
 static class RosterScreen extends Screen{
  int page;List<HeroRoster.Hero> all;
  RosterScreen(){super(Text.literal("Hero roster"));all=HeroRoster.all().stream().sorted(Comparator.comparing((HeroRoster.Hero h)->!HeroRoster.playable(h.slug())).thenComparing(HeroRoster.Hero::name)).toList();}
  @Override protected void init(){super.init();int cols=width>=400?3:2,rows=Math.max(2,Math.min(7,(height-89)/21)),size=cols*rows,total=(all.size()+size-1)/size;page=MathHelperClamp(page,total);int w=Math.min(126,(width-24)/cols),left=(width-w*cols)/2;for(int n=0;n<size&&page*size+n<all.size();n++){var h=all.get(page*size+n);boolean live=HeroRoster.playable(h.slug());var button=ButtonWidget.builder(Text.literal((live?"":"· ")+h.name()),b->{if(!ClientPlayNetworking.canSend(HeroesModule.PICK))return;var buf=PacketByteBufs.create();buf.writeString(h.slug());ClientPlayNetworking.send(HeroesModule.PICK,buf);close();}).dimensions(left+(n%cols)*w,45+(n/cols)*21,w-3,19).build();button.active=live;addDrawableChild(button);}int y=height-27;var prev=ButtonWidget.builder(Text.literal("‹"),b->{page--;clearAndInit();}).dimensions(width/2-57,y,30,18).build();prev.active=page>0;addDrawableChild(prev);var next=ButtonWidget.builder(Text.literal("›"),b->{page++;clearAndInit();}).dimensions(width/2+27,y,30,18).build();next.active=page+1<total;addDrawableChild(next);}
  private static int MathHelperClamp(int p,int total){return Math.max(0,Math.min(p,total-1));}
  @Override public boolean shouldPause(){return false;}
  @Override public void render(DrawContext d,int x,int y,float delta){renderBackground(d);d.drawCenteredTextWithShadow(textRenderer,"THE CURSED APPLE  /  HERO ROSTER",width/2,13,0xffe6c19a);d.drawCenteredTextWithShadow(textRenderer,"bright: playable    ·    dim: catalog only",width/2,28,0xffa6b0bd);super.render(d,x,y,delta);d.drawCenteredTextWithShadow(textRenderer,""+(page+1),width/2,height-22,0xfff0e2c7);}
 }
 private ClientHeroesModule(){}
}
