package dev.deadlockmc.movement;

import dev.deadlockmc.api.MatchAccess;
import dev.deadlockmc.api.MovementService;
import dev.deadlockmc.api.HeroCatalog;
import dev.deadlockmc.api.CombatService;
import dev.deadlockmc.api.RailService;
import dev.deadlockmc.api.Services;
import dev.deadlockmc.api.StatsProvider;
import dev.deadlockmc.movement.physics.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.*;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;


/** Common/server only. Every state change happens on the logical server thread. */
public final class MovementModule {
    private MovementModule(){}
    private static MatchAccess match;
    private static final UUID SPEED_ID=UUID.fromString("96ad45b3-5950-42e5-90b3-d14657967b38");
    private static final Map<ServerWorld,Map<String,ZipRail>> railWorlds=new IdentityHashMap<>();
    private static final Map<UUID,Session> sessions=new HashMap<>();
    private static final Map<LivingEntity,BotMeter> botMeters=new WeakHashMap<>();
    private record BotMeter(double charge,long tick,int capacity) {}
    // Existing connections have one overwrite-only mailbox. Receiving more input cannot enqueue more server tasks.
    private static final Map<UUID,IntentMailbox> mail=new ConcurrentHashMap<>();
    private static final class Session {
        final MovementState state; final TerrainTraversal terrain=new TerrainTraversal(); final ServerPlayerEntity player; final ServerWorld world; final long round; String hero;
        MoveInput input=MoveInput.NONE; boolean requestedDash,assistedJump; TraversalPose sentPose=TraversalPose.STAND; int pressedOnce, lastRailCorrection=-100, lastInput,damageTick=-10000,attackTick=-10000; V3 priorPosition;
        MovementState.Mode traceMode=MovementState.Mode.NORMAL;V3 traceStart=V3.ZERO;int traceTick;
        MovementState.Display lastSent; double lastSpeed=Double.NaN; float lastHealth;
        Session(ServerPlayerEntity p,MovementState.Tuning tuning,String hero) {
            player=p;world=p.getServerWorld();state=new MovementState(tuning);this.hero=hero;round=match.roundId();
            priorPosition=vec(p.getPos());lastHealth=p.getHealth();
        }
    }
    public static void initServer(MatchAccess access) {
        if(match!=null)throw new IllegalStateException("movement already initialized");match=Objects.requireNonNull(access);
        Services.register(MovementService.class,new MovementService(){
            @Override public boolean isSliding(LivingEntity e){return MovementModule.isSliding(e);}
            @Override public boolean dash(LivingEntity e){return MovementModule.requestDash(e);}
        });
        Services.register(RailService.class,new RailService(){
            @Override public void registerRail(ServerWorld world,String id,int team,double[][] points){MovementModule.registerRail(world,id,team,points);}
            @Override public void clearRails(ServerWorld world){MovementModule.clearRails(world);}
        });
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->mail.put(handler.player.getUuid(),new IntentMailbox()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{UUID id=handler.player.getUuid();mail.remove(id);remove(id);});
        ServerPlayNetworking.registerGlobalReceiver(MovementIds.INPUT,(server,p,handler,buf,reply)->{
            if(buf.readableBytes()!=3)return;
            int bits=buf.readUnsignedByte(),f=buf.readByte(),s=buf.readByte();
            if(bits>MoveInput.ALL||f < -1||f>1||s < -1||s>1)return;
            var box=mail.get(p.getUuid());if(box!=null)box.offer(new MoveInput(bits,f,s));
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target,source,amount)->{
            // Observe an attempted hit without altering vanilla or another mod's decision.
            if(source.getAttacker() instanceof ServerPlayerEntity actor&&amount>0){
                var data=sessions.get(actor.getUuid());if(data!=null&&match.participant(actor))data.attackTick=actor.age;
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(MovementModule::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{for(UUID id:List.copyOf(sessions.keySet()))remove(id);railWorlds.clear();mail.clear();botMeters.clear();});
    }
    public static boolean isSliding(LivingEntity e){var s=sessions.get(e.getUuid());return s!=null&&s.state.sliding();}
    private static boolean requestDash(LivingEntity e){
        if(!match.active()||!match.participant(e)||!e.isAlive()||e.getWorld()!=match.world())return false;
        if(StatsProvider.get(e,"dash_locked")>0||stunned(e))return false;
        if(e instanceof ServerPlayerEntity){
            Session s=sessions.get(e.getUuid());if(s==null||s.requestedDash||!s.state.canDash(e.isOnGround()))return false;
            s.requestedDash=true;return true;
        }
        // NPCs have no keyboard or C2S channel. Use the same meter/cost/cooldown and a vanilla collision-aware impulse.
        var t=tuning(e,match.hero(e));long now=e.getWorld().getTime();
        BotMeter prev=botMeters.get(e);double charge=t.capacity();
        if(prev!=null){
            if(now-prev.tick()<9)return false;
            charge=Math.min(t.capacity(),prev.charge()+Math.max(0,now-prev.tick()-9)/(double)t.regenTicks());
        }
        if(charge<1)return false;
        botMeters.put(e,new BotMeter(charge-1,now,t.capacity()));
        V3 v=V3.wish(e.getYaw(),1,0).mul(.85*t.dashScale()).withY(e.getVelocity().y);
        e.setVelocity(mc(v));e.velocityModified=true;return true;
    }
    private static boolean stunned(LivingEntity e){return StatsProvider.get(e,"stunned")>0||Services.find(CombatService.class).map(c->c.isStunned(e)).orElse(false);}
    public static void registerRail(ServerWorld w,String id,int team,double[][] positions){
        Objects.requireNonNull(w);Objects.requireNonNull(positions);
        if(positions.length>512)throw new IllegalArgumentException("rail too large");
        List<V3> p=new ArrayList<>(positions.length);
        for(double[] a:positions){if(a==null||a.length!=3)throw new IllegalArgumentException("expected xyz");p.add(new V3(a[0],a[1],a[2]));}
        var m=railWorlds.computeIfAbsent(w,key->new LinkedHashMap<>());
        if(!m.containsKey(id)&&m.size()>=256)throw new IllegalArgumentException("too many rails");
        m.put(id,new ZipRail(id,team,p));
    }
    public static void clearRails(ServerWorld w){railWorlds.remove(w);botMeters.clear();}
    private static V3 vec(Vec3d v){return new V3(v.x,v.y,v.z);}
    private static Vec3d mc(V3 v){return new Vec3d(v.x(),v.y(),v.z());}
    private static void remove(UUID id){
        Session s=sessions.remove(id);if(s==null)return;
        var a=s.player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);if(a!=null)a.removeModifier(SPEED_ID);
        var b=mail.get(id);if(b!=null)b.clear();
    }
    private static double bound(double x,double lo,double hi){return Double.isFinite(x)?Math.max(lo,Math.min(hi,x)):lo;}
    private static int baseStamina(String id){return (int)Math.round(Services.find(HeroCatalog.class).map(c->c.stamina(id)).orElse((double)HeroMotion.of(id).stamina()));}
    private static MovementState.Tuning tuning(LivingEntity p,String hero){
        HeroMotion profile=HeroMotion.of(hero);
        return new MovementState.Tuning(baseStamina(hero)+(int)Math.round(StatsProvider.get(p,"stamina")),
            (int)Math.round(profile.regenTicks()/bound(1+StatsProvider.get(p,"stamina_regen_mult"),.25,4)),
            1+StatsProvider.get(p,"dash_distance_mult"),1+StatsProvider.get(p,"move_speed_mult"),1+StatsProvider.get(p,"slide_mult"),profile);
    }
    private static void tick(MinecraftServer server){
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList()){
            UUID id=p.getUuid();
            // Always consume the newest sample, including when outside a match; stale actions never replay later.
            var slot=mail.get(id);IntentMailbox.Batch newest=slot==null?null:slot.drain();
            if(!match.active()||!match.participant(p)||match.world()!=p.getServerWorld()||!p.isAlive()||p.isSpectator()){
                remove(id);continue;
            }
            String hero=match.hero(p);MovementState.Tuning t=tuning(p,hero);Session s=sessions.get(id);
            if(s==null||s.player!=p||s.world!=p.getServerWorld()||s.round!=match.roundId()){
                remove(id);s=new Session(p,t,hero);sessions.put(id,s);
            }
            if(!Objects.equals(hero,s.hero)){s.hero=hero;s.state.interrupt(true);s.terrain.reset();}
            s.pressedOnce=0;
            if(newest!=null){s.input=newest.held();s.pressedOnce=newest.pressed();s.lastInput=p.age;}else if(p.age-s.lastInput>8)s.input=MoveInput.NONE;
            if(p.hasVehicle()||p.isFallFlying()||p.isTouchingWater()||p.isInLava()||p.isSleeping()){
                // Suppress traversal without granting a fresh meter when someone steps in/out of water.
                s.terrain.reset();s.state.interrupt(true);s.input=MoveInput.NONE;
                s.state.step(MoveInput.NONE,new MovementState.Surface(vec(p.getPos()),V3.ZERO,p.getYaw(),false,V3.ZERO,0,false,false,0,match.team(p)),t,List.of());
                s.priorPosition=vec(p.getPos());s.lastSpeed=Double.NaN;
                var attr=p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);if(attr!=null)attr.removeModifier(SPEED_ID);
                sendState(p,s,MovementState.Action.NONE);continue;
            }
            tickOne(p,s,t);
        }
    }
    private static void tickOne(ServerPlayerEntity p,Session s,MovementState.Tuning t) {
        ServerWorld world=p.getServerWorld();
        V3 pos=vec(p.getPos()),vel=vec(p.getVelocity()),moved=pos.sub(s.priorPosition);s.priorPosition=pos;
        if(moved.lengthSq()>100){s.state.abortRail();s.input=MoveInput.NONE;} // teleports are not slide momentum
        double measured=moved.lengthSq()>9?0:moved.horizontal();
        V3 wish=V3.wish(p.getYaw(),s.input.forward(),s.input.strafe());
        V3 heading=measured>.03?moved.flat().unit():(wish.lengthSq()>.1?wish:V3.wish(p.getYaw(),1,0));
        V3 wall=wallNormal(world,p,wish);boolean hit=p.getHealth()<s.lastHealth-.001||p.hurtTime==10;s.lastHealth=p.getHealth();
        if(hit)s.damageTick=p.age;
        // Modifier is temporary, unique to this module and removed on exit, respawn, dimension switch, or shutdown.
        // On taking damage only the movement bonus is slowed, never the player's unmodified base speed.
        boolean cc=stunned(p);boolean noDash=cc||StatsProvider.get(p,"dash_locked")>0;
        double speed=cc?-.97:t.profile().walkMultiplier(p.isSprinting(),p.age-Math.max(s.damageTick,s.attackTick)>=80,
            StatsProvider.get(p,"move_speed_mult"),StatsProvider.get(p,"sprint_speed_mult"),p.age-s.damageTick<25)-1;
        speed=bound(speed,-.97,2.2);
        if(Double.compare(speed,s.lastSpeed)!=0){
            var attr=p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            if(attr!=null){attr.removeModifier(SPEED_ID);attr.addTemporaryModifier(new EntityAttributeModifier(SPEED_ID,"Deadlock traversal",speed,EntityAttributeModifier.Operation.MULTIPLY_BASE));}
            s.lastSpeed=speed;
        }
        // Client's onGround bit alone is not enough: test a support slice under the server-side feet.
        boolean support=p.isOnGround()&&!world.isSpaceEmpty(p,p.getBoundingBox().offset(0,-.07,0));
        boolean block=!world.isSpaceEmpty(p,p.getBoundingBox().contract(.06,.08,.06).offset(heading.x()*.16,.10,heading.z()*.16));
        double slope=0;
        if(support&&s.input.held(MoveInput.CROUCH)){
            Vec3d sample=p.getPos().add(heading.x()*.76,.55,heading.z()*.76);
            var floor=world.raycast(new RaycastContext(sample,sample.add(0,-1.7,0),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p));
            if(floor.getType()==HitResult.Type.BLOCK)slope=bound(p.getY()-floor.getPos().y,-.65,.65);
        }
        MoveInput in=new MoveInput(s.input.keys()|s.pressedOnce|(s.requestedDash?MoveInput.DASH:0),s.input.forward(),s.input.strafe());s.requestedDash=false;
        if(cc){s.state.interrupt(true);in=MoveInput.NONE;}else if(noDash){s.state.interrupt(false);in=new MoveInput(in.keys()&~MoveInput.DASH,in.forward(),in.strafe());}
        TerrainTraversal.Assist assist=s.terrain.visit(p,in,cc||hit||s.state.mode()!=MovementState.Mode.NORMAL);
        if(!in.held(MoveInput.JUMP))s.assistedJump=false;
        if(assist!=null)s.assistedJump=true;
        if(s.assistedJump)in=new MoveInput(in.keys()&~MoveInput.JUMP,in.forward(),in.strafe());
        var result=s.state.step(in,new MovementState.Surface(pos,vel,p.getYaw(),support,wall,slope,
            s.state.mode()!=MovementState.Mode.RAIL&&block,hit,measured,match.team(p)),t,railWorlds.getOrDefault(world,Collections.emptyMap()).values());
        if(assist!=null&&result.railFeet()==null&&result.impulse()==null){
            result=new MovementState.Result(assist.impulse(),null,assist.action());p.fallDistance=0;
            if(assist.action()==MovementState.Action.MANTLE)s.state.onLedgeOrRail();
        }
        if(result.railFeet()!=null){
            s.terrain.reset();
            V3 delta=result.railFeet().sub(pos);
            if(delta.lengthSq()>12||!clearSweep(world,p,delta)){
                s.state.abortRail();sendVelocity(p,new V3(0,-.08,0));sendState(p,s,MovementState.Action.INTERRUPTED);return;
            }
            boolean correction=result.action()==MovementState.Action.ATTACH||result.action()==MovementState.Action.END_RAIL
                    ||(delta.length()>2.15&&p.age-s.lastRailCorrection>=12);
            if(correction){
                Vec3d next=mc(result.railFeet());
                p.networkHandler.requestTeleport(next.x,next.y,next.z,p.getYaw(),p.getPitch());
                s.lastRailCorrection=p.age;
                if(result.impulse()!=null)sendVelocity(p,result.impulse());
            }else{
                // Smooth normal cable travel. Teleporting every tick would starve confirmation on real network latency.
                sendVelocity(p,delta.length()>1.95?delta.unit().mul(1.95):delta);
            }
            p.fallDistance=0;
        }else if(result.impulse()!=null)sendVelocity(p,result.impulse());
        if(Boolean.getBoolean("deadlockmc.qaMovement")){
            var log=org.slf4j.LoggerFactory.getLogger("DeadlockMovementQA");
            if(result.action()!=MovementState.Action.NONE)
                log.info("action={} t={} x={} y={} z={} stamina={} mode={}",result.action(),p.age,p.getX(),p.getY(),p.getZ(),s.state.display(result.action()).charge100(),s.state.mode());
            var current=s.state.mode();
            if(s.traceMode!=current){
                if(s.traceMode!=MovementState.Mode.NORMAL){V3 delta=pos.sub(s.traceStart);
                    log.info("end={} ticks={} measuredXZ={} dy={} next={} action={}",s.traceMode,p.age-s.traceTick,delta.horizontal(),delta.y(),current,result.action());}
                s.traceStart=pos;s.traceTick=p.age;s.traceMode=current;
            }
        }
        if(result.action()==MovementState.Action.WALL_JUMP||result.action()==MovementState.Action.AIR_JUMP||result.action()==MovementState.Action.DASH_JUMP)
            p.fallDistance=0;
        sendState(p,s,result.action());
        TraversalPose pose=switch(s.state.mode()){
            case DASH->TraversalPose.DASH;case SLIDE->TraversalPose.SLIDE;case RAIL->TraversalPose.ZIP;
            default->s.terrain.climbing()?TraversalPose.CLIMB:s.terrain.mantling()?TraversalPose.MANTLE:TraversalPose.STAND;
        };
        if(pose!=s.sentPose||(pose!=TraversalPose.STAND&&p.age%15==0)){
            s.sentPose=pose;
            sendPose(p,p,pose);
            for(ServerPlayerEntity watcher:PlayerLookup.tracking(p))if(watcher!=p)sendPose(watcher,p,pose);
        }
    }
    private static void sendPose(ServerPlayerEntity recipient,ServerPlayerEntity subject,TraversalPose pose){
        if(!ServerPlayNetworking.canSend(recipient,MovementIds.POSE))return;
        var b=PacketByteBufs.create();b.writeVarInt(subject.getId());b.writeByte(pose.ordinal());ServerPlayNetworking.send(recipient,MovementIds.POSE,b);
    }
    static boolean clearSweep(ServerWorld world,ServerPlayerEntity p,V3 delta){
        int n=Math.max(1,(int)Math.ceil(delta.length()/.24));if(n>18)return false;
        for(int i=1;i<=n;i++){V3 d=delta.mul(i/(double)n);Box box=p.getBoundingBox().offset(d.x(),d.y(),d.z()).contract(.018,.012,.018);
            if(!world.getWorldBorder().contains(box)||box.minY<world.getBottomY()||box.maxY>=world.getTopY()||!world.isSpaceEmpty(p,box))return false;
        }return true;
    }
    private static V3 wallNormal(ServerWorld world,ServerPlayerEntity p,V3 wish){
        if(p.isOnGround())return V3.ZERO;
        Box b=p.getBoundingBox().contract(.025,.15,.025);V3 best=V3.ZERO;double score=-2;
        for(V3 n:List.of(new V3(1,0,0),new V3(-1,0,0),new V3(0,0,1),new V3(0,0,-1))){
            if(!world.isSpaceEmpty(p,b.offset(-n.x()*.18,0,-n.z()*.18))&&wish.dot(n)>score){score=wish.dot(n);best=n;}
        }return best;
    }
    private static void sendVelocity(ServerPlayerEntity p,V3 v){
        p.setVelocity(mc(v));p.velocityModified=true;p.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(p));
    }
    private static void sendState(ServerPlayerEntity p,Session s,MovementState.Action action){
        var d=s.state.display(action);if(action==MovementState.Action.NONE&&p.age%4!=0&&s.lastSent!=null&&d.mode()==s.lastSent.mode()&&d.jumpWindow()==s.lastSent.jumpWindow())return;
        if(d.equals(s.lastSent)&&p.age%40!=0)return;
        s.lastSent=d;
        if(!ServerPlayNetworking.canSend(p,MovementIds.STATE))return;
        var b=PacketByteBufs.create();b.writeByte(d.mode().ordinal());b.writeShort(d.charge100());b.writeByte(d.capacity());
        b.writeVarInt(d.boostCooldown());b.writeByte(d.action().ordinal());b.writeBoolean(d.jumpWindow());ServerPlayNetworking.send(p,MovementIds.STATE,b);
    }
}
