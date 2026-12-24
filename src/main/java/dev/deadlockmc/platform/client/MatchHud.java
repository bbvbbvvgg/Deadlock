package dev.deadlockmc.platform.client;

import dev.deadlockmc.platform.ModsWire;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Only the server enrolls a player in this overlay. Scope includes a dead hero's spectator wait, not spectators joining from vanilla. */
public final class MatchHud {
    private MatchHud(){}
    private static final Identifier ARENA=new Identifier("deadlockmc","cursed_apple");
    private record Side(int kills,int alive,int roster){static Side read(PacketByteBuf b){return new Side(b.readVarInt(),Math.min(6,b.readVarInt()),Math.min(6,b.readVarInt()));}}
    private record Data(long tick,int side,int winner,long respawn,int k,int d,Side amber,Side sapphire){}
    private static Data data;private static long received;
    private static final int PAPER=0xfff0e6c8,MUTED=0xffa3b6b5,BG=0xe6172428,INK=0xff202d30,GOLD=0xffffc06c,BLUE=0xff9bbafa;
    public static void init(){
        ClientPlayNetworking.registerGlobalReceiver(ModsWire.HUD,(mc,h,b,res)->{
            Data v=b.readBoolean()?new Data(b.readVarLong(),b.readVarInt(),b.readVarInt()-1,b.readVarLong(),b.readVarInt(),b.readVarInt(),Side.read(b),Side.read(b)):null;
            mc.execute(()->{data=v;received=mc.world==null?0:mc.world.getTime();});
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc)->{data=null;received=0;});
        HudRenderCallback.EVENT.register((ctx,dt)->draw(ctx,MinecraftClient.getInstance()));
    }
    public static boolean scoped(){
        var c=MinecraftClient.getInstance();
        return data!=null&&c.player!=null&&c.world!=null&&ARENA.equals(c.world.getRegistryKey().getValue());
    }
    private static String tr(String s,Object... args){return Text.translatable("ui.deadlockmc.platform."+s,args).getString();}
    private static String clock(long ticks){long sec=Math.max(0,ticks)/20;return String.format(Locale.ROOT,"%02d:%02d",sec/60,sec%60);}
    private static void center(DrawContext c,TextRenderer f,String s,int x,int y,int col){c.drawText(f,s,x-f.getWidth(s)/2,y,col,false);}
    private static void scoreWing(DrawContext c,TextRenderer f,int x,int y,int width,Side s,int tint,boolean own,boolean mirror,String label){
        c.fill(x,y,x+width,y+21,BG);c.fill(x,y,x+width,y+1,tint);
        String score=Integer.toString(s.kills());int numW=f.getWidth(score);
        c.drawText(f,score,mirror?x+4:x+width-4-numW,y+4,PAPER,false);
        String name=f.trimToWidth(label,Math.max(0,width-numW-11));
        c.drawText(f,name,mirror?x+width-4-f.getWidth(name):x+4,y+4,own?tint:MUTED,false);
        int sx=mirror?x+width-8:x+4;for(int n=0;n<6;n++){
            int xx=sx+(mirror?-7*n:7*n);int color=n<s.alive()?tint:n<s.roster()?0xff787976:0xff354247;
            c.fill(xx,y+16,xx+5,y+18,color);
        }
    }
    private static void draw(DrawContext c,MinecraftClient mc){
        var s=data;if(!scoped()||s==null||mc.options.hudHidden||mc.options.debugEnabled||mc.currentScreen!=null)return;
        var p=mc.player;var f=mc.textRenderer;int w=mc.getWindow().getScaledWidth(),h=mc.getWindow().getScaledHeight();
        var l=HudLayout.fit(w,h);int x=l.scoreX(),y=l.scoreY(),sw=l.scoreW(),mid=44,wing=(sw-mid)/2;
        long ahead=s.winner()>=0?0:Math.min(10,Math.max(0,mc.world.getTime()-received)),left=Math.max(0,s.respawn()-ahead);
        scoreWing(c,f,x,y,wing,s.amber(),GOLD,s.side()==0,false,tr(wing<75?"king_short":"king"));
        c.fill(x+wing+1,y,x+wing+mid-1,y+21,0xee101c20);center(c,f,clock(s.tick()+ahead),x+wing+mid/2,y+7,PAPER);
        scoreWing(c,f,x+wing+mid,y,wing,s.sapphire(),BLUE,s.side()==1,true,tr(wing<75?"arch_short":"arch"));
        int bx=l.hpX(),by=l.hpY(),bw=l.hpW();int tint=s.side()==0?GOLD:BLUE;
        float max=Math.max(1,p.getMaxHealth()),hp=s.respawn()>0?0:p.getHealth(),shield=s.respawn()>0?0:p.getAbsorptionAmount();
        c.fill(bx,by,bx+bw,by+28,BG);c.fill(bx,by,bx+2,by+28,tint);
        String vit=HudLayout.scaledHealth(hp)+" / "+HudLayout.scaledHealth(max);
        c.drawText(f,vit,bx+6,by+3,PAPER,false);
        String extra=shield>0?"+"+HudLayout.scaledHealth(shield):s.k()+" / "+s.d()+" K/D";
        int room=bw-14-f.getWidth(vit);extra=f.trimToWidth(extra,Math.max(0,room));
        c.drawText(f,extra,bx+bw-5-f.getWidth(extra),by+3,shield>0?0xff96eaff:MUTED,false);
        int tx=bx+6,ty=by+14,pw=bw-11;int hpWidth=HudLayout.fill(hp,max,pw);
        c.fill(tx,ty,tx+pw,ty+6,INK);
        if(hpWidth>0)c.fill(tx,ty,tx+hpWidth,ty+6,hp/max<.28f?0xffea896d:0xff83c7ab);
        for(int i=1;i<4;i++){int part=tx+i*pw/4;c.fill(part,ty,part+1,ty+6,0x74303b3b);}
        if(shield>0){int sh=HudLayout.fill(shield,max,pw);c.fill(tx,ty+7,tx+sh,ty+10,0xff88d8ec);}
        if(p.getAir()<p.getMaxAir()){c.fill(tx,ty+11,tx+HudLayout.fill(p.getAir(),p.getMaxAir(),pw),ty+13,0xff71b3f1);}
        String banner=s.winner()>=0?tr(s.winner()==s.side()?"victory":"defeat"):s.respawn()>0?tr("respawn_in",Math.max(1,(left+19)/20)):"";
        if(!banner.isEmpty()){int ww=Math.min(w-12,f.getWidth(banner)+20),xx=(w-ww)/2,yy=h/3;c.fill(xx,yy,xx+ww,yy+19,BG);c.fill(xx,yy,xx+ww,yy+1,tint);center(c,f,f.trimToWidth(banner,ww-8),w/2,yy+5,PAPER);}
    }
}
