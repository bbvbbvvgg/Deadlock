package dev.deadlockmc.platform.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import java.util.*;

/** A keyboard-accessible compact custom draft, not a reskinned vanilla inventory. */
public final class DraftScreen extends Screen {
    private final List<String> heroes;private final boolean arena,active;private final int suggested;
    private int hero=0,side=-1,x,y,w,h;
    private static Text tr(String key,Object...args){return Text.translatable("ui.deadlockmc.platform."+key,args);}
    DraftScreen(List<String> heroes,boolean arena,boolean active,int suggested){super(tr("draft"));this.heroes=List.copyOf(heroes);this.arena=arena;this.active=active;this.suggested=suggested==1?1:0;}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        w=Math.min(340,width-16);h=Math.min(210,height-12);x=(width-w)/2;y=(height-h)/2;
        int bottom=y+h-7;
        btn(x+8,bottom-45,32,18,Text.literal("‹"),()->select(-1));
        btn(x+w-40,bottom-45,32,18,Text.literal("›"),()->select(1));
        btn(x+43,bottom-45,w-86,18,tr("side",sideLabel()),()->{side=side<1?side+1:-1;clearAndInit();});
        var play=btn(x+8,bottom-21,w-54,20,tr(active?"join":"play"),this::play);play.active=arena&&!heroes.isEmpty();
        btn(x+w-42,bottom-21,34,20,Text.literal("×"),this::close);
    }
    private ButtonWidget btn(int x,int y,int w,int h,Text t,Runnable action){return addDrawableChild(new DraftButton(x,y,w,h,t,action));}
    private final class DraftButton extends ButtonWidget {
        private DraftButton(int bx,int by,int bw,int bh,Text name,Runnable action) {
            super(bx,by,bw,bh,name,b->action.run(),DEFAULT_NARRATION_SUPPLIER);
        }
        @Override protected void renderButton(DrawContext g,int mouseX,int mouseY,float delta) {
            int l=getX(),t=getY(),r=l+getWidth(),b=t+getHeight();boolean highlight=active&&(isHovered()||isFocused());
            int stroke=!active?0xff434b42:highlight?0xfff3d9a2:0xff9f956e;
            g.fill(l,t,r,b,highlight?0xff3d4639:0xff25322b);g.drawBorder(l,t,getWidth(),getHeight(),stroke);
            if(highlight){g.fill(l+1,t+3,l+3,b-3,stroke);g.fill(r-3,t+3,r-1,b-3,stroke);}
            g.drawCenteredTextWithShadow(textRenderer,getMessage(),(l+r)/2,(t+b-8)/2,active?0xfff1e7cd:0xff889188);
        }
    }
    private Text sideLabel(){return tr(side<0?"auto":side==0?"amber":"sapphire");}
    private void select(int d){if(heroes.size()>1)hero=Math.floorMod(hero+d,heroes.size());}
    private void play(){if(client==null||client.getNetworkHandler()==null||!arena||heroes.isEmpty())return;
        String cmd=side<0?"deadlock play ":"deadlock playas "+(side==0?"amber ":"sapphire ");client.getNetworkHandler().sendChatCommand(cmd+heroes.get(hero));close();}
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==263){select(-1);return true;}if(key==262){select(1);return true;}return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseScrolled(double mx,double my,double amount){if(amount!=0){select(amount<0?1:-1);return true;}return false;}
    private String heroId(){return heroes.isEmpty()?"":heroes.get(hero);}
    private static String display(String id){StringBuilder s=new StringBuilder();for(String p:id.split("_"))if(!p.isEmpty()){if(s.length()>0)s.append(' ');s.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));}return s.toString();}
    @Override public void render(DrawContext g,int mx,int my,float dt){
        renderBackground(g);g.fillGradient(x,y,x+w,y+h,0xfa16221f,0xfa101817);g.drawBorder(x,y,w,h,0xffbcab7c);g.drawBorder(x+3,y+3,w-6,h-6,0xff414b3f);
        g.fill(x+8,y+8,x+11,y+25,0xffe6bc73);
        g.drawText(textRenderer,"D E A D L O C K",x+16,y+9,0xffeed9a4,false);
        g.drawText(textRenderer,tr("district"),x+16,y+20,0xffa4ac99,false);
        g.drawHorizontalLine(x+9,x+w-10,y+32,0xff716c52);
        int middle=y+34+(h-91)/2;int c=accent(heroId());int sz=Math.max(2,Math.min(4,(h-100)/20));
        int left=x+w/4, right=x+w*2/3;
        // Stepped architecture and two rails link the emblem to the Cursed Apple skyline.
        int line=y+h-61;for(int i=0;i<(w-18)/13;i++){int a=x+9+i*13,ht=7+Math.floorMod(i*11,14);g.fill(a,line-ht,a+9,line,0xff283a32);g.fill(a+3,line-ht-3,a+7,line-ht,0xff283a32);}
        paint(g,emblem(heroId()),left, Math.min(middle,line-24),sz,c);
        g.drawCenteredTextWithShadow(textRenderer,tr("dossier"),right,middle-20,0xffa7a78e);
        g.drawCenteredTextWithShadow(textRenderer,heroes.isEmpty()?"—":display(heroId()),right,middle-6,0xfff2e7cb);
        g.drawCenteredTextWithShadow(textRenderer,String.format(java.util.Locale.ROOT,"%02d / %02d",heroes.isEmpty()?0:hero+1,heroes.size()),right,middle+8,c);
        if(!arena)g.drawCenteredTextWithShadow(textRenderer,tr("missing"),x+w/2,line-2,0xffff827d);
        super.render(g,mx,my,dt);
    }
    private static int accent(String s){return switch(s){case "abrams"->0xff68b1a3;case "infernus"->0xfffa9760;case "kelvin"->0xffb6e6e9;case "billy"->0xffd0b38a;case "shiv"->0xffef9c90;case "vindicta"->0xffa5bce7;case "drifter"->0xffc7adc7;default->0xffe4c187;};}
    // Authored heraldic glyphs: tome/horns, flame, snow crystal, ram, blade, sight and shadow.
    private static String[] emblem(String s){return switch(s){
        case "abrams"->new String[]{"#.......#","##.....##",".##...##.","..#####..",".#..#..#.",".#######.",".#..#..#.",".#..#..#.","..##.##.."};
        case "infernus"->new String[]{"....#....","...##....","...###...","..####.#.",".##.####.",".##..###.","##..####.",".##.###..","..####..."};
        case "kelvin"->new String[]{"#...#...#",".#..#..#.","..#.#.#..","...###...","#########","...###...","..#.#.#..",".#..#..#.","#...#...#"};
        case "billy"->new String[]{".##...##.","##.....##","#.#...#.#","##.###.##",".##...##.","..#####..","...#.#...","...###...","....#...."};
        case "shiv"->new String[]{".......##","......###",".....###.","....###..","...###...","..###....","#.##.....",".##......","#..#....."};
        case "vindicta"->new String[]{"....#....","..#####..",".#..#..#.",".#.....#.","###.#.###",".#.....#.",".#..#..#.","..#####..","....#...."};
        case "drifter"->new String[]{"...###...","..#####..",".##...##.","##.....##","#.##.##.#",".#.....#.","..#. .#..","...#.#...","....#...."};
        default->new String[]{"....#....","...#.#...","..#...#..",".#..#..#.","#..###..#",".#..#..#.","..#...#..","...#.#...","....#...."};};}
    private static void paint(DrawContext g,String[] rows,int cx,int cy,int scale,int c){int left=cx-(rows[0].length()*scale)/2,top=cy-(rows.length*scale)/2;for(int j=0;j<rows.length;j++)for(int i=0;i<rows[j].length();i++)if(rows[j].charAt(i)=='#')g.fill(left+i*scale,top+j*scale,left+(i+1)*scale,top+(j+1)*scale,c);}
}
