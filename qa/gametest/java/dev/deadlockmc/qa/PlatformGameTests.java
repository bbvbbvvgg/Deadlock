package dev.deadlockmc.qa;

import dev.deadlockmc.api.*;
import dev.deadlockmc.platform.ArenaServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/** Exercises production Fabric entrypoints against real server worlds/entities. Not shipped. */
public final class PlatformGameTests implements FabricGameTest {
    private static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE, tickLimit=200)
    public void exhibit(TestContext c){
        // Functional server target: command dispatch, dimension lookup, live actor and economy, victory, cleanup.
        var srv=c.getWorld().getServer();
        MatchAccess match=Services.find(MatchAccess.class).orElseThrow();
        ServerWorld arena=srv.getWorld(ArenaServer.ARENA);
        check(arena!=null && arena!=srv.getOverworld(),"isolated arena missing");
        check(!match.active(),"already active before start");
        srv.getCommandManager().executeWithPrefix(srv.getCommandSource(),"deadlock exhibition");
        check(match.active() && match.world()==arena,"command failed to open isolated match");
        String hero=Services.find(HeroCatalog.class).map(x->x.ids().get(0)).orElse("abrams");
        PigEntity a=EntityType.PIG.create(arena),b=EntityType.PIG.create(arena),npc=EntityType.PIG.create(arena);
        check(a!=null && b!=null && npc!=null,"fixture entity missing");
        arena.spawnEntity(a);arena.spawnEntity(b);arena.spawnEntity(npc);
        match.registerBot(a,0,hero);match.registerBot(b,1,hero);match.registerNpc(npc,1);
        check(match.participant(a)&&match.enemies(a,b)&&!match.participant(npc)&&match.team(npc)==1,"actor/team isolation");
        check(match.souls(a)==600,"initial balance");
        match.addSouls(a,400);check(match.spendSouls(a,1000)&&!match.spendSouls(a,1),"atomic debit");
        match.refundSouls(a,600);check(match.level(a)==1&&match.souls(a)==600,"refund grants xp");
        check(match.spendAbilityPoints(a,1)&&!match.spendAbilityPoints(a,1),"ability points double spend");
        long round=match.roundId();match.win(0);check(!match.active(),"win did not end match");
        srv.getCommandManager().executeWithPrefix(srv.getCommandSource(),"deadlock stop");
        check(!match.participant(a) && match.team(npc)==-1 && match.roundId()==round,"stale match actor");
        a.discard();b.discard();npc.discard();c.complete();
    }
}
