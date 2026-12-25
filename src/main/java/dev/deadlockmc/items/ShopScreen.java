package dev.deadlockmc.items;

import net.fabricmc.api.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static dev.deadlockmc.items.ClientItemsModule.*;

@Environment(EnvType.CLIENT)
final class ShopScreen extends Screen {
    Catalog.Category category=Catalog.Category.WEAPON;TextFieldWidget search;String selected="";
    int index=0,ox,oy,pw,ph,left,right,rowTop,bottom,visible;boolean ownedFilter=false;
    ShopScreen(){super(Text.literal("Curiosity shop"));}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        int widthAvail=Math.max(180,width-8),heightAvail=Math.max(150,height-8);
        pw=Math.min(545,widthAvail);ph=Math.min(312,heightAvail);ox=(width-pw)/2;oy=(height-ph)/2;left=Math.max(100,Math.min((int)(pw*.55),pw-112));right=ox+left;
        rowTop=oy+52;bottom=oy+ph-40;visible=Math.max(1,(bottom-rowTop)/19);
        search=new TextFieldWidget(textRenderer,ox+6,oy+33,left-12,14,Text.literal("Search items"));search.setPlaceholder(Text.literal("search name or effect…"));
        search.setMaxLength(48);search.setChangedListener(t->index=0);addDrawableChild(search);
        if(selected.isEmpty())selected=ClientItemsModule.ALL.stream().filter(i->i.category()==category).findFirst().orElseThrow().id();
    }
    List<Catalog.Item> list(){String q=search.getText().strip().toLowerCase(Locale.ROOT);Set<String> owned=new HashSet<>();state.slots().forEach(s->owned.add(s.id()));
        return ALL.stream().filter(i->ownedFilter?owned.contains(i.id()):i.category()==category)
            .filter(i->q.isEmpty()||i.name().toLowerCase(Locale.ROOT).contains(q)||i.innate().keySet().stream().anyMatch(k->words(k).toLowerCase(Locale.ROOT).contains(q)))
            .toList();}
    static String words(String key){return key.replaceAll("([a-z])([A-Z])","$1 $2").replace('_',' ').trim();}
    String clip(String text,int w){return textRenderer.getWidth(text)<=w?text:textRenderer.trimToWidth(text,Math.max(2,w-5))+"…";}
    void txt(DrawContext c,int x,int y,int color,String text,int max){c.drawTextWithShadow(textRenderer,clip(text,max),x,y,color);}
    void button(DrawContext c,int x,int y,int w,String text,boolean enabled,int mouseX,int mouseY){boolean hot=mouseX>=x&&mouseX<x+w&&mouseY>=y&&mouseY<y+15;
      c.fill(x,y,x+w,y+15,!enabled?0xff292e30:hot?0xff437462:0xff335b4e);txt(c,x+4,y+3,enabled?0xffe7f2d5:0xff969991,text,w-7);}
    ClientItemsModule.Slot owned(Catalog.Item i){return state.slots().stream().filter(s->s.id().equals(i.id())).findFirst().orElse(null);}
    ShopBuild.Quote quote(Catalog.Item i){ShopBuild b=new ShopBuild(Catalog.get());b.restore(state.slots().stream().map(s->new ShopBuild.Held(s.id(),s.refund())).toList(),Map.of());return b.quote(i.id(),state.flex(),state.souls(),state.near());}
    @Override public void render(DrawContext c,int mx,int my,float delta){
        renderBackground(c);int end=ox+pw;c.fill(ox,oy,end,oy+ph,0xf51b2025);c.fill(ox,oy,end,oy+2,0xffafad83);c.fill(right,oy+16,right+1,bottom,0xff4a4b4d);
        txt(c,ox+6,oy+6,0xffede5cc,"CURIOSITY SHOP",left-8);txt(c,right+6,oy+6,0xff9ce5c0,"◈ "+state.souls()+"  ·  "+state.slots().size()+"/"+ShopBuild.slots(state.flex()),pw-left-10);
        String[] tabs={"gun","vital","spirit","owned"};int cell=(left-8)/4;
        for(int i=0;i<4;i++){boolean on=i==3?ownedFilter:!ownedFilter&&category==Catalog.Category.values()[i];int x=ox+4+i*cell;int shade=i==3?0xffcec3a7:color(Catalog.Category.values()[i]);
            c.fill(x,oy+18,x+cell-1,oy+30,on?0xff444440:0xff282d32);if(on)c.fill(x,oy+29,x+cell-1,oy+30,shade);txt(c,x+2,oy+20,shade,tabs[i],cell-3);}
        List<Catalog.Item> ls=list();index=Math.max(0,Math.min(index,Math.max(0,ls.size()-visible)));
        c.enableScissor(ox+2,rowTop,right-2,bottom);for(int j=0;j<visible&&index+j<ls.size();j++){var it=ls.get(index+j);int y=rowTop+19*j;
            boolean pick=it.id().equals(selected);c.fill(ox+4,y,right-4,y+18,pick?0xff424842:j%2==0?0xff2e3439:0xff252c31);if(pick)c.fill(ox+4,y,ox+6,y+18,color(it.category()));icon(c,it,ox+7,y+1);
            txt(c,ox+26,y+1,0xffefecdf,it.name(),left-34);txt(c,ox+26,y+10,color(it.category()),"t"+it.tier()+" · "+it.cost()+(it.active()?" · active":"")+(owned(it)!=null?" ✓":""),left-34);}
        c.disableScissor();Catalog.Item it=Catalog.get().find(selected);
        if(it!=null){int dx=right+7,dw=end-dx-5;icon(c,it,dx,oy+20);txt(c,dx+18,oy+20,color(it.category()),it.name(),dw-18);txt(c,dx+18,oy+30,0xffaeb1b0,"tier "+it.tier()+" · "+it.cost(),dw-18);
            c.enableScissor(dx,oy+42,end-3,bottom-34);int y=oy+44;
            if(it.active()){String effect=ActionKit.of(it).summary();for(var line:textRenderer.wrapLines(Text.literal(effect),dw-2)){c.drawTextWithShadow(textRenderer,line,dx,y,ActionKit.supported(it)?0xffc5bfd5:0xffffab88);y+=10;}
                if(it.id().equals(EggProgress.ID)&&state.eggValue()>0){txt(c,dx,y,0xfface1b2,"hatch: "+state.eggValue()+" souls · "+((state.eggValue()-400)/80)+" boons",dw);y+=11;}
                if(it.cooldown()>0){txt(c,dx,y,0xffaeb1ad,"cooldown: "+(it.cooldown()/20)+" s",dw);y+=11;}}
            else {txt(c,dx,y,0xffb5c5b7,"passive equipment",dw);y+=12;}
            var stats=it.innate().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();
            for(var st:stats){double v=st.getValue();String number=v==(long)v?Long.toString((long)v):Double.toString(v);
                txt(c,dx,y,0xffd5d9c9,(v>0?"+":"")+number+ItemStats.unit(st.getKey())+" "+words(st.getKey()),dw);y+=10;}
            if(!it.components().isEmpty()){txt(c,dx,y+1,0xffbfbca6,"builds from",dw);y+=12;for(String id:it.components()){var comp=Catalog.get().find(id);txt(c,dx,y,owned(comp)!=null?0xff99dbaf:0xff9ba3a0,"· "+comp.name(),dw);y+=10;}}
            c.disableScissor();var held=owned(it);var quote=quote(it);if(held==null){
                txt(c,dx,bottom-34,0xffbbb6a9,quote.allowed()?"pay "+quote.cost()+" souls":quote.why(),dw);
                button(c,dx,bottom-22,dw,"buy · "+quote.cost(),quote.allowed(),mx,my);
            }else{boolean use=it.active()&&ActionKit.supported(it)&&held.ready()<=clock;int half=dw/2;
                txt(c,dx,bottom-34,0xffd0c8b3,"owned  ·  "+(held.ready()>clock?((held.ready()-clock+19)/20)+" s":"ready"),dw);
                button(c,dx,bottom-22,half-1,"sell "+held.refund(),state.near(),mx,my);button(c,dx+half,bottom-22,dw-half,"use",use,mx,my);}
        }
        c.fill(ox+4,bottom,end-4,bottom+1,0xff494c48);int sx=ox+6;int ix=0;for(var slot:state.slots()){var def=Catalog.get().find(slot.id());icon(c,def,sx+17*ix++,bottom+3);}
        String hint=state.message().isEmpty()?(state.near()?"shop in range":"browse only · visit a shop to trade"):state.message();txt(c,ox+6,oy+ph-14,0xffc2c3ad,hint,pw-12);
        super.render(c,mx,my,delta);
    }
    @Override public boolean mouseScrolled(double x,double y,double amount){if(x<right&&y>=rowTop&&y<bottom){index=Math.max(0,index-(int)Math.signum(amount)*3);return true;}return super.mouseScrolled(x,y,amount);}
    @Override public boolean mouseClicked(double x,double y,int button){if(button==0){
        if(y>=oy+18&&y<oy+31&&x>=ox+4&&x<right-4){int t=Math.min(3,(int)(x-ox-4)/Math.max(1,(left-8)/4));ownedFilter=t==3;if(t<3)category=Catalog.Category.values()[t];index=0;var l=list();if(!l.isEmpty())selected=l.get(0).id();return true;}
        if(x>=ox+4&&x<right-3&&y>=rowTop&&y<bottom){int n=index+(int)(y-rowTop)/19;var l=list();if(n<l.size())selected=l.get(n).id();return true;}
        if(y>=bottom+2&&y<bottom+20&&x>=ox+6){int n=(int)(x-ox-6)/17;if(n<state.slots().size()){selected=state.slots().get(n).id();return true;}}
        if(x>=right+7&&x<ox+pw-4&&y>=bottom-22&&y<bottom-7){Catalog.Item i=Catalog.get().find(selected);if(i!=null){var h=owned(i);if(h==null){if(quote(i).allowed())send(ItemsModule.BUY,i.id());}
                else if(x<right+7+(ox+pw-right-12)/2d){if(state.near())send(ItemsModule.SELL,i.id());}else if(i.active()&&ActionKit.supported(i)&&h.ready()<=clock)send(ItemsModule.USE,i.id());}return true;}
    }return super.mouseClicked(x,y,button);}
    @Override public boolean keyPressed(int k,int scan,int mods){if(k==GLFW.GLFW_KEY_ESCAPE){close();return true;}if(search.isFocused())return super.keyPressed(k,scan,mods);
        if(shop.matchesKey(k,scan)){close();return true;}var l=list();if(!l.isEmpty()&&(k==GLFW.GLFW_KEY_UP||k==GLFW.GLFW_KEY_DOWN)){int n=0;for(int j=0;j<l.size();j++)if(l.get(j).id().equals(selected))n=j;
            n=Math.max(0,Math.min(l.size()-1,n+(k==GLFW.GLFW_KEY_UP?-1:1)));selected=l.get(n).id();if(n<index)index=n;else if(n>=index+visible)index=n-visible+1;return true;}
        if(k==GLFW.GLFW_KEY_ENTER){if(Catalog.get().find(selected)!=null)send(ItemsModule.BUY,selected);return true;}return super.keyPressed(k,scan,mods);}
}
