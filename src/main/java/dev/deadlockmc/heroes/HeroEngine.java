package dev.deadlockmc.heroes;

import dev.deadlockmc.api.*;
import net.minecraft.block.*;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.effect.*;
import net.minecraft.particle.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import java.util.*;
import java.util.function.IntConsumer;

/** Server-thread-only runtime. No client-supplied target, damage, world coordinate or cooldown. */
final class HeroEngine implements AbilityService, DamageHooks {
 final MatchAccess game;
 private final DamageService fixtureDamage;
 static final UUID HP_MOD=UUID.fromString("1242f46b-6fa3-4f37-8b05-d62f9ff0c6a9");
 record Pair(UUID source,UUID target){}
 record Burn(double progress,long until){}
 record Lease(ServerWorld w,BlockPos pos,BlockState ours,BlockState old,long until){}
 record Dome(ServerWorld w,Vec3d center,double radius,long until){}
 record Task(LivingEntity owner,long start,long until,int interval,IntConsumer run){}
 static final class State {final String id;final KitClock clock=new KitClock(); LivingEntity mark;long marked,blasted,execute,scoped;long lastHeal;float healDebt,deferred,rage,drifterBonus,snipeBonus;long lastHit;int flight;State(String id){this.id=id;}}
 final Map<UUID,State> states=new HashMap<>();final Map<UUID,LivingEntity> altered=new HashMap<>();
 final Map<Pair,Burn> burn=new HashMap<>();final Map<Pair,Long> napalm=new HashMap<>(),wrecked=new HashMap<>();final Map<Pair,Long> bleedExpiry=new HashMap<>();final Map<Pair,Integer> bleedStacks=new HashMap<>();
 final ArrayList<Task> tasks=new ArrayList<>(); final ArrayList<Dome> domes=new ArrayList<>();final Map<BlockPos,Lease> leases=new HashMap<>();
 long round=Long.MIN_VALUE, now;boolean live,repaying;
 HeroEngine(MatchAccess game){this(game,null);}
 HeroEngine(MatchAccess game,DamageService isolatedTestDamage){this.game=game;this.fixtureDamage=isolatedTestDamage;}
 State st(LivingEntity e){String id=game.hero(e);var old=states.get(e.getUuid());if(old!=null&&old.id.equals(id))return old;var x=new State(id);states.put(e.getUuid(),x);return x;}
 boolean legal(LivingEntity e){return e!=null&&game.active()&&game.participant(e)&&e.isAlive()&&e.getWorld()==game.world()&&HeroRoster.playable(game.hero(e));}
 boolean enemy(LivingEntity a,LivingEntity b){return b!=null&&b.isAlive()&&b.getWorld()==a.getWorld()&&game.enemies(a,b);}
 boolean impaired(LivingEntity e){return Services.find(CombatService.class).map(x->x.isStunned(e)).orElse(false)||StatsProvider.get(e,"silenced")>0||StatsProvider.get(e,"stunned")>0;}
 double val(LivingEntity e,int slot,String k,double fallback){State s=st(e);return HeroRoster.get(s.id).skills().get(slot).value(k,fallback,s.clock.rank(slot),StatsProvider.get(e,"spirit_power")*(1+StatsProvider.get(e,"spirit_power_mult")));}
 double range(LivingEntity e,double n){return Math.max(1,Math.min(96,n*(1+StatsProvider.get(e,"ability_range_mult"))));}
 int duration(LivingEntity e,double s){return Math.max(1,Math.min(1200,(int)Math.round(20*s*(1+StatsProvider.get(e,"ability_duration_mult")))));}
 int cd(LivingEntity e,int s){return Math.max(4,(int)Math.round(20*val(e,s,"AbilityCooldown",10)*MathHelper.clamp(1-StatsProvider.get(e,"cooldown_reduction"),.25,2)));}
 int cap(LivingEntity e,int s){return Math.max(1,(int)val(e,s,"AbilityCharges",1));}
 int wait(LivingEntity e,int s){return (int)st(e).clock.waitTicks(s,now,cap(e,s),cd(e,s));}
 boolean passive(LivingEntity e,int s){return s==2&&("abrams".equals(game.hero(e))||"infernus".equals(game.hero(e)));}
 @Override public boolean ready(LivingEntity e,int slot){return KitClock.slot(slot)&&legal(e)&&!passive(e,slot)&&!impaired(e)&&(recast(e,slot)||st(e).clock.ready(slot,now,cap(e,slot),cd(e,slot)));}
 boolean recast(LivingEntity e,int s){var x=st(e);return (s==1&&x.id.equals("drifter")&&enemy(e,x.mark)&&x.marked>now)||(s==3&&x.id.equals("shiv")&&x.execute>now)||(s==3&&x.id.equals("vindicta")&&x.scoped>now);}
 @Override public boolean cast(LivingEntity e,int slot){
  if(!ready(e,slot))return false;
  boolean repeat=recast(e,slot);if(!Kits.run(this,e,slot))return false;
  if(!repeat)st(e).clock.consume(slot,now,cap(e,slot),cd(e,slot),Math.max(3,HeroRoster.get(st(e).id).skills().get(slot).lock()));return true;
 }
 @Override public boolean upgrade(LivingEntity e,int slot){if(!KitClock.slot(slot)||!legal(e))return false;var s=st(e);int price=s.clock.nextPrice(slot);if(price<1||!game.spendAbilityPoints(e,price))return false;return s.clock.promote(slot);}
 public boolean resetCooldowns(LivingEntity e,int slot){if(!legal(e)||(slot!=-1&&!KitClock.slot(slot)))return false;st(e).clock.reset(slot);return true;}
 @Override public float before(LivingEntity a,LivingEntity b,float hp,DamageService.Kind kind){
  if(!game.active()||a==null||b==null||a.getWorld()!=game.world()||b.getWorld()!=game.world())return hp;
  for(Dome z:domes)if(z.until>now&&(a.getPos().squaredDistanceTo(z.center)<=z.radius*z.radius)!=(b.getPos().squaredDistanceTo(z.center)<=z.radius*z.radius))return 0;
  Pair k=new Pair(a.getUuid(),b.getUuid());
  if(legal(a)){State s=st(a);if(napalm.getOrDefault(k,0L)>now)hp*=1+val(a,0,"IncomingDamagePercentFromCaster",16)/100.;
   if(s.id.equals("billy")&&s.blasted>now&&kind==DamageService.Kind.BULLET&&wrecked.getOrDefault(k,0L)>now)hp*=1+val(a,2,"BulletDamageAmp",10)/100.;
   if(s.id.equals("drifter")&&game.participant(b)&&isolated(b)){hp*=1+val(a,2,"AmpDamagePercent",15)/100.;if(kind==DamageService.Kind.BULLET)hp*=1+s.drifterBonus;}
   if(s.id.equals("vindicta")&&kind==DamageService.Kind.BULLET){hp*=1+s.snipeBonus;if(s.flight>0)hp+=val(a,1,"MagicDamagePerBullet",10)/40.;}
   if(s.id.equals("shiv")&&s.rage>=99)hp*=1+val(a,3,"BuffDamage",8)/100.;
  }
  if(legal(b)&&"shiv".equals(game.hero(b))&&!repaying&&hp>0){float part=hp*(float)MathHelper.clamp(val(b,2,"DamagePctDeferred",25)/100.,0,.65);st(b).deferred+=part;hp-=part;}return Math.max(0,hp);
 }
 boolean isolated(LivingEntity e){for(LivingEntity o:game.participants())if(o!=e&&o.isAlive()&&game.team(o)==game.team(e)&&e.squaredDistanceTo(o)<400)return false;return true;}
 @Override public void after(LivingEntity a,LivingEntity b,float dealt,DamageService.Kind kind){
  if(dealt<=0||!game.active()||a==null||b==null)return;
  if(legal(b)&&st(b).id.equals("abrams")){st(b).healDebt+=dealt*(float)Math.max(0,val(b,2,"RegenIncomingDamagePercent",13)/100.);st(b).lastHeal=now+400;}
  if(!legal(a))return;State s=st(a);Pair k=new Pair(a.getUuid(),b.getUuid());
  if(s.id.equals("billy")&&kind==DamageService.Kind.MELEE){wrecked.put(k,now+140);if(s.blasted>now){s.blasted=Math.min(now+700,s.blasted+56);buff(a,StatusEffects.ABSORPTION,60,0);}mag(a,.35);}
  if(s.id.equals("shiv")){s.rage=Math.min(100,s.rage+dealt*9);s.lastHit=now;}
  if(s.id.equals("drifter")&&!b.isAlive()&&game.participant(b)&&isolated(b))s.drifterBonus+=.03f;
  if(s.id.equals("infernus")&&kind==DamageService.Kind.BULLET&&enemy(a,b)){
   Burn old=burn.get(k);double sum=(old==null||old.until<now?0:old.progress)+val(a,2,"BuildUpBulletPercentPerHit",8.1);
   if(sum>=100){sum=0;dot(a,b,60,10,val(a,2,"DPS",14)/2,ParticleTypes.FLAME);}burn.put(k,new Burn(sum,now+200));}
 }
 void mag(LivingEntity e,double f){Services.find(CombatService.class).ifPresent(x->x.restoreMagazine(e,f));}
 void tick(){
  if(!game.active()){if(live)clear();return;}if(!live||round!=game.roundId()){clear();live=true;round=game.roundId();}
  now=game.tick();
  for(LivingEntity e:game.participants())if(legal(e)){
   var s=st(e);if(now%10==0||!altered.containsKey(e.getUuid()))applyHealth(e);
   if(s.flight>0){s.flight--;e.fallDistance=0;double y=e.isSneaking()?-.12:MathHelper.clamp(-e.getPitch()/210.,-.11,.14);e.setVelocity(e.getVelocity().x,y,e.getVelocity().z);e.velocityModified=true;}
   if(now%10==0){if(s.healDebt>0){float h=(float)Math.min(s.healDebt,s.healDebt*10/Math.max(10,s.lastHeal-now));e.heal(h);s.healDebt-=h;}
    if(s.deferred>.005){float d=Math.min(s.deferred,Math.max(.06f,s.deferred/6));repaying=true;try{if(e.damage(e.getDamageSources().magic(),d))s.deferred-=d;}finally{repaying=false;}}
    if(s.id.equals("shiv")&&now-s.lastHit>240)s.rage=Math.max(0,s.rage-2.5f);}
  }
  // Snapshot avoids concurrent modification when one delayed cast schedules another effect.
  for(Task t:List.copyOf(tasks)){if(!legal(t.owner)||now>t.until){tasks.remove(t);continue;}long elapsed=now-t.start;if(elapsed>=0&&elapsed%t.interval==0)t.run.accept((int)elapsed);}
  if(now%5==0){domes.removeIf(z->z.until<=now);leases.values().removeIf(x->{if(x.until<=now){restore(x);return true;}return false;});}
  if(now%20==0){burn.values().removeIf(x->x.until<now);napalm.values().removeIf(x->x<now);wrecked.values().removeIf(x->x<now);altered.entrySet().removeIf(x->{if(!legal(x.getValue())){unhealth(x.getValue());return true;}return false;});}
 }
 void clear(){for(var e:altered.values())unhealth(e);altered.clear();for(var v:leases.values())restore(v);leases.clear();domes.clear();tasks.clear();states.clear();burn.clear();napalm.clear();wrecked.clear();bleedStacks.clear();bleedExpiry.clear();live=false;}
 void applyHealth(LivingEntity e){var a=e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);if(a==null)return;double base=Math.max(1,(HeroRoster.get(game.hero(e)).health()+StatsProvider.get(e,"max_health"))*(1+StatsProvider.get(e,"max_health_mult")))-a.getBaseValue();var prev=a.getModifier(HP_MOD);if(prev!=null&&Math.abs(prev.getValue()-base)<.001)return;
  float ratio=e.getHealth()/Math.max(1,e.getMaxHealth());if(prev!=null)a.removeModifier(HP_MOD);a.addTemporaryModifier(new EntityAttributeModifier(HP_MOD,"Deadlock Hero Vitality",base,EntityAttributeModifier.Operation.ADDITION));e.setHealth(Math.min(e.getMaxHealth(),Math.max(0,ratio*e.getMaxHealth())));altered.put(e.getUuid(),e);}
 void unhealth(LivingEntity e){var a=e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);if(a!=null){a.removeModifier(HP_MOD);if(e.getHealth()>e.getMaxHealth())e.setHealth(e.getMaxHealth());}}
 void ice(LivingEntity e,BlockPos p,int ticks){var w=(ServerWorld)e.getWorld();p=p.toImmutable();if(w.isOutOfHeightLimit(p)||!w.getWorldBorder().contains(p)||leases.size()>2100)return;var l=leases.get(p);if(l!=null){leases.put(p,new Lease(w,p,l.ours,l.old,Math.max(l.until,now+ticks)));return;}BlockState old=w.getBlockState(p);if(!old.isAir())return;BlockState made=Blocks.PACKED_ICE.getDefaultState();if(w.setBlockState(p,made,2))leases.put(p,new Lease(w,p,made,old,now+ticks));}
 void restore(Lease l){if(l.w.getBlockState(l.pos).equals(l.ours))l.w.setBlockState(l.pos,l.old,2);}
 void schedule(LivingEntity e,int delay,int length,int interval,IntConsumer f){if(tasks.size()<2400)tasks.add(new Task(e,now+Math.max(1,delay),now+Math.max(1,delay)+Math.max(0,length),Math.max(1,interval),f));}
 void dot(LivingEntity a,LivingEntity b,int len,int rate,double raw,ParticleEffect fx){schedule(a,rate,len-rate,rate,i->{if(enemy(a,b)){damage(a,b,raw);puff(a,b.getPos().add(0,1,0),fx,3);}});}
 boolean damage(LivingEntity a,LivingEntity b,double dl){if(!enemy(a,b)||dl<=0)return false;if(fixtureDamage!=null)return fixtureDamage.damage(a,b,(float)(dl/40),DamageService.Kind.SPIRIT);return Services.find(DamageService.class).map(ds->ds.damage(a,b,(float)(dl/40),DamageService.Kind.SPIRIT)).orElse(false);}
 void buff(LivingEntity e,StatusEffect t,int duration,int strength){if(duration>0)e.addStatusEffect(new StatusEffectInstance(t,duration,Math.max(0,strength),false,true));}
 void slow(LivingEntity e,int dur){buff(e,StatusEffects.SLOWNESS,dur,1);}
 void stun(LivingEntity e,int dur){buff(e,StatusEffects.SLOWNESS,dur,12);buff(e,StatusEffects.WEAKNESS,dur,5);}
 void push(LivingEntity e,Vec3d v){e.setVelocity(v);e.velocityModified=true;}
 Vec3d flat(LivingEntity e){Vec3d v=e.getRotationVec(1);return new Vec3d(v.x,0,v.z).normalize();}
 void puff(LivingEntity a,Vec3d v,ParticleEffect fx,int count){((ServerWorld)a.getWorld()).spawnParticles(fx,v.x,v.y,v.z,count,.16,.18,.16,.015);}
 void line(LivingEntity a,Vec3d p,Vec3d q,ParticleEffect fx){Vec3d delta=q.subtract(p);int steps=Math.min(32,Math.max(1,(int)delta.length()));for(int i=1;i<=steps;i++){Vec3d v=p.add(delta.multiply((double)i/steps));((ServerWorld)a.getWorld()).spawnParticles(fx,v.x,v.y,v.z,1,0,0,0,0);}}
 List<LivingEntity> near(LivingEntity a,Vec3d at,double radius,boolean enemiesOnly){radius=Math.min(96,Math.max(0,radius));double r=radius;return a.getWorld().getEntitiesByClass(LivingEntity.class,Box.of(at,r*2,r*2,r*2),o->o.isAlive()&&game.team(o)>=0&&o.squaredDistanceTo(at)<=r*r&&(!enemiesOnly||enemy(a,o)));}
 Vec3d end(LivingEntity a,double dist){Vec3d from=a.getEyePos(),to=from.add(a.getRotationVec(1).multiply(dist));return a.getWorld().raycast(new RaycastContext(from,to,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,a)).getPos();}
 LivingEntity aim(LivingEntity a,double range,double width){Vec3d f=a.getEyePos(),end=end(a,range);var list=a.getWorld().getEntitiesByClass(LivingEntity.class,new Box(f,end).expand(width+1),t->enemy(a,t));LivingEntity target=null;double best=f.squaredDistanceTo(end)+.001;for(var t:list){var impact=t.getBoundingBox().expand(width).raycast(f,end);double d=t.getBoundingBox().expand(width).contains(f)?0:impact.map(f::squaredDistanceTo).orElse(Double.MAX_VALUE);if(d<best&&a.canSee(t)){target=t;best=d;}}return target;}
 boolean safeBlink(LivingEntity e,Vec3d to){if(!e.getWorld().getWorldBorder().contains(BlockPos.ofFloored(to))||!e.getWorld().isSpaceEmpty(e,e.getBoundingBox().offset(to.subtract(e.getPos()))))return false;e.requestTeleport(to.x,to.y,to.z);return true;}
}
