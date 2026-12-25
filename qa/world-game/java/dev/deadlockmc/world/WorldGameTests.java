package dev.deadlockmc.world;
import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.*;
import net.minecraft.util.math.BlockPos;
import java.util.*;

public final class WorldGameTests implements FabricGameTest {
    static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    static List<MobEntity> npcs(ServerWorld w){
        List<MobEntity> list=new ArrayList<>();for(var e:w.iterateEntities())
            if(e instanceof MobEntity m && m.isAlive()&&e.getCommandTags().contains(WorldModule.ACTOR))list.add(m);
        return list;
    }
    static int art(ServerWorld w){int n=0;for(var e:w.iterateEntities())if(e.isAlive()&&e.getType()==EntityType.ITEM_DISPLAY&&e.getCommandTags().contains(WorldModule.ACTOR))n++;return n;}
    static Set<UUID> heroes(MatchAccess m){Set<UUID>a=new HashSet<>();m.participants().forEach(e->a.add(e.getUuid()));return a;}
    @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE,tickLimit=31000)
    public void actualCityExhibition(TestContext c){
        var srv=c.getWorld().getServer();var match=Services.find(MatchAccess.class).orElseThrow();
        var cmd=srv.getCommandManager();cmd.executeWithPrefix(srv.getCommandSource(),"deadlock exhibition");
        var arena=match.world();ok(match.active()&&arena!=null&&WorldModule.isArena(arena),"dedicated arena did not start");
        if(Boolean.getBoolean("deadlockmc.qa.rejuv")){rejuvIntegration(c,match,arena);return;}
        Set<UUID> wave0=new HashSet<>(),roster=new HashSet<>();Map<UUID,Double> initialZ=new HashMap<>();
        long[] counters={0,0};int[] maxima={0,0,0,0}; double[] maxTravel={0};
        for(int tick:new int[]{160,320,520,740,1000,1200}){
            c.waitAndRun(tick,()->{
                List<MobEntity> all=npcs(arena);var players=match.participants();
                System.out.printf("WORLD-LIVE tick=%d heroes=%d actors=%d displays=%d aggregateWallet=%d walkersDown=%d/%d%n",
                    tick,players.size(),all.size(),art(arena),players.stream().mapToInt(match::souls).sum(),Services.find(ObjectiveProgress.class).orElseThrow().destroyedEnemyWalkers(0),Services.find(ObjectiveProgress.class).orElseThrow().destroyedEnemyWalkers(1));
                for(var e:players){initialZ.putIfAbsent(e.getUuid(),e.getZ());maxTravel[0]=Math.max(maxTravel[0],Math.abs(e.getZ()-initialZ.get(e.getUuid())));if(e.getHealth()<e.getMaxHealth()-.01)maxima[2]++;roster.add(e.getUuid());}
                maxima[0]=Math.max(maxima[0],players.size());maxima[1]=Math.max(maxima[1],all.size());maxima[3]=Math.max(maxima[3],art(arena));for(var e:all)if(e.getName().getString().contains("candle"))wave0.add(e.getUuid());
                if(tick==160){ok(arena.getBlockState(new BlockPos(0,80,2)).getBlock()!=Blocks.AIR,"missing Broadway bridge");ok(arena.getBlockState(new BlockPos(-47,80,0)).getBlock()!=Blocks.AIR,"missing York");}
            });
        }
        c.waitAndRun(1240,()->{
            System.out.printf("WORLD-SUMMARY uniqueHeroes=%d uniqueTroopers=%d maxLiveHeroes=%d maxLiveActors=%d renderedStatues=%d maxTravelZ=%.1f damagedHeroSnapshots=%d%n",roster.size(),wave0.size(),maxima[0],maxima[1],maxima[3],maxTravel[0],maxima[2]);
            ok(roster.size()>=12&&maxima[0]==12,"did not see both full natural teams");ok(wave0.size()>=28,"second wave did not spawn");ok(maxTravel[0]>8,"bots remained at spawn");
            ok(maxima[3]>=31,"missing guardian, walker, shrine or mid-boss display");
            // Directed checks, clearly separate from the natural-play census above.
            var all=npcs(arena);var attacker=match.participants().stream().filter(p->match.team(p)==0).findFirst().orElseThrow();
            var walker=all.stream().filter(p->p.getName().getString().contains("walker")&&match.team(p)==1&&p.getX()>20&&!p.getName().getString().contains("gate")).findFirst().orElseThrow();
            if(walker.getCommandTags().contains("deadlockmc_locked")){
                float before=walker.getHealth();walker.damage(arena.getDamageSources().mobAttack((LivingEntity)attacker),30);ok(before==walker.getHealth(),"protected walker took damage");
                var guardian=all.stream().filter(p->p.getName().getString().endsWith("guardian")&&!p.getName().getString().contains("base")&&match.team(p)==1&&p.getX()>20).findFirst().orElseThrow();
                int wallet=match.souls(attacker);guardian.damage(arena.getDamageSources().mobAttack((LivingEntity)attacker),9999);
                ok(!guardian.isAlive(),"directed guardian KO failed");ok(!walker.isInvulnerable(),"lane did not unlock");ok(match.souls(attacker)>wallet,"objective team bounty absent");
                System.out.printf("WORLD-DIRECTED guardianKO=true walkerProtectedBefore=true walkerOpenAfter=true wallet=%d->%d%n",wallet,match.souls(attacker));
            }else System.out.println("WORLD-DIRECTED walker already unlocked by natural push");
            cmd.executeWithPrefix(srv.getCommandSource(),"deadlock stop");ok(!match.active(),"stop failed");
        });
        c.waitAndRun(1270,()->{ok(npcs(arena).isEmpty()&&art(arena)==0,"actors/sculptures leaked after match stop");System.out.println("WORLD-CLEANUP ownedActors=0 ownedDisplays=0");
            if(!Boolean.getBoolean("deadlockmc.qa.long")){c.complete();return;}
            cmd.executeWithPrefix(srv.getCommandSource(),"deadlock exhibition");ok(match.active(),"second round not started");
        });
        // Do not enqueue timed actions while TestState is iterating the same callback map.
        if(Boolean.getBoolean("deadlockmc.qa.long")){
            for(int t=1770;t<=29270;t+=500){int at=t;c.runAtTick(at,()->{
                if(!match.active()){System.out.println("WORLD-LONG naturalVictory=true checkpoint="+(at-1270));cmd.executeWithPrefix(srv.getCommandSource(),"deadlock stop");c.complete();return;}
                var all=npcs(arena);int structures=(int)all.stream().filter(e->e.getCommandTags().contains("deadlockmc_structure")).count();
                System.out.printf("WORLD-LONG tick=%d heroes=%d actors=%d structuresAlive=%d walkersDown=%d/%d wallet=%d%n",at-1270,match.participants().size(),all.size(),structures,Services.find(ObjectiveProgress.class).orElseThrow().destroyedEnemyWalkers(0),Services.find(ObjectiveProgress.class).orElseThrow().destroyedEnemyWalkers(1),match.participants().stream().mapToInt(match::souls).sum());
            });}
            c.runAtTick(29370,()->{
                boolean natural=!match.active();System.out.println("WORLD-LONG naturalVictory="+natural+" at 28100 ticks");
                if(!natural){
                    // Force no world state via API: finish by dealing actual damage to the remaining target entities, in their required order.
                    var attacker=match.participants().stream().filter(e->match.team(e)==0).findFirst().orElseThrow();
                    int downs=0;
                    for(String kind:new String[]{"guardian","walker","base guardian","shrine","patron","weakened"}){
                        for(var v:npcs(arena))if(v.getCommandTags().contains("deadlockmc_structure")&&match.team(v)==1&&v.getName().getString().equals("◇ "+kind)&&!v.isInvulnerable()){
                            v.damage(arena.getDamageSources().mobAttack(attacker),9999);downs++;}
                    }
                    ok(!match.active(),"objective chain did not finish round");System.out.println("WORLD-LONG directedEnd=true downs="+downs);
                }
                cmd.executeWithPrefix(srv.getCommandSource(),"deadlock stop");c.complete();
            });
        }
    }
    /** Uses an actual boss and its natural crystal. Only positioning, initial boss KO and final hero KO are directed. */
    static void rejuvIntegration(TestContext c,MatchAccess match,ServerWorld w){
        var damage=Services.find(DamageService.class).orElseThrow();var weapons=Services.find(CombatService.class).orElseThrow();
        final LivingEntity[] state=new LivingEntity[2];boolean[] charging={false};
        c.runAtTick(180,()->{
            var boss=npcs(w).stream().filter(e->e.getName().getString().equals("mid boss")).findFirst().orElseThrow();
            var attacker=match.participants().iterator().next();
            ok(boss.damage(w.getDamageSources().mobAttack(attacker),9999)&&!boss.isAlive(),"directed boss KO failed");
        });
        c.runAtTick(335,()->{
            state[0]=match.participants().stream().filter(e->match.team(e)==0).findFirst().orElseThrow();
            var crystals=npcs(w).stream().filter(e->e.getName().getString().equals("rejuvenator")).toList();
            ok(crystals.size()==3,"expected three living natural crystals in the pit, found "+crystals.size());
            for(var crystal:crystals){
                ok(crystal.getCommandTags().contains("deadlockmc_rejuv_crystal"),"production drop has no combat tag");
                ok(Math.abs(crystal.getX())<7&&Math.abs(crystal.getZ())<7&&crystal.getY()>=70&&crystal.getY()<79,"crystal outside pit");
                ok(w.isSpaceEmpty(crystal,crystal.getBoundingBox()),"crystal spawned in solid terrain at "+crystal.getBlockPos());
            }
            System.out.println("WORLD-REJUV-PIT liveCrystals=3 collisionFree=true");
            state[1]=crystals.get(0);
            // This platform is in the disposable GameTest arena, far above ordinary bot routes.
            for(int x=-2;x<=2;x++)for(int z=-2;z<=4;z++)w.setBlockState(new BlockPos(x,153,z),Blocks.STONE.getDefaultState());
            state[1].refreshPositionAndAngles(.5,154,2.5,0,0);state[1].setVelocity(0,0,0);
            ok(!damage.damage(state[0],state[1],100,DamageService.Kind.BULLET)&&!damage.damage(state[0],state[1],100,DamageService.Kind.SPIRIT)
               &&!damage.damage(state[0],state[1],100,DamageService.Kind.MELEE)&&state[1].isAlive(),"unearned crystal pickup");
        });
        for(int i=336;i<380;i++)c.runAtTick(i,()->{
            var a=state[0];var b=state[1];if(!b.isAlive())return;
            a.refreshPositionAndAngles(.5,154,.5,0,0);a.setVelocity(0,0,0);
            a.lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES,b.getBoundingBox().getCenter());
            if(!charging[0])charging[0]=weapons.melee(a,true);
        });
        c.runAtTick(381,()->{
            var a=state[0];ok(charging[0]&&!state[1].isAlive(),"completed combat heavy did not claim real crystal");
            a.refreshPositionAndAngles(.5,154,.5,0,0);a.setVelocity(0,0,0);
            var enemy=match.participants().stream().filter(e->match.team(e)==1).findFirst().orElseThrow();int wallet=match.souls(enemy);
            ok(a.damage(w.getDamageSources().mobAttack(enemy),9999)&&!a.isAlive(),"directed hero KO failed");
            ok(match.respawnTicksRemaining(a)==60&&match.souls(enemy)==wallet,"real crystal did not suppress bounty and grant 60-tick revive");
        });
        c.runAtTick(443,()->{
            var revived=w.getEntity(state[0].getUuid());ok(revived instanceof LivingEntity&&revived!=state[0]&&revived.isAlive(),"bot did not return by tick 62");
            ok(revived.getY()>=153&&revived.getY()<155,"safe revive should return near the knockout, not the fountain");
            var hero=(LivingEntity)revived;var enemy=match.participants().stream().filter(e->match.team(e)==1).findFirst().orElseThrow();int wallet=match.souls(enemy);
            hero.damage(w.getDamageSources().mobAttack(enemy),9999);
            ok(match.respawnTicksRemaining(hero)>60&&match.souls(enemy)>wallet,"credit reused or second KO bounty missing");
            System.out.println("WORLD-REJUV actualBossDrop=true rawHitsRejected=true chargedHeavyClaim=true protectedRespawn=60 safeReturn=true secondKO=normal");
            w.getServer().getCommandManager().executeWithPrefix(w.getServer().getCommandSource(),"deadlock stop");c.complete();
        });
    }
}
