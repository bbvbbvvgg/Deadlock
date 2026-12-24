package dev.deadlockmc.items;

import dev.deadlockmc.api.*;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.entity.attribute.*;
import net.minecraft.util.math.BlockPos;
import java.util.*;

final class ShopRuntime implements ItemService, StatsProvider, ItemHitHooks {
    final MatchAccess game; final Effects fx; final Catalog catalog=Catalog.get();
    private ServerWorld arena; private ShopState db; private final Set<UUID> visits=new HashSet<>();
    private final Map<UUID,Long> combatTime=new HashMap<>(),lastHurt=new HashMap<>();
    private final Map<UUID,Integer> syncHash=new HashMap<>();
    private final Map<UUID,Rate> packetRates=new HashMap<>();
    private boolean inProc;
    private static final UUID BOT_SPEED=UUID.fromString("41ad09a2-32c2-42d7-a309-18a3958981b4");
    record Rate(long bucket,int used){}
    ShopRuntime(MatchAccess game){this.game=game;this.fx=new Effects(this);}
    boolean ready(){return game.active()&&game.world()!=null;}
    boolean member(LivingEntity a){return a!=null&&ready()&&game.world()==a.getWorld()&&game.participant(a)&&a.isAlive()&&!(a instanceof ServerPlayerEntity p&&p.isSpectator());}
    boolean near(LivingEntity a){return Services.find(ObjectiveProgress.class).map(x->x.atShop(a,game.team(a))).orElse(false);}
    int flex(LivingEntity a){return Math.max(0,Math.min(3,Services.find(ObjectiveProgress.class).map(x->x.destroyedEnemyWalkers(game.team(a))).orElse(0)));}
    boolean rate(ServerPlayerEntity p){long bucket=game.tick()/20;Rate r=packetRates.get(p.getUuid());if(r==null||r.bucket!=bucket)r=new Rate(bucket,0);
        if(r.used>=16)return false;packetRates.put(p.getUuid(),new Rate(bucket,r.used+1));return true;}
    private void state(){if(arena!=game.world()||db==null){arena=game.world();db=arena.getPersistentStateManager().getOrCreate(ShopState::read,ShopState::new,"deadlockmc_shop_v1");clearTransient();}
        if(db.round!=game.roundId()){db.round=game.roundId();db.builds.clear();db.markDirty();clearTransient();}}
    void clearTransient(){visits.clear();combatTime.clear();lastHurt.clear();syncHash.clear();packetRates.clear();fx.clear();}
    ShopBuild build(LivingEntity a){state();return db.builds.computeIfAbsent(a.getUuid(),id->new ShopBuild(catalog));}
    void dirty(){db.markDirty();}
    void leave(ServerPlayerEntity p){boolean had=visits.remove(p.getUuid());syncHash.remove(p.getUuid());packetRates.remove(p.getUuid());
        if(had&&db!=null){ShopBuild b=db.builds.get(p.getUuid());if(b!=null){b.closeVisit();dirty();}}}
    private void visit(LivingEntity e,boolean near){
        if(near)visits.add(e.getUuid());else if(visits.remove(e.getUuid())){ShopBuild b=db.builds.get(e.getUuid());if(b!=null){b.closeVisit();dirty();}}
    }
    boolean isHero(LivingEntity e){return game.participant(e);}
    ShopBuild.Quote purchase(LivingEntity a,String id){if(!member(a))return ShopBuild.Quote.no("not in a live match");
        var b=build(a);boolean near=near(a);visit(a,near);var q=b.buy(id,flex(a),game.souls(a),near,x->game.spendSouls(a,x));if(q.allowed()){dirty();}return q;}
    @Override public boolean buy(LivingEntity a,String id){return purchase(a,id).allowed();}
    @Override public boolean sell(LivingEntity a,String id){if(!member(a))return false;
        ShopBuild b=build(a);boolean near=near(a);visit(a,near);int refund=b.sell(id,near);if(refund<0)return false;game.refundSouls(a,refund);dirty();return true;}
    @Override public boolean activate(LivingEntity a,String id){if(!member(a)||value(a,"stunned")>0||value(a,"item_locked")>0)return false;
        var i=catalog.find(id);var b=build(a);if(i==null||!i.active()||!b.owns(i.id())||!ActionKit.supported(i)||b.remaining(i.id(),game.tick())>0)return false;
        int duration=fx.activate(a,i);if(duration<0)return false;b.cooldown(i.id(),game.tick()+Math.max(3,duration));dirty();return true;}
    @Override public List<String> inventory(LivingEntity a){return member(a)?build(a).ids():List.of();}
    @Override public double value(LivingEntity a,String key){if(a==null||!ready()||a.getWorld()!=game.world())return 0;
      // Non-roster, registered creeps and objectives may carry temporary item debuffs but never gear.
      double base=0;if(game.participant(a)){var b=build(a);base=b.stat(key);
        if(key.equals("move_speed_mult")&&b.owns("upgrade_chonky")){var i=catalog.find("fortitude");
            if(a.getHealth()>a.getMaxHealth()*i.number("HealthThreshold",75)/100)base+=i.number("BonusMoveSpeed",1.5)/7;}}
      return base+fx.value(a,key);}
    public float beforeDamage(LivingEntity a,LivingEntity b,DamageService.Kind k,float hp,boolean head){return inProc?hp:fx.beforeHit(a,b,k,hp,head);}
    @Override public void afterDamage(LivingEntity src,LivingEntity dst,DamageService.Kind kind,float lost,boolean head){
        if(inProc||!ready()||lost<=0||src==null||dst==null||src.getWorld()!=arena||dst.getWorld()!=arena)return;
        long tick=game.tick();combatTime.put(src.getUuid(),tick);combatTime.put(dst.getUuid(),tick);lastHurt.put(dst.getUuid(),tick);inProc=true;
        try{fx.onHit(src,dst,kind,lost,head);}finally{inProc=false;}
    }
    long lastCombat(LivingEntity a){return combatTime.getOrDefault(a.getUuid(),-200L);}
    void tick(){if(!ready()){if(arena!=null){clearTransient();arena=null;db=null;}return;}state();fx.tick();
        if(game.tick()%5!=0)return;
        for(var a:game.participants()){if(!member(a))continue;ShopBuild b=build(a);boolean near=near(a);visit(a,near);
            if(game.tick()%20==0){if(b.egg.owned){b.egg.advance(20);dirty();}double regen=b.stat("health_regen")+(game.tick()-lastCombat(a)>100?b.stat("ooc_regen"):0);
                if(b.owns("upgrade_chonky")){var f=catalog.find("fortitude");if(game.tick()-lastHurt.getOrDefault(a.getUuid(),-200L)>=Effects.ticks(f,"RestoreDelay",10))regen+=a.getMaxHealth()*f.number("HealLifePercentOutOfCombat",2.25)/100;}
                if(regen>0)fx.heal(a,regen);
                if(!(a instanceof ServerPlayerEntity))setSpeed(a,value(a,"move_speed_mult"));}
            if(a instanceof ServerPlayerEntity p){int h=Objects.hash(b.ids(),b.timers(),game.souls(p),game.roundId(),flex(p),near);
                if(!Objects.equals(syncHash.put(p.getUuid(),h),h)||game.tick()%80==0)ItemsModule.sendSnapshot(p,this,false,"");}
        }}
    private void setSpeed(LivingEntity a,double delta){var attr=a.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);if(attr==null)return;
        var old=attr.getModifier(BOT_SPEED);if(old!=null&&Math.abs(old.getValue()-delta)<1e-8)return;if(old!=null)attr.removeModifier(BOT_SPEED);
        if(Math.abs(delta)>1e-8)attr.addTemporaryModifier(new EntityAttributeModifier(BOT_SPEED,"Deadlock gear movement",Math.max(-.9,Math.min(3,delta)),EntityAttributeModifier.Operation.MULTIPLY_TOTAL));}
}
