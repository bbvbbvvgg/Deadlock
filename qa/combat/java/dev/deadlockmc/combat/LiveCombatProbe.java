package dev.deadlockmc.combat;
import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.*;
import net.minecraft.util.math.*;
import java.util.*;
import org.slf4j.LoggerFactory;

/** Dev-only integration fixture: not part of src/main or production jar. Real ServerWorld/raycasts/hurt events. */
public class LiveCombatProbe implements FabricGameTest {
    private static final class Fixture implements MatchAccess {
        final ServerWorld world; final Map<UUID,Integer> teams=new HashMap<>();final Map<UUID,String> heroes=new HashMap<>();
        Fixture(ServerWorld w){world=w;}
        public boolean active(){return true;} public boolean participant(LivingEntity e){return teams.containsKey(e.getUuid());}
        public int team(LivingEntity e){return teams.getOrDefault(e.getUuid(),-1);}
        public String hero(LivingEntity e){return heroes.getOrDefault(e.getUuid(),"holliday");} public boolean selectHero(LivingEntity e,String id){return false;}
        public int souls(LivingEntity e){return 0;} public boolean spendSouls(LivingEntity e,int n){return false;}
        public void addSouls(LivingEntity e,int n){} public int level(LivingEntity e){return 1;}
        public ServerWorld world(){return world;} public long tick(){return world.getTime();}
    }
    private static CowEntity cow(TestContext c,Fixture f,Vec3d pos,int team){
        CowEntity e=c.spawnMob(EntityType.COW,pos);e.setAiDisabled(true);e.setNoGravity(true);
        e.setPersistent();e.addCommandTag("deadlockmc_actor");f.teams.put(e.getUuid(),team);return e;
    }
    private static void aim(LivingEntity a,LivingEntity b,double heightFraction){
        Vec3d target=new Vec3d(b.getX(),b.getY()+b.getHeight()*heightFraction,b.getZ());
        Vec3d v=target.subtract(a.getEyePos());
        float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z)),pitch=(float)-Math.toDegrees(Math.atan2(v.y,Math.sqrt(v.x*v.x+v.z*v.z)));
        a.setYaw(yaw);a.setPitch(pitch);a.setHeadYaw(yaw);
    }
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = 200)
    public void liveBallisticsAndParry(TestContext c){
        Fixture f=new Fixture(c.getWorld()); CombatModule combat=new CombatModule(f);
        CowEntity a=cow(c,f,new Vec3d(2.5,2,1.5),0),b=cow(c,f,new Vec3d(2.5,2,6.5),1);
        c.setBlockState(2,2,4,Blocks.STONE);c.setBlockState(2,3,4,Blocks.STONE);
        c.runAtEveryTick(combat::tick);
        float[] hp={b.getHealth(),0,0};int[] n={0,0};boolean[] headSeen={false};
        Services.register(ItemHitHooks.class,new ItemHitHooks(){
            @Override public float beforeDamage(LivingEntity source,LivingEntity dest,DamageService.Kind kind,float value,boolean head){
                n[0]++;return value;
            }
            @Override public void afterDamage(LivingEntity source,LivingEntity dest,DamageService.Kind kind,float dealt,boolean head){
                n[1]++;headSeen[0]|=head;
            }
        });
        c.runAtTick(3,()->{
            aim(a,b,.5);c.assertTrue(combat.fire(a),"valid trigger with wall");c.assertTrue(b.getHealth()==hp[0],"wall blocks hit");
            c.assertTrue(n[1]==0,"no item proc through wall");c.setBlockState(2,2,4,Blocks.AIR);c.setBlockState(2,3,4,Blocks.AIR);
        });
        c.runAtTick(19,()->{
            aim(a,b,.43);c.assertTrue(combat.fire(a),"body trigger");hp[1]=hp[0]-b.getHealth();
            c.assertTrue(hp[1]>.01f,"unobstructed body shot did real damage");c.assertTrue(n[1]==1,"one item proc on hit");
            c.assertTrue(!headSeen[0],"body does not report critical");
        });
        c.runAtTick(35,()->{
            float old=b.getHealth();aim(a,b,.95);c.assertTrue(combat.fire(a),"head trigger");hp[2]=old-b.getHealth();
            c.assertTrue(headSeen[0]&&hp[2]>hp[1]*1.3f,"geometric headshot larger than body");
            f.teams.put(b.getUuid(),0);
        });
        c.runAtTick(51,()->{
            float old=b.getHealth();aim(a,b,.55);combat.fire(a);
            c.assertTrue(old==b.getHealth(),"allies immune");f.teams.put(b.getUuid(),1);
            b.addCommandTag("deadlockmc_locked");
        });
        c.runAtTick(67,()->{
            float old=b.getHealth();aim(a,b,.55);combat.fire(a);
            c.assertTrue(old==b.getHealth(),"objective lock wins over gun");b.removeScoreboardTag("deadlockmc_locked");
            Vec3d dest=a.getPos().add(0,0,1.7);b.refreshPositionAndAngles(dest.x,dest.y,dest.z,180,0);
        });
        c.runAtTick(70,()->{
            float old=b.getHealth();aim(a,b,.52);c.assertTrue(combat.parry(b),"defender starts parry");
            c.assertTrue(combat.melee(a,false),"attacker issues light melee");c.assertTrue(combat.isStunned(a),"parry stuns real attacker");
            c.assertTrue(b.getHealth()==old,"parried hit inflicts no damage");c.assertTrue(!combat.fire(a),"stun denies subsequent shot");
        });
        c.runAtTick(110,()->{
            c.assertTrue(!combat.isStunned(a),"stun expired");b.discard();
            CowEntity orb=cow(c,f,new Vec3d(2.5,2,5.5),-1);orb.addCommandTag("deadlockmc_neutral");orb.addCommandTag("deadlockmc_orb");orb.setHealth(1);
            aim(a,orb,.52);combat.fire(a);c.assertTrue(!orb.isAlive(),"neutral soul target secured by ray");
            LoggerFactory.getLogger("deadlock-combat-qa").info("PASS wall=0 body={} head={} ally=0 locked=0 parry=stun orb=dead beforeHooks={} afterHooks={}",hp[1],hp[2],n[0],n[1]);
        });
        CowEntity[] projectileTargets=new CowEntity[3];float[] before=new float[3];
        c.runAtTick(122,()->{
            f.heroes.put(a.getUuid(),"celeste");projectileTargets[0]=cow(c,f,new Vec3d(2.5,2,6.6),1);
            before[0]=projectileTargets[0].getHealth();aim(a,projectileTargets[0],.52);
            c.assertTrue(combat.fire(a),"launched slow sky projectile");c.assertTrue(projectileTargets[0].getHealth()==before[0],"slow projectile cannot hit five blocks instantly");
        });
        c.runAtTick(127,()->{
            c.assertTrue(projectileTargets[0].getHealth()<before[0],"traveling projectile hits in later server ticks");
            projectileTargets[0].discard();f.heroes.put(a.getUuid(),"viscous");
            projectileTargets[0]=cow(c,f,new Vec3d(2.5,2,5.6),1);
            projectileTargets[1]=cow(c,f,new Vec3d(3.9,2,5.5),1);projectileTargets[2]=cow(c,f,new Vec3d(.6,2,5.5),1);
            for(int y=1;y<=4;y++)for(int z=4;z<=6;z++)c.setBlockState(1,y,z,Blocks.STONE);
            for(int i=0;i<3;i++)before[i]=projectileTargets[i].getHealth();
            aim(a,projectileTargets[0],.5);c.assertTrue(combat.fire(a,true),"launched Viscous alt");
        });
        c.runAtTick(135,()->{
            float direct=before[0]-projectileTargets[0].getHealth(),splash=before[1]-projectileTargets[1].getHealth(),hidden=before[2]-projectileTargets[2].getHealth();
            c.assertTrue(direct>0&&splash>0&&hidden==0,"real splash hits exposed target and respects a solid wall");
            LoggerFactory.getLogger("deadlock-combat-qa").info("PASS slow projectile not instant; Viscous alt direct={} exposedSplash={} wallSplash={}",direct,splash,hidden);
            for(var e:projectileTargets)e.discard();
        });
        CowEntity[] crystal={null};
        c.runAtTick(142,()->{
            f.heroes.put(a.getUuid(),"holliday");crystal[0]=cow(c,f,new Vec3d(2.5,2,3.2),-1);
            crystal[0].addCommandTag("deadlockmc_neutral");crystal[0].addCommandTag("deadlockmc_orb");crystal[0].addCommandTag("deadlockmc_rejuv_crystal");
            crystal[0].setHealth(1);aim(a,crystal[0],.52);
            c.assertTrue(!combat.damage(a,crystal[0],10,DamageService.Kind.SPIRIT),"spell cannot claim crystal");
            c.assertTrue(!combat.damage(a,crystal[0],10,DamageService.Kind.MELEE),"raw melee event alone cannot claim crystal");
            c.assertTrue(combat.fire(a)&&crystal[0].isAlive(),"gun does not claim tagged crystal");
        });
        c.runAtTick(150,()->{
            aim(a,crystal[0],.52);c.assertTrue(combat.melee(a,false)&&crystal[0].isAlive(),"light melee does not claim crystal");
            a.addCommandTag("deadlockmc_urn_carrier");
            c.assertTrue(!combat.fire(a)&&!combat.parry(a)&&!combat.melee(a,true),"urn blocks weapons");
            a.removeScoreboardTag("deadlockmc_urn_carrier");
        });
        c.runAtTick(171,()->{aim(a,crystal[0],.52);c.assertTrue(combat.melee(a,true),"real heavy windup");});
        c.runAtTick(187,()->{
            c.assertTrue(!crystal[0].isAlive(),"completed heavy melee claims crystal");
            a.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS,10,12));
            c.assertTrue(!combat.isStunned(a),"slow alone is not ability stun");
            a.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.WEAKNESS,10,5));
            c.assertTrue(combat.isStunned(a),"ability stun denies weapons");
            LoggerFactory.getLogger("deadlock-combat-qa").info("PASS rejuvenator ignores spell/gun/raw melee/light; actual heavy claimed; urn carrier and hero stun enforced.");c.complete();
        });
    }
}
