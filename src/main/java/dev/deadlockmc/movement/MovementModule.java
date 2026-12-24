package dev.deadlockmc.movement;

import dev.deadlockmc.api.MatchAccess;
import dev.deadlockmc.api.MovementService;
import dev.deadlockmc.api.HeroCatalog;
import dev.deadlockmc.api.RailService;
import dev.deadlockmc.api.Services;
import dev.deadlockmc.api.StatsProvider;
import dev.deadlockmc.movement.physics.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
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
import java.util.concurrent.atomic.AtomicReference;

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
    private static final Map<UUID,AtomicReference<MoveInput>> mail=new ConcurrentHashMap<>();
    private static final class Session {
        final MovementState state; final ServerPlayerEntity player; final ServerWorld world; final String hero;
        MoveInput input=MoveInput.NONE; boolean requestedDash; int lastInput,damageTick=-10000; V3 priorPosition;
        MovementState.Display lastSent; double lastSpeed=Double.NaN; float lastHealth;
        Session(ServerPlayerEntity p,MovementState.Tuning tuning,String hero) {
            player=p;world=p.getServerWorld();state=new MovementState(tuning);this.hero=hero;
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
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->mail.put(handler.player.getUuid(),new AtomicReference<>()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{UUID id=handler.player.getUuid();mail.remove(id);remove(id);});
        ServerPlayNetworking.registerGlobalReceiver(MovementIds.INPUT,(server,p,handler,buf,reply)->{
            if(buf.readableBytes()!=3)return;
            int bits=buf.readUnsignedByte(),f=buf.readByte(),s=buf.readByte();
            if(bits>MoveInput.ALL||f < -1||f>1||s < -1||s>1)return;
            var box=mail.get(p.getUuid());if(box!=null)box.set(new MoveInput(bits,f,s));
        });
        ServerTickEvents.END_SERVER_TICK.register(MovementModule::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{for(UUID id:List.copyOf(sessions.keySet()))remove(id);railWorlds.clear();mail.clear();botMeters.clear();});
    }
    public static boolean isSliding(LivingEntity e){var s=sessions.get(e.getUuid());return s!=null&&s.state.sliding();}
    private static boolean requestDash(LivingEntity e){
        if(!match.active()||!match.participant(e)||!e.isAlive()||e.getWorld()!=match.world())return false;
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
        var b=mail.get(id);if(b!=null)b.set(null);
    }
    private static double bound(double x,double lo,double hi){return Double.isFinite(x)?Math.max(lo,Math.min(hi,x)):lo;}
    private static int baseStamina(String id){return (int)Math.round(Services.find(HeroCatalog.class).map(c->c.stamina(id)).orElse(3.0));}
    private static MovementState.Tuning tuning(LivingEntity p,String hero){
        return new MovementState.Tuning(baseStamina(hero)+(int)Math.round(StatsProvider.get(p,"stamina")),
            (int)Math.round(100/bound(1+StatsProvider.get(p,"stamina_regen_mult"),.25,4)),
            1+StatsProvider.get(p,"dash_distance_mult"),1+StatsProvider.get(p,"move_speed_mult"));
    }
    private static void tick(MinecraftServer server){
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList()){
            UUID id=p.getUuid();
            // Always consume the newest sample, including when outside a match; stale actions never replay later.
            var slot=mail.get(id);MoveInput newest=slot==null?null:slot.getAndSet(null);
            if(!match.active()||!match.participant(p)||match.world()!=p.getServerWorld()||!p.isAlive()||p.isSpectator()||
                p.hasVehicle()||p.isFallFlying()||p.isTouchingWater()||p.isInLava()||p.isSleeping()){
                remove(id);continue;
            }
            String hero=match.hero(p);MovementState.Tuning t=tuning(p,hero);Session s=sessions.get(id);
            if(s==null||s.player!=p||s.world!=p.getServerWorld()||!Objects.equals(hero,s.hero)){
                remove(id);s=new Session(p,t,hero);sessions.put(id,s);
            }
            if(newest!=null){s.input=newest;s.lastInput=p.age;}else if(p.age-s.lastInput>8)s.input=MoveInput.NONE;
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
        double bonus=.27+StatsProvider.get(p,"move_speed_mult");
        double speed=bound(bonus>0&&p.age-s.damageTick<25?bonus*.8:bonus,-.65,1.3);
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
        MoveInput in=s.requestedDash?new MoveInput(s.input.keys()|MoveInput.DASH,s.input.forward(),s.input.strafe()):s.input;s.requestedDash=false;
        var result=s.state.step(in,new MovementState.Surface(pos,vel,p.getYaw(),support,wall,slope,
            s.state.mode()!=MovementState.Mode.RAIL&&block,hit,measured,match.team(p)),t,railWorlds.getOrDefault(world,Collections.emptyMap()).values());
        if(result.railFeet()!=null){
            V3 delta=result.railFeet().sub(pos);
            if(delta.lengthSq()>12||!clearSweep(world,p,delta)){
                s.state.abortRail();sendVelocity(p,new V3(0,-.08,0));sendState(p,s,MovementState.Action.INTERRUPTED);return;
            }
            Vec3d next=mc(result.railFeet());
            // Only scripted rail travel uses position correction; normal dashes/jumps are server-confirmed vanilla velocity.
            p.networkHandler.requestTeleport(next.x,next.y,next.z,p.getYaw(),p.getPitch());
            p.fallDistance=0;
        }
        if(result.impulse()!=null)sendVelocity(p,result.impulse());
        if(result.action()==MovementState.Action.WALL_JUMP||result.action()==MovementState.Action.AIR_JUMP||result.action()==MovementState.Action.DASH_JUMP)
            p.fallDistance=0;
        sendState(p,s,result.action());
    }
    private static boolean clearSweep(ServerWorld world,ServerPlayerEntity p,V3 delta){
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
        var d=s.state.display(action);if(action==MovementState.Action.NONE&&p.age%4!=0&&s.lastSent!=null&&d.mode()==s.lastSent.mode())return;
        if(d.equals(s.lastSent)&&p.age%40!=0)return;
        s.lastSent=d;
        if(!ServerPlayNetworking.canSend(p,MovementIds.STATE))return;
        var b=PacketByteBufs.create();b.writeByte(d.mode().ordinal());b.writeShort(d.charge100());b.writeByte(d.capacity());
        b.writeVarInt(d.boostCooldown());b.writeByte(d.action().ordinal());ServerPlayNetworking.send(p,MovementIds.STATE,b);
    }
}
