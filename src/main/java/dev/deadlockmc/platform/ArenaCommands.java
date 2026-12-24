package dev.deadlockmc.platform;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.*;
import net.minecraft.util.Formatting;
import static net.minecraft.server.command.CommandManager.*;

final class ArenaCommands {
    static void install(CommandDispatcher<ServerCommandSource> dispatcher,ArenaServer game) {
        var root=literal("deadlock")
             .executes(c->{if(c.getSource().getEntity() instanceof ServerPlayerEntity player && game.openLobby(player))return 1;c.getSource().sendFeedback(()->Text.literal("/deadlock play <hero> • join <amber|sapphire> <hero> • heroes • status • leave"),false);return 1;})
            .then(literal("status").executes(c->{c.getSource().sendFeedback(()->Text.literal(game.status()),false);return 1;}))
            .then(literal("heroes").executes(c->{var line=Text.literal("choose a hero: ");for(String h:game.heroes()){
                line.append(Text.literal("["+h+"] ").formatted(Formatting.AQUA).styled(s->s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/deadlock play "+h))));}
                c.getSource().sendFeedback(()->line,false);return 1;}))
            .then(literal("play").executes(c->play(c,game,"abrams")).then(argument("hero",StringArgumentType.word()).suggests((c,b)->CommandSource.suggestMatching(game.heroes(),b)).executes(c->play(c,game,StringArgumentType.getString(c,"hero")))))
            .then(literal("hero").then(argument("hero",StringArgumentType.word()).suggests((c,b)->CommandSource.suggestMatching(game.heroes(),b)).executes(c->answer(c,game.selectHero(c.getSource().getPlayerOrThrow(),StringArgumentType.getString(c,"hero")),"hero selected","pick a playable hero after joining the lobby, before match start"))))
            .then(literal("leave").executes(c->answer(c,game.leave(c.getSource().getPlayerOrThrow()),"left match","not in a match")))
            .then(literal("start").requires(s->s.hasPermissionLevel(2)).executes(c->answer(c,game.start(),game.status(),"need at least one lobby hero and cursed_apple arena")))
            .then(literal("exhibition").requires(s->s.hasPermissionLevel(2)).executes(c->answer(c,game.start(true),game.status(),"bot exhibition requires an idle lobby and the cursed_apple arena")))
            .then(literal("stop").requires(s->s.hasPermissionLevel(2)).executes(c->{game.stop();return answer(c,true,"round stopped; players restored","");}));
        var join=literal("join");
        for(int i=0;i<2;i++){int team=i;String label=team==0?"amber":"sapphire";join.then(literal(label)
            .executes(c->answer(c,game.join(c.getSource().getPlayerOrThrow(),team,"abrams"),"joined "+label,"side full or wrong match phase"))
            .then(argument("hero",StringArgumentType.word()).suggests((c,b)->CommandSource.suggestMatching(game.heroes(),b)).executes(c->answer(c,game.join(c.getSource().getPlayerOrThrow(),team,StringArgumentType.getString(c,"hero")),"joined "+label,"side full, unknown hero or wrong match phase"))));}
        var playAs=literal("playas");
        for(int i=0;i<2;i++){int team=i;playAs.then(literal(i==0?"amber":"sapphire").then(argument("hero",StringArgumentType.word()).suggests((c,b)->CommandSource.suggestMatching(game.heroes(),b)).executes(c->play(c,game,StringArgumentType.getString(c,"hero"),team))));}
        dispatcher.register(root.then(join).then(playAs));
    }
    private static int play(CommandContext<ServerCommandSource> c,ArenaServer g,String h) throws CommandSyntaxException{
        return play(c,g,h,g.nextTeam());
    }
    private static int play(CommandContext<ServerCommandSource> c,ArenaServer g,String h,int requestedTeam) throws CommandSyntaxException{
        ServerPlayerEntity p=c.getSource().getPlayerOrThrow();
        if(g.world()==null)return answer(c,false,"","missing deadlockmc:cursed_apple arena; overworld will not be modified");
        if(!g.validHero(h))return answer(c,false,"","unknown or unfinished hero: "+h+"; /deadlock heroes lists playable kits");
        if(g.active() && g.enrolled(p))return answer(c,false,"","already playing; heroes cannot be swapped mid-fight");
        boolean started=g.active();
        // An existing preselected lobby team is retained on launch.
        if(!g.selectHero(p,h) && !g.join(p,requestedTeam,h))return answer(c,false,"","match is full or finishing");
        return answer(c,started||g.start(),"playing "+h,"could not start arena; check server log");
    }
    private static int answer(CommandContext<ServerCommandSource> c,boolean ok,String yes,String no){
        if(ok)c.getSource().sendFeedback(()->Text.literal(yes),false);else c.getSource().sendError(Text.literal(no));return ok?1:0;
    }
}
