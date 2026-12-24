package dev.deadlockmc.items;

import dev.deadlockmc.api.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.screen.world.*;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import java.nio.file.*;
import java.util.*;
import static dev.deadlockmc.items.ClientItemsModule.*;

/** Opt-in test mod. Creates a fresh, reserved disposable world ONLY. Uses production UI, packets and wallet. */
public final class LiveShopClientProbe implements ClientModInitializer {
    static final String NAME="Curiosity Shop QA";
    int stage,steps,wait; String previous=""; volatile String error="";
    volatile boolean confirmed; Path out;
    void log(String s){try{Files.writeString(out.resolve("shop.log"),s+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(Exception e){throw new RuntimeException(e);}}
    void stage(int n,String s){log("stage "+n+": "+s);stage=n;steps=0;wait=0;}
    void shot(MinecraftClient mc,String name){try(var im=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())){im.writeTo(out.resolve(name+".png"));log("frame "+name+" "+im.getWidth()+"x"+im.getHeight());}catch(Exception e){throw new RuntimeException(e);}}
    static boolean press(Screen screen,String title){for(var x:screen.children())if(x instanceof ButtonWidget b && b.active && b.getMessage().getString().equalsIgnoreCase(title)){b.onPress();return true;}return false;}
    static Set<String> held(){Set<String> ids=new LinkedHashSet<>();state.slots().forEach(x->ids.add(x.id()));return ids;}
    static void clickItem(ShopScreen s,String name,int tab){s.mouseClicked(s.ox+4+(tab+.5f)*((s.left-8)/4),s.oy+23,0);
        // The text widget is exercised through its actual input callback, not a bypass of purchase validation.
        s.mouseClicked(s.ox+18,s.oy+38,0);s.search.setText("");for(char c:name.toCharArray())s.charTyped(c,0);if(!s.search.getText().equals(name))throw new AssertionError("real search input did not accept "+name);
        var list=s.list();int idx=-1;for(int j=0;j<list.size();j++)if(list.get(j).name().equals(name))idx=j;
        if(idx<0)throw new AssertionError("item not found "+name+" "+list);s.index=idx;
        s.mouseClicked(s.ox+21,s.rowTop+8,0);if(!s.selected.equals(Catalog.get().find(name).id()))throw new AssertionError("wrong selection "+s.selected);
    }
    static void buy(ShopScreen s){s.mouseClicked(s.right+12,s.bottom-16,0);}
    @Override public void onInitializeClient(){if(!Boolean.getBoolean("deadlockmc.qa.shop"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{try{tick(mc);}catch(Throwable e){if(out!=null){log("FAIL "+e);e.printStackTrace();try{shot(mc,"failure");}catch(Exception ignored){}}stage=-1;mc.scheduleStop();}});}
    void tick(MinecraftClient mc) throws Exception {
        if(stage<0)return;if(out==null){out=mc.runDirectory.toPath().toAbsolutePath().normalize().resolve("qa-shop-evidence");Files.createDirectories(out);
            if(!out.getParent().getFileName().toString().equals("shop-probe-client"))throw new IllegalStateException("refusing non-QA run directory");}
        String gui=mc.currentScreen==null?"(playing)":mc.currentScreen.getClass().getSimpleName()+":"+mc.currentScreen.getTitle().getString();
        if(!gui.equals(previous)){log("screen "+gui);previous=gui;}
        if(++steps>2400)throw new AssertionError("timeout at stage "+stage+" "+gui);
        if(stage==0 && mc.currentScreen instanceof TitleScreen title){if(++wait<12)return;stage(1,"fresh save creation");CreateWorldScreen.create(mc,title);return;}
        if(stage==1&&mc.currentScreen instanceof CreateWorldScreen scr){var creator=scr.getWorldCreator();creator.setWorldName(NAME);creator.setCheatsEnabled(true);creator.setGenerateStructures(false);creator.setSeed("654365");
            // Prefer a superflat overworld, leave our mod's real arena dimension unchanged.
            creator.getNormalWorldTypes().stream().filter(v->v.toString().toLowerCase(Locale.ROOT).contains("flat")).findFirst().ifPresent(creator::setWorldType);
            if(!press(scr,"Create New World"))throw new AssertionError("create button missing");
            stage(2,"loading disposable world");return;}
        if(stage==2&&mc.currentScreen instanceof ConfirmScreen c){
            String warning=c.getTitle().getString().toLowerCase(Locale.ROOT);
            if(!warning.contains("experimental"))throw new AssertionError("unexpected confirmation: "+warning);
            if(++wait==1){log("confirmation buttons: "+c.children().stream().filter(e->e instanceof ButtonWidget).map(e->((ButtonWidget)e).getMessage().getString()).toList());}
            if(!press(c,"Yes")&&!press(c,"Proceed"))press(c,"Continue");return;}
        if(stage==2&&mc.player!=null&&mc.world!=null&&mc.currentScreen==null){if(mc.getServer()==null||!mc.getServer().getSaveProperties().getLevelName().equals(NAME))throw new AssertionError("not a fresh QA world");
            if(++wait<20)return;mc.player.networkHandler.sendChatCommand("deadlock play abrams");stage(3,"real /deadlock play abrams");return;}
        if(stage==3&&ClientState.get().participating()&&mc.getServer()!=null){if(++wait<30)return;var server=mc.getServer();UUID id=mc.player.getUuid();stage(4,"seed test wallet and stand at base");
            server.execute(()->{try{var game=Services.find(MatchAccess.class).orElseThrow();ServerPlayerEntity p=server.getPlayerManager().getPlayer(id);var pos=Services.find(SpawnProvider.class).orElseThrow().spawn(game.team(p));
                p.teleport(game.world(),pos.getX()+.5,pos.getY()+.1,pos.getZ()+.5,0,0);game.addSouls(p,6800);
                boolean shop=Services.find(ObjectiveProgress.class).orElseThrow().atShop(p,game.team(p));log("wallet seeded; near="+shop+" souls="+game.souls(p));if(!shop)throw new AssertionError("no base store");confirmed=true;
            }catch(Throwable e){error=e.toString();confirmed=true;}});return;}
        if(stage==4&&confirmed){if(!error.isEmpty())throw new AssertionError(error);if(++wait<30)return;mc.player.networkHandler.sendChatCommand("dlshop");stage(5,"sent normal /dlshop");return;}
        if(stage==5&&mc.currentScreen instanceof ShopScreen s&&state.near()){if(++wait<8)return;shot(mc,"01-shop");clickItem(s,"Extended Magazine",0);buy(s);stage(6,"clicked buy magazine");return;}
        if(stage==6&&mc.currentScreen instanceof ShopScreen s&&held().contains("upgrade_clip_size")){if(++wait<8)return;log("receipt "+state.message()+" balance "+state.souls());shot(mc,"02-purchased");clickItem(s,"Titanic Magazine",0);
            var expected=s.quote(Catalog.get().find(s.selected));if(!expected.allowed()||expected.cost()!=800)throw new AssertionError("bad recipe discount "+expected);buy(s);stage(7,"clicked discounted upgrade · 800");return;}
        if(stage==7&&mc.currentScreen instanceof ShopScreen s&&held().contains("upgrade_titan_round")){if(++wait<8)return;if(held().contains("upgrade_clip_size"))throw new AssertionError("component duplicated");
            log("upgrade receipt "+state.message()+" balance "+state.souls());shot(mc,"03-upgraded");clickItem(s,"Grit",1);buy(s);stage(8,"clicked buy Grit");return;}
        if(stage==8&&mc.currentScreen instanceof ShopScreen s&&held().contains("upgrade_grit")){if(++wait<8)return;s.mouseClicked(s.ox+s.pw-12,s.bottom-16,0);stage(9,"clicked use Grit");return;}
        if(stage==9&&mc.currentScreen instanceof ShopScreen s&&state.slots().stream().anyMatch(x->x.id().equals("upgrade_grit")&&x.ready()>clock)){if(++wait<4)return;log("Grit cooldown observed");shot(mc,"04-active-cooldown");s.close();stage(10,"observe HUD and server applied barrier");return;}
        if(stage==10&&mc.currentScreen==null){if(++wait<8)return;shot(mc,"05-match-hud");var server=mc.getServer();UUID id=mc.player.getUuid();confirmed=false;stage(11,"native server assertions and away-store trade rejection");
            server.execute(()->{try{var game=Services.find(MatchAccess.class).orElseThrow();var gear=Services.find(ItemService.class).orElseThrow();var p=server.getPlayerManager().getPlayer(id);
                var held=gear.inventory(p);double clip=StatsProvider.get(p,"magazine_mult");log("server held="+held+" clip="+clip+" absorption="+p.getAbsorptionAmount());
                if(!held.contains("upgrade_titan_round")||clip<.99||p.getAbsorptionAmount()<4.9f||gear.activate(p,"grit"))throw new AssertionError("effect or reuse failure");
                int prev=game.souls(p);p.teleport(game.world(),0.5,130.3,0.5,0,0);if(gear.buy(p,"extra_health")||game.souls(p)!=prev)throw new AssertionError("remote buy accepted");
                BlockPos bp=Services.find(SpawnProvider.class).orElseThrow().spawn(game.team(p));p.teleport(game.world(),bp.getX()+.5,bp.getY()+.1,bp.getZ()+.5,0,0);
                confirmed=true;}catch(Throwable e){error=e.toString();confirmed=true;}});return;}
        if(stage==11&&confirmed){if(!error.isEmpty())throw new AssertionError(error);if(++wait<12)return;mc.player.networkHandler.sendChatCommand("dlshop");stage(12,"re-open legal shop");return;}
        if(stage==12&&mc.currentScreen instanceof ShopScreen s){if(++wait<5)return;clickItem(s,"Titanic Magazine",0);s.mouseClicked(s.right+12,s.bottom-16,0);stage(13,"sell via regular UI");return;}
        if(stage==13&&mc.currentScreen instanceof ShopScreen s&&!held().contains("upgrade_titan_round")){if(++wait<5)return;log("sale receipt "+state.message()+" wallet="+state.souls());shot(mc,"06-sale");s.close();mc.player.networkHandler.sendChatCommand("deadlock leave");stage(14,"leave match and save");return;}
        if(stage==14&&!ClientState.get().participating()){if(++wait<12)return;log("PASS: real shop, purchase, component upgrade, active barrier, cooldown, stats, away rejection, sale, HUD");stage=-1;mc.scheduleStop();}
    }
}
