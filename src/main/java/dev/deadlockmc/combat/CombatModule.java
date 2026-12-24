package dev.deadlockmc.combat;

import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.*;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

import java.util.*;

/** Server-authoritative combat session. The client can express intent, never a hit or a victim. */
public final class CombatModule implements CombatService, DamageService {
    private static final RegistryKey<DamageType> HIT=RegistryKey.of(RegistryKeys.DAMAGE_TYPE,new Identifier("deadlockmc","combat_hit"));
    private final MatchAccess match;
    private final Map<UUID,Fighter> states=new HashMap<>();
    private final Map<String,Gun> externalProfiles=new HashMap<>();
    private boolean running;
    /** Time-of-flight entities are internal gameplay state, never saved as vanilla world entities. */
    private final List<Bolt> bolts=new ArrayList<>();
    private long activeRound=Long.MIN_VALUE;
    private long fxTick=-1;private int fxUsed;
    private static final class Bolt{
        final LivingEntity owner; final Gun gun; final int tier; Vec3d pos,vel; double remaining,traveled;int bounces,age;
        Bolt(LivingEntity s,Gun g,int tier,Vec3d pos,Vec3d dir,double range){
            owner=s;gun=g;this.tier=tier;this.pos=pos;vel=dir.multiply(Gun.safe(g.speed()/20,.3,48));remaining=range;
        }
    }
    // All callbacks below execute on the game thread. Keep one bridge per loaded mod, reset at session boundaries.
    private int hookDepth;
    CombatModule(MatchAccess match){this.match=match;}
    public static void initServer(MatchAccess match){
        CombatModule c=new CombatModule(match);Services.register(CombatService.class,c);Services.register(DamageService.class,c);
        ServerPlayNetworking.registerGlobalReceiver(CombatWire.INTENT,(server,player,handler,in,response)->{
            if(in.readableBytes()!=1)return;
            int action=in.readUnsignedByte(); if(action>CombatWire.CANCEL)return;
            server.execute(()->c.intent(player,action));
        });
        ServerTickEvents.END_SERVER_TICK.register(server->c.tick());
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{c.states.clear();c.bolts.clear();c.running=false;});
        ServerPlayConnectionEvents.DISCONNECT.register((h,s)->c.states.remove(h.player.getUuid()));
        AttackEntityCallback.EVENT.register((p,w,hand,t,hit)->!w.isClient&&c.actor(p)?ActionResult.FAIL:ActionResult.PASS);
        AttackBlockCallback.EVENT.register((p,w,hand,pos,side)->!w.isClient&&c.actor(p)?ActionResult.FAIL:ActionResult.PASS);
    }
    private static final class Fighter {
        LivingEntity entity; Gun primary; CombatClock clock;
        final DamageMath.Shield bulletShield=new DamageMath.Shield(), spiritShield=new DamageMath.Shield();
        long packetTick=Long.MIN_VALUE, sync=-100; int packetCount, fired, landed; String lastSnapshot="";
        boolean queueHeavy; long botReleaseTick;int sentReload;
        Fighter(LivingEntity e,Gun g,int cap){entity=e;primary=g;clock=new CombatClock(g,cap);}
    }
    private double stat(LivingEntity e,String k){return Gun.safe(StatsProvider.get(e,k),-10000,10000);}
    private static boolean tagged(LivingEntity e,String tag){return e.getCommandTags().contains(tag);}
    private boolean actor(LivingEntity e){return e!=null&&match.active()&&e.isAlive()&&!e.isRemoved()&&!e.isSpectator()&&
        e.getWorld()==match.world()&&(match.participant(e)||tagged(e,"deadlockmc_actor"));}
    private boolean canAttack(LivingEntity src,LivingEntity dst){
        if(!actor(src)||!actor(dst)||src==dst||src.getWorld()!=dst.getWorld()||tagged(dst,"deadlockmc_locked"))return false;
        int a=match.team(src),b=match.team(dst);
        return (a>=0&&b>=0&&a!=b)||(a>=0&&tagged(dst,"deadlockmc_neutral"))||(b>=0&&tagged(src,"deadlockmc_neutral"));
    }
    private void ensureRound(){if(match.roundId()!=activeRound){states.clear();bolts.clear();activeRound=match.roundId();}}
    private Fighter state(LivingEntity entity){
        ensureRound();
        String hero=match.hero(entity);
        Gun gun=WeaponCatalog.find(hero).orElseGet(()->externalProfiles.computeIfAbsent(Gun.key(hero),id->{
            var cat=Services.find(HeroCatalog.class).orElse(null);
            if(cat==null||!cat.exists(hero))return WeaponCatalog.primary("abrams");
            WeaponProfile w=cat.weapon(hero); if(w==null||w.damage()<=0||w.roundsPerSecond()<=0||w.magazine()<=0)return WeaponCatalog.primary("abrams");
            return new Gun(id,id,-1,w.name(),false,w.damage()*Gun.HP_SCALE,w.roundsPerSecond(),w.magazine(),w.reloadSeconds(),0,false,
                    w.falloffStart(),w.range(),w.minDamageFraction(),Math.max(1,w.pellets()),1,0,false,w.headshotMultiplier()>1,
                    1,w.projectileSpeed(),50,116,0,0,0,Set.of(),0,0,1,0,0,0);
        }));
        int capacity=gun.maxClip(stat(entity,"magazine_mult"),stat(entity,"magazine_flat"));
        Fighter s=states.computeIfAbsent(entity.getUuid(),id->new Fighter(entity,gun,capacity));
        if(s.entity!=entity){s=new Fighter(entity,gun,capacity);states.put(entity.getUuid(),s);}
        if(s.primary!=gun){s.primary=gun;s.clock.equip(gun,capacity);}else s.clock.capacity(capacity);
        return s;
    }
    private long time(){return match.tick();}
    @Override public boolean isStunned(LivingEntity e){if(!actor(e))return false;var slow=e.getStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS);
        var weak=e.getStatusEffect(net.minecraft.entity.effect.StatusEffects.WEAKNESS);
        Fighter f=states.get(e.getUuid());return (f!=null&&f.clock.stunned(time()))||stat(e,"stunned")>0
                ||(slow!=null&&weak!=null&&slow.getAmplifier()==12&&weak.getAmplifier()==5);}
    private void intent(ServerPlayerEntity p,int action){
        if(!actor(p)||!match.participant(p))return;
        if(action!=CombatWire.CANCEL&&action!=CombatWire.RELEASE&&(isStunned(p)||tagged(p,"deadlockmc_urn_carrier")))return;
        long t=time(); Fighter f=state(p);
        if(f.packetTick!=t){f.packetCount=0;f.packetTick=t;} if(++f.packetCount>12)return;
        switch(action){
            case CombatWire.RELEASE -> f.clock.release();
            case CombatWire.PRIMARY,CombatWire.ALT -> {f.clock.hold(t,action==CombatWire.ALT,11);pump(f);}
            case CombatWire.RELOAD -> reload(p);
            case CombatWire.PRESS_MELEE -> f.clock.beginCharge(t);
            case CombatWire.RELEASE_MELEE -> {int m=f.clock.releaseCharge(t);if(m!=0)strike(f,m==2);}
            case CombatWire.PARRY -> parry(p);
            case CombatWire.CANCEL -> f.clock.cancelInput();
            default -> {}
        }
    }
    void tick(){
        if(!match.active()){if(running){states.clear();bolts.clear();}running=false;return;} running=true;
        ensureRound();
        var world=match.world();if(world==null)return;
        for(var it=bolts.iterator();it.hasNext();)if(!advance(it.next()))it.remove();
        for(var p:world.getPlayers())if(actor(p)&&match.participant(p))state(p);
        for(Fighter f:new ArrayList<>(states.values())){
            if(!actor(f.entity)){states.remove(f.entity.getUuid(),f);continue;}
            long t=time();int m=f.clock.autoRelease(t);if(m!=0)strike(f,m==2);
            if(f.queueHeavy&&f.clock.charging()){ // Bots must also telegraph rather than instantly heavy.
                if(t>=f.botReleaseTick){int kind=f.clock.releaseCharge(t);if(kind!=0)strike(f,kind==2);f.queueHeavy=false;}
            } else f.queueHeavy=false;
            pump(f);
            int rem=f.clock.reloadRemaining(t);
            if(rem>0&&f.sentReload==0)pose(f.entity,1,rem);
            f.sentReload=rem;
            if(f.entity instanceof ServerPlayerEntity p)sync(p,f);
        }
    }
    private int pump(Fighter f){
        if(tagged(f.entity,"deadlockmc_urn_carrier")||stat(f.entity,"disarmed")>0||isStunned(f.entity)){f.clock.cancelInput();return 0;}
        long t=time();Gun alt=WeaponCatalog.find(f.primary.heroId()).isPresent()?WeaponCatalog.alt(f.primary.heroId()).orElse(null):null;
        return f.clock.pump(t,alt,stat(f.entity,"fire_rate_mult"),stat(f.entity,"reload_speed_mult"),Services.find(MovementService.class).map(s->s.isSliding(f.entity)).orElse(false),g->shoot(f,g));
    }
    @Override public boolean fire(LivingEntity shooter){return fire(shooter,false);}
    boolean fire(LivingEntity shooter,boolean alternate){
        if(!actor(shooter))return false;
        Fighter f=state(shooter);f.clock.hold(time(),alternate,0);return pump(f)>0;
    }
    @Override public void restoreMagazine(LivingEntity actor,double fraction){if(actor(actor))state(actor).clock.restore(fraction);}
    @Override public boolean reload(LivingEntity shooter){return actor(shooter)&&!isStunned(shooter)&&state(shooter).clock.reload(time(),stat(shooter,"reload_speed_mult"));}
    @Override public boolean melee(LivingEntity shooter,boolean heavy){
        if(!actor(shooter)||tagged(shooter,"deadlockmc_urn_carrier")||isStunned(shooter))return false;
        Fighter f=state(shooter);if(!f.clock.beginCharge(time()))return false;
        if(heavy){f.queueHeavy=true;f.botReleaseTick=time()+9;return true;}
        f.clock.releaseCharge(time());strike(f,false);return true;
    }
    @Override public boolean parry(LivingEntity e){
        if(!actor(e)||tagged(e,"deadlockmc_urn_carrier")||isStunned(e)||!state(e).clock.tryParry(time()))return false;
        pose(e,4,8);
        if(e.getWorld() instanceof ServerWorld w)w.spawnParticles(ParticleTypes.ENCHANTED_HIT,e.getX(),e.getBodyY(.58),e.getZ(),9,.35,.4,.35,.02);
        return true;
    }
    private record Trace(LivingEntity target,Vec3d point,Direction wall){}
    private Trace trace(LivingEntity shooter,Vec3d start,Vec3d end,double pad){
        ServerWorld world=(ServerWorld)shooter.getWorld();
        BlockHitResult block=world.raycast(new RaycastContext(start,end,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,shooter));
        Vec3d limit=block.getType()==HitResult.Type.MISS?end:block.getPos();
        double nearest=start.squaredDistanceTo(limit);LivingEntity target=null;Vec3d point=limit;
        Box area=new Box(start,limit).expand(Math.max(.15,pad));
        for(LivingEntity e:world.getEntitiesByClass(LivingEntity.class,area,e->canAttack(shooter,e))){
            Box box=e.getBoundingBox().expand(pad);
            Optional<Vec3d> contact=box.contains(start)?Optional.of(start):box.raycast(start,limit);
            if(contact.isEmpty())continue;
            double ds=start.squaredDistanceTo(contact.get());if(ds<nearest){nearest=ds;point=contact.get();target=e;}
        }
        return new Trace(target,point,target==null&&block.getType()!=HitResult.Type.MISS?block.getSide():null);
    }
    private static Vec3d spread(Vec3d forward,double degrees,int pellet,int n,double phase){
        if(n==1||pellet==0)return forward;
        Vec3d right=forward.crossProduct(Math.abs(forward.y)>.98?new Vec3d(1,0,0):new Vec3d(0,1,0)).normalize();
        Vec3d up=right.crossProduct(forward).normalize();
        double radius=Math.tan(Math.toRadians(degrees))*Math.sqrt((double)pellet/(n-1));
        double theta=phase+pellet*2.3999632297;
        return forward.add(right.multiply(radius*Math.cos(theta))).add(up.multiply(radius*Math.sin(theta))).normalize();
    }
    private void shoot(Fighter f,Gun g){
        LivingEntity shooter=f.entity;ServerWorld world=(ServerWorld)shooter.getWorld();
        Vec3d eye=shooter.getEyePos(), forward=shooter.getRotationVec(1).normalize();
        if(forward.lengthSquared()<.99)return;
        f.fired++;impact(shooter,5);double phase=(f.fired*2.3999632297)%(Math.PI*2);
        // Factual falloff thresholds, authored max trace distance; no client-supplied target or direction.
        double range=Math.min(128,Math.max(32,g.falloffEnd()+18));
        if(g.travelling()){
            Bolt bolt=new Bolt(shooter,g,Math.max(0,match.level(shooter)-1),eye,forward,range);
            // Bound server work. Live bolts are advanced once per subsequent tick; slow casts are dodgeable.
            if(bolts.size()<192&&advance(bolt))bolts.add(bolt);
            return;
        }
        record Hits(double damage,boolean head){}
        Map<LivingEntity,Hits> hits=new LinkedHashMap<>();
        Vec3d first=eye;
        for(int i=0;i<Math.min(16,g.pellets());i++){
            Vec3d dir=spread(forward,g.spread(),i,g.pellets(),phase);
            Trace tr=trace(shooter,eye,eye.add(dir.multiply(range)),0);if(i==0)first=tr.point;
            LivingEntity target=tr.target;if(target==null)continue;
            boolean head=g.canCrit()&&!tagged(target,"deadlockmc_structure")&&!tagged(target,"deadlockmc_orb")&&
                DamageMath.head(tr.point.y,target.getBoundingBox().minY,target.getHeight());
            double amount=(g.damage()+Math.max(0,match.level(shooter)-1)*g.damageGrowth())/Gun.HP_SCALE
                    *g.falloff(eye.distanceTo(tr.point))*(head?g.headMultiplier():1);
            Hits old=hits.get(target);
            if(old==null)hits.put(target,new Hits(amount,head));
            else hits.put(target,new Hits(g.oncePerTarget()?Math.max(old.damage,amount):old.damage+amount,old.head||head));
        }
        for(var e:hits.entrySet())if(apply(shooter,e.getKey(),(float)e.getValue().damage,Kind.BULLET,e.getValue().head)){
            f.landed++;impact(shooter,e.getValue().head?2:1);
        }
        trail(shooter,g,eye,first,true);
        if(g.alt()&&g.heroId().equals("shiv")){shooter.addVelocity(-forward.x*.30,.055,-forward.z*.30);shooter.velocityModified=true;}
    }
    private static boolean headHit(Gun g,LivingEntity t,Vec3d p){
        return g.canCrit()&&!tagged(t,"deadlockmc_structure")&&!tagged(t,"deadlockmc_orb")&&DamageMath.head(p.y,t.getBoundingBox().minY,t.getHeight());
    }
    private void trail(LivingEntity src,Gun gun,Vec3d start,Vec3d end,boolean newShot){
        if(fxTick!=time()){fxTick=time();fxUsed=0;}
        if(fxUsed>=96)return;fxUsed++;
        ServerWorld world=(ServerWorld)src.getWorld();
        int style=gun.styles().contains("BeamWeapon")?1:gun.splash()>0?2:gun.travelling()?3:0;
        // One compact S2C per visible shot segment, not a separate broadcast per particle.
        for(ServerPlayerEntity p:world.getPlayers()){
            if(p.squaredDistanceTo(src)>128*128||!ServerPlayNetworking.canSend(p,CombatWire.TRAIL))continue;
            PacketByteBuf out=PacketByteBufs.create();out.writeDouble(start.x);out.writeDouble(start.y);out.writeDouble(start.z);
            out.writeFloat((float)(end.x-start.x));out.writeFloat((float)(end.y-start.y));out.writeFloat((float)(end.z-start.z));out.writeByte(style);out.writeVarInt(src.getId());out.writeBoolean(newShot);
            ServerPlayNetworking.send(p,CombatWire.TRAIL,out);
        }
    }
    private boolean advance(Bolt b){
        if(!actor(b.owner)||++b.age>100||b.remaining<=.02)return false;
        Vec3d dir=b.vel.normalize(); double step=Math.min(b.remaining,b.vel.length());
        Vec3d end=b.pos.add(dir.multiply(step));
        Trace tr=trace(b.owner,b.pos,end,0);
        b.traveled+=b.pos.distanceTo(tr.point);b.remaining-=b.pos.distanceTo(tr.point);
        trail(b.owner,b.gun,b.pos,tr.point,b.age==1);
        if(tr.target!=null){
            boolean head=headHit(b.gun,tr.target,tr.point);
            float hp=(float)((b.gun.damage()+b.tier*b.gun.damageGrowth())/Gun.HP_SCALE*b.gun.falloff(b.traveled)*(head?b.gun.headMultiplier():1));
            if(apply(b.owner,tr.target,hp,Kind.BULLET,head))impact(b.owner,head?2:1);
            splash(b,tr.point.subtract(dir.multiply(.03)),tr.target);return false;
        }
        if(tr.wall!=null){
            Vec3d n=Vec3d.of(tr.wall.getVector());Vec3d surface=tr.point.add(n.multiply(.025));
            if(b.gun.styles().contains("Bouncy")&&b.bounces++<2){
                b.pos=surface;b.vel=b.vel.subtract(n.multiply(2*b.vel.dotProduct(n))).multiply(.78);return true;
            }
            splash(b,surface,null);return false;
        }
        b.pos=end;b.vel=b.vel.add(0,-Gun.safe(b.gun.gravity(),0,2)*.025,0);
        return b.remaining>.02;
    }
    private void splash(Bolt b,Vec3d center,LivingEntity direct){
        double r=Gun.safe(b.gun.splash(),0,7);if(r<=0)return;
        ServerWorld w=(ServerWorld)b.owner.getWorld();
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK,center.x,center.y,center.z,10,r*.22,r*.22,r*.22,.025);
        for(LivingEntity t:w.getEntitiesByClass(LivingEntity.class,new Box(center,center).expand(r),e->e!=direct&&canAttack(b.owner,e))){
            Vec3d near=new Vec3d(t.getX(),t.getBodyY(.5),t.getZ());double dist=center.distanceTo(near);if(dist>r)continue;
            if(w.raycast(new RaycastContext(center,near,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,b.owner)).getType()!=HitResult.Type.MISS)continue;
            double scale=1-(1-Gun.safe(b.gun.splashEdge(),0,1))*dist/r;
            apply(b.owner,t,(float)((b.gun.damage()+b.tier*b.gun.damageGrowth())/Gun.HP_SCALE*b.gun.falloff(b.traveled)*scale),Kind.BULLET,false);
        }
    }
    private void strike(Fighter f,boolean heavy){
        LivingEntity source=f.entity;if(!actor(source)||tagged(source,"deadlockmc_urn_carrier")||isStunned(source))return;
        Vec3d look=source.getRotationVec(1).normalize(),eye=source.getEyePos();
        double range=heavy?4.6:2.9;
        // Padded hurtboxes for the contact cone, but validate a second unpadded wall-to-target ray.
        Trace tr=trace(source,eye,eye.add(look.multiply(range)),heavy?.39:.20);
        LivingEntity target=tr.target;
        if(target!=null){
            Vec3d p=new Vec3d(MathHelper.clamp(tr.point.x,target.getBoundingBox().minX,target.getBoundingBox().maxX),
                    MathHelper.clamp(tr.point.y,target.getBoundingBox().minY,target.getBoundingBox().maxY),
                    MathHelper.clamp(tr.point.z,target.getBoundingBox().minZ,target.getBoundingBox().maxZ));
            if(source.getWorld().raycast(new RaycastContext(eye,p,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,source)).getType()!=HitResult.Type.MISS)target=null;
        }
        f.clock.meleeRecovery(time(),heavy,target!=null);pose(source,heavy?3:2,heavy?12:6);
        if(heavy){source.addVelocity(look.x*.24,0,look.z*.24);source.velocityModified=true;}
        if(target==null){impact(source,0);return;}
        Fighter victim=state(target);
        if(victim.clock.parrying(time())){
            f.clock.stun(time(),30);pose(source,5,30);source.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS,30,6,false,false,false));victim.clock.successfulParry(time());impact(source,3);impact(target,4);return;
        }
        Gun g=f.primary;
        double amount=((heavy?g.heavy():g.light())+Math.max(0,match.level(source)-1)*(heavy?g.heavyGrowth():g.lightGrowth()))/Gun.HP_SCALE;
        if(apply(source,target,(float)amount,Kind.MELEE,false,heavy)){
            impact(source,1);if(heavy)target.takeKnockback(.48,-look.x,-look.z);
        }
    }
    @Override public boolean damage(LivingEntity source,LivingEntity target,float raw,Kind kind){
        return apply(source,target,raw,kind,false);
    }
    private boolean apply(LivingEntity src,LivingEntity dst,float raw,Kind kind,boolean head){
        return apply(src,dst,raw,kind,head,false);
    }
    private boolean apply(LivingEntity src,LivingEntity dst,float raw,Kind kind,boolean head,boolean actualHeavyStrike){
        if(src==null||dst==null||!canAttack(src,dst)||!(raw>0)||!Float.isFinite(raw)||kind==null)return false;
        boolean crystal=tagged(dst,"deadlockmc_rejuv_crystal");
        if(crystal&&(!actualHeavyStrike||kind!=Kind.MELEE))return false;
        if(stat(dst,"invulnerable")>0||(kind==Kind.BULLET&&stat(dst,"bullet_immune")>0))return false;
        Fighter victim=state(dst); DamageHooks hero=Services.find(DamageHooks.class).orElse(null);
        ItemHitHooks items=Services.find(ItemHitHooks.class).orElse(null);
        boolean hooks=hookDepth==0;
        if(hooks){hookDepth++;try{if(hero!=null)raw=hero.before(src,dst,raw,kind);if(items!=null)raw=items.beforeDamage(src,dst,kind,raw,head);}finally{hookDepth--;}}
        if(!(raw>0)||!Float.isFinite(raw))return false;
        String bonus=switch(kind){case BULLET->"weapon_damage_mult";case MELEE->"melee_damage_mult";case SPIRIT->"spirit_damage_mult";default->"";};
        String resist=switch(kind){case BULLET->"bullet_resist";case MELEE->"melee_resist";case SPIRIT->"spirit_resist";default->"";};
        float hp=DamageMath.scaled(raw,bonus.isEmpty()?0:stat(src,bonus),resist.isEmpty()?0:stat(dst,resist));
        if(victim.clock.stunned(time()))hp*=1.3f;
        boolean shieldable=kind==Kind.BULLET||kind==Kind.SPIRIT;
        if(shieldable){
            DamageMath.Shield shield=kind==Kind.BULLET?victim.bulletShield:victim.spiritShield;
            hp=shield.soak(hp,(float)stat(dst,kind==Kind.BULLET?"bullet_shield":"spirit_shield"),time());
        }
        if(crystal||(tagged(dst,"deadlockmc_orb")&&kind==Kind.BULLET))hp=Math.max(hp,2);
        if(hp<=0)return true; // Valid shield-only hit, not lifesteal nor a proc on HP.
        float before=dst.getHealth()+dst.getAbsorptionAmount();
        var type=dst.getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(HIT);
        boolean hit=dst.damage(new DamageSource(type,src),hp);
        if(!hit)return false;
        float actual=Math.max(0,before-dst.getHealth()-dst.getAbsorptionAmount());
        if(actual>0){
            String key=kind==Kind.SPIRIT?"spirit_lifesteal":kind==Kind.BULLET?"bullet_lifesteal":"";
            double steal=Gun.safe(stat(src,"lifesteal")+(key.isEmpty()?0:stat(src,key)),0,1);
            if(steal>0 && src.isAlive())src.heal((float)(actual*steal));
            if(hooks){hookDepth++;try{if(hero!=null)hero.after(src,dst,actual,kind);if(items!=null)items.afterDamage(src,dst,kind,actual,head);}finally{hookDepth--;}}
        } return true;
    }
    private void pose(LivingEntity e,int type,int duration){
        if(!(e.getWorld() instanceof ServerWorld w))return;
        for(var p:w.getPlayers()){
            if(p.squaredDistanceTo(e)>96*96||!ServerPlayNetworking.canSend(p,CombatWire.POSE))continue;
            var b=PacketByteBufs.create();b.writeVarInt(e.getId());b.writeByte(type);b.writeVarInt(duration);ServerPlayNetworking.send(p,CombatWire.POSE,b);
        }
    }
    private void impact(LivingEntity e,int result){
        if(e instanceof ServerPlayerEntity p&&ServerPlayNetworking.canSend(p,CombatWire.IMPACT)){
            var b=PacketByteBufs.create();b.writeByte(result);ServerPlayNetworking.send(p,CombatWire.IMPACT,b);
        }
    }
    private void sync(ServerPlayerEntity p,Fighter f){
        long t=time();if(t-f.sync<3)return;
        int reload=f.clock.reloadRemaining(t),parry=f.clock.parryRemaining(t);
        String snapshot=f.primary.heroId()+":"+f.clock.ammo()+":"+f.clock.capacity()+":"+reload+":"+parry+":"+f.clock.charging()+":"+f.clock.stunned(t);
        if(snapshot.equals(f.lastSnapshot)&&t-f.sync<40)return;
        f.sync=t;f.lastSnapshot=snapshot;if(!ServerPlayNetworking.canSend(p,CombatWire.STATE))return;
        PacketByteBuf b=PacketByteBufs.create();b.writeString(f.primary.name(),64);b.writeVarInt(f.clock.ammo());b.writeVarInt(f.clock.capacity());
        b.writeVarInt(reload);b.writeVarInt(parry);b.writeBoolean(f.clock.charging());b.writeBoolean(f.clock.stunned(t));
        ServerPlayNetworking.send(p,CombatWire.STATE,b);
    }
}
