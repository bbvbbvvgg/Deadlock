package dev.deadlockmc.items;

import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import com.mojang.brigadier.arguments.StringArgumentType;
import static net.minecraft.server.command.CommandManager.*;

public final class ItemsModule {
    static final Identifier ACTION=new Identifier("deadlockmc","items/action"), STATE=new Identifier("deadlockmc","items/state");
    static final int OPEN=0, BUY=1, SELL=2, USE=3, SYNC=4;
    private static ShopRuntime rt;
    public static void initServer(MatchAccess game){
        rt=new ShopRuntime(game);Services.register(StatsProvider.class,rt);Services.register(ItemService.class,rt);Services.register(ItemHitHooks.class,rt);
        ServerTickEvents.END_SERVER_TICK.register(server->rt.tick());
        ServerLifecycleEvents.SERVER_STOPPED.register(server->rt.clearTransient());
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->rt.leave(handler.player));
        ServerPlayNetworking.registerGlobalReceiver(ACTION,(server,player,handler,buf,reply)->{
            int op=buf.readUnsignedByte();if(op<0||op>SYNC)return;String id=buf.readString(80);if(buf.readableBytes()!=0)return;
            server.execute(()->handle(player,op,id));});
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->dispatcher.register(literal("dlshop")
            .executes(c->{var p=c.getSource().getPlayerOrThrow();handle(p,OPEN,"");return 1;})
            .then(action("buy",BUY)).then(action("sell",SELL)).then(action("use",USE))));
    }
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.server.command.ServerCommandSource> action(String name,int op){
        return literal(name).then(argument("item",StringArgumentType.greedyString()).suggests((c,b)->{
            var match=b.getRemainingLowerCase();for(var i:Catalog.get().all())if(i.name().toLowerCase(java.util.Locale.ROOT).startsWith(match)||Catalog.slug(i.name()).startsWith(match))b.suggest(Catalog.slug(i.name()));return b.buildFuture();
        }).executes(c->{handle(c.getSource().getPlayerOrThrow(),op,StringArgumentType.getString(c,"item"));return 1;}));
    }
    static void handle(ServerPlayerEntity p,int op,String id){
        if(!rt.member(p)){if(op==OPEN)p.sendMessage(Text.literal("shop: join a live deadlock match first"),true);return;}if(!rt.rate(p))return;
        var i=rt.catalog.find(id);String msg="";
        if(op==BUY){var q=rt.purchase(p,id);msg=q.allowed()?"bought "+i.name()+" · "+q.cost():q.why();}
        else if(op==SELL)msg=rt.sell(p,id)?"sold "+i.name():"not owned, or not at a shop";
        else if(op==USE){if(i!=null&&i.active()&&!ActionKit.supported(i))msg="reference only: active effect not wired";else msg=rt.activate(p,id)?"activated "+i.name():"not ready, disabled, or no valid target";}
        sendSnapshot(p,rt,op==OPEN,msg);if(!msg.isBlank())p.sendMessage(Text.literal(msg),true);
    }
    static void sendSnapshot(ServerPlayerEntity p,ShopRuntime rt,boolean open,String msg){
        if(!ServerPlayNetworking.canSend(p,STATE)||!rt.member(p))return;var b=rt.build(p);PacketByteBuf q=PacketByteBufs.create();
        q.writeBoolean(open);q.writeBoolean(rt.near(p));q.writeVarInt(rt.flex(p));q.writeVarInt(rt.game.souls(p));q.writeString(msg,160);q.writeVarInt(b.ids().size());
        for(var id:b.ids()){q.writeString(id,80);q.writeVarInt(b.refund(id));q.writeVarInt((int)Math.min(864000,b.remaining(id,rt.game.tick())));}
        q.writeVarInt(b.egg.price()); // backward-compatible optional trailer
        ServerPlayNetworking.send(p,STATE,q);
    }
    private ItemsModule(){}
}
