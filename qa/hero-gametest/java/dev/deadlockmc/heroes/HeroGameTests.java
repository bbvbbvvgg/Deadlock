package dev.deadlockmc.heroes;
import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.*;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.*;
import net.minecraft.util.math.*;
import java.util.*;
/** Real server world + entities, controlled teams/clock/damage sink; isolates actual hero logic.
 * Does not replace the end-to-end six-module match test. No test fixture is shipped in the game jar. */
public class HeroGameTests implements FabricGameTest {
 static final class G implements MatchAccess {
  final ServerWorld w;final PigEntity a,b,ally;final String id;long t;int ap=8;int hits;
  G(TestContext c,String id){w=c.getWorld();this.id=id;Vec3d p=c.getAbsolute(new Vec3d(1.5,8,1.5));a=pig(p);b=pig(p.add(0,0,4));ally=pig(p.add(1,0,3));a.setYaw(0);a.setPitch(0);b.setYaw(0);b.setPitch(0);}
  PigEntity pig(Vec3d v){var e=Objects.requireNonNull(EntityType.PIG.create(w));e.refreshPositionAndAngles(v.x,v.y,v.z,0,0);e.setAiDisabled(true);e.setNoGravity(true);w.spawnEntity(e);return e;}
  public boolean active(){return true;} public boolean participant(LivingEntity x){return x==a||x==b||x==ally;}public int team(LivingEntity x){return x==b?1:x==a||x==ally?0:-1;}
  public String hero(LivingEntity x){return x==a?id:"abrams";}public boolean selectHero(LivingEntity x,String id){return false;}public int souls(LivingEntity x){return 0;}public boolean spendSouls(LivingEntity x,int n){return false;}public int abilityPoints(LivingEntity x){return ap;}public boolean spendAbilityPoints(LivingEntity x,int n){if(n<0||ap<n)return false;ap-=n;return true;}public void addSouls(LivingEntity x,int n){}public int level(LivingEntity x){return 1;}public long tick(){return t;} public ServerWorld world(){return w;}public Collection<LivingEntity> participants(){return List.of(a,b,ally);}
  void step(HeroEngine e,int ticks){for(int i=0;i<ticks;i++){t++;e.tick();}}
  boolean hurt(LivingEntity src,LivingEntity dst,float hp,DamageService.Kind kind){hits++;dst.timeUntilRegen=0;return dst.damage(dst.getDamageSources().mobAttack(src),hp);}
 }
 interface Check {void run(G g,HeroEngine e);}
 static void test(TestContext c,String id,Check f){G g=new G(c,id);HeroEngine e=new HeroEngine(g,g::hurt);try{e.tick();f.run(g,e);c.complete();}finally{e.clear();g.a.discard();g.b.discard();g.ally.discard();}}
 static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void abrams(TestContext c){test(c,"abrams",(g,e)->{g.a.setHealth(6);float old=g.b.getHealth();ok(e.cast(g.a,0)&&!e.cast(g.a,0),"siphon duplicate cooldown");g.step(e,7);ok(g.a.getHealth()>6&&g.b.getHealth()<old,"real siphon transfer");ok(!e.cast(g.a,2),"passive cannot consume");e.after(g.b,g.a,4,DamageService.Kind.MELEE);ok(e.st(g.a).healDebt>0,"heal reserve");ok(e.cast(g.a,3)&&g.a.getVelocity().y>.5,"impact launches");ok(e.upgrade(g.a,0)&&e.upgrade(g.a,0)&&e.upgrade(g.a,0)&&!e.upgrade(g.a,0)&&g.ap==0,"tier costs 1/2/5");});}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void infernus(TestContext c){test(c,"infernus",(g,e)->{ok(e.cast(g.a,0),"napalm");ok(e.before(g.a,g.b,2,DamageService.Kind.BULLET)>2,"napalm amp");int prev=g.hits;for(int i=0;i<13;i++)e.after(g.a,g.b,.1f,DamageService.Kind.BULLET);g.step(e,12);ok(g.hits>prev,"afterburn buildup DOT");prev=g.hits;ok(e.cast(g.a,3),"arm delayed combustion");ok(g.hits==prev,"ult should not instantly explode");g.step(e,66);ok(g.b.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.WEAKNESS),"delayed area stun");});}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void billy(TestContext c){test(c,"billy",(g,e)->{ok(e.cast(g.a,2),"blasted");e.after(g.a,g.b,.6f,DamageService.Kind.MELEE);ok(e.before(g.a,g.b,1,DamageService.Kind.BULLET)>1,"wrecked amp");ok(e.cast(g.a,3),"chain locked");g.step(e,57);ok(g.hits>0&&g.b.getVelocity().z<0,"chain yank towards caster");});}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void kelvin(TestContext c){test(c,"kelvin",(g,e)->{float prev=g.b.getHealth();g.ally.setHealth(4);ok(e.cast(g.a,0),"grenade cast");g.step(e,6);ok(g.ally.getHealth()>4&&g.b.getHealth()<prev,"team heal vs enemy damage");ok(e.cast(g.a,3)&&!e.leases.isEmpty(),"solid temporary shelter");var lease=e.leases.values().iterator().next();ok(g.w.getBlockState(lease.pos()).equals(lease.ours()),"world gained ice");g.b.refreshPositionAndAngles(g.a.getX()+14,g.a.getY(),g.a.getZ(),0,0);ok(e.before(g.a,g.b,3,DamageService.Kind.BULLET)==0,"dome boundary stops bullet");e.clear();ok(g.w.getBlockState(lease.pos()).equals(lease.old()),"world restored exactly");});}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void vindicta(TestContext c){test(c,"vindicta",(g,e)->{int hit=g.hits;ok(e.cast(g.a,3)&&g.hits==hit,"scope without shot");g.step(e,20);ok(e.cast(g.a,3)&&g.hits==hit+1,"charged shot");ok(!e.cast(g.a,3),"between-charge lock");ok(e.cast(g.a,1)&&e.st(g.a).flight>0,"flight active");ok(e.resetCooldowns(g.a,3)&&e.ready(g.a,3),"echo of active slot");});}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void shiv(TestContext c){test(c,"shiv",(g,e)->{float hp=e.before(g.b,g.a,8,DamageService.Kind.BULLET);ok(hp<8&&Math.abs(hp+e.st(g.a).deferred-8)<.001f,"deferral preserves total");float old=e.st(g.a).deferred;ok(e.cast(g.a,2)&&e.st(g.a).deferred<old,"purge deferred pool");ok(e.cast(g.a,0),"knife");int hits=g.hits;g.step(e,20);ok(g.hits>hits,"bleed dispatched");g.b.setHealth(1);ok(e.cast(g.a,3)&&!g.b.isAlive()&&e.st(g.a).execute>g.t,"execution/recast");});}
 @GameTest(templateName=FabricGameTest.EMPTY_STRUCTURE) public void drifter(TestContext c){test(c,"drifter",(g,e)->{ok(e.cast(g.a,1)&&e.st(g.a).mark==g.b,"mark acquired");Vec3d old=g.a.getPos();ok(e.cast(g.a,1),"mark follow-up");ok(g.a.getPos().distanceTo(old)>1,"actual teleport");ok(e.cast(g.a,3)&&g.b.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.DARKNESS),"darkness");});}
}
