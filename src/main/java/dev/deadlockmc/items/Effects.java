package dev.deadlockmc.items;

import dev.deadlockmc.api.*;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.effect.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import java.util.*;

final class Effects {
    final ShopRuntime r;
    record Buff(String source,String key,double amount,long until,boolean harmful){}
    private final Map<UUID,List<Buff>> buffs=new HashMap<>();
    private final Map<UUID,Map<String,Long>> procTimes=new HashMap<>();
    private final ProcTracker procs=new ProcTracker();
    record TickTask(long due,Runnable task){}
    private final PriorityQueue<TickTask> tasks=new PriorityQueue<>(Comparator.comparingLong(TickTask::due));
    private final Set<UUID> tribute=new HashSet<>();
    Effects(ShopRuntime runtime){r=runtime;}
    long now(){return r.game.tick();}
    void clear(){buffs.clear();procTimes.clear();tasks.clear();tribute.clear();procs.clear();}
    double value(LivingEntity a,String key){var l=buffs.get(a.getUuid());if(l==null)return 0;
        double v=0;for(Buff b:l)if(b.until>now()&&b.key.equals(key))v+=b.amount;return v;}
    void buff(LivingEntity a,String source,String key,double amt,int ticks,boolean harmful){
        if(ticks<=0||amt==0||!valid(a)||harmful&&value(a,"unstoppable")>0)return;
        var list=buffs.computeIfAbsent(a.getUuid(),k->new ArrayList<>());list.removeIf(b->b.key.equals(key)&&b.source.equals(source));list.add(new Buff(source,key,amt,now()+ticks,harmful));
    }
    void clean(LivingEntity a){var l=buffs.get(a.getUuid());if(l!=null)l.removeIf(Buff::harmful);
        for(StatusEffect e:List.of(StatusEffects.SLOWNESS,StatusEffects.WEAKNESS,StatusEffects.BLINDNESS,StatusEffects.LEVITATION))a.removeStatusEffect(e);}
    boolean valid(LivingEntity e){return e!=null&&e.isAlive()&&e.getWorld()==r.game.world();}
    boolean foe(LivingEntity a,LivingEntity b){return valid(a)&&valid(b)&&r.game.enemies(a,b);}
    boolean friend(LivingEntity a,LivingEntity b){return valid(a)&&valid(b)&&r.game.team(a)>=0&&r.game.team(a)==r.game.team(b);}
    void effect(LivingEntity a,StatusEffect e,int t,int lv){if(valid(a))a.addStatusEffect(new StatusEffectInstance(e,Math.max(1,t),Math.min(10,Math.max(0,lv)),false,false,true));}
    void slow(LivingEntity t,String key,double pct,int ticks){if(value(t,"unstoppable")>0)return;
        buff(t,key,"move_speed_mult",-Math.min(.9,pct/100),ticks,true);
        // for non-heroes the normal hero movement component does not run
        if(!r.isHero(t))effect(t,StatusEffects.SLOWNESS,ticks,Math.max(0,(int)Math.round(pct/15)-1));}
    void stun(LivingEntity t,String key,int ticks){if(value(t,"unstoppable")>0)return;buff(t,key,"stunned",1,ticks,true);slow(t,key,90,ticks);}
    void heal(LivingEntity a,double raw){if(valid(a)&&raw>0)a.heal((float)(raw*Math.max(0,1+value(a,"healing_received_mult"))));}
    void hit(LivingEntity a,LivingEntity b,double hp){if(foe(a,b)&&hp>0)Services.find(DamageService.class).ifPresent(s->s.damage(a,b,(float)hp,DamageService.Kind.SPIRIT));}
    void particles(Vec3d v,boolean warm,int n){ServerWorld w=r.game.world();if(w!=null)w.spawnParticles(warm?ParticleTypes.FLAME:ParticleTypes.END_ROD,v.x,v.y+.8,v.z,n,.45,.5,.45,.035);}
    List<LivingEntity> around(LivingEntity a,Vec3d center,double range,boolean friendly){
        var box=new Box(center.x-range,center.y-range,center.z-range,center.x+range,center.y+range,center.z+range);
        return r.game.world().getEntitiesByClass(LivingEntity.class,box,x->(friendly?friend(a,x):foe(a,x))&&x.squaredDistanceTo(center)<=range*range&&visible(a,x)).stream().limit(32).toList();}
    boolean visible(LivingEntity a,LivingEntity t){if(a==t)return true;var w=r.game.world();
        return w.raycast(new RaycastContext(a.getEyePos(),t.getEyePos(),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,a)).getType()==HitResult.Type.MISS;}
    Vec3d aim(LivingEntity a,double range){Vec3d p=a.getEyePos(),end=p.add(a.getRotationVector().multiply(range));
        return r.game.world().raycast(new RaycastContext(p,end,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,a)).getPos();}
    LivingEntity target(LivingEntity a,double range,boolean ally){
        Vec3d eye=a.getEyePos(),end=aim(a,range);double smallest=eye.squaredDistanceTo(end)+1e-6;LivingEntity pick=null;
        for(var t:r.game.world().getEntitiesByClass(LivingEntity.class,new Box(eye,end).expand(.8),t->t!=a&&(ally?friend(a,t):foe(a,t)))){
            var box=t.getBoundingBox().expand(.18);var pos=box.contains(eye)?Optional.of(eye):box.raycast(eye,end);
            if(pos.isPresent()){double d=eye.squaredDistanceTo(pos.get());if(d<smallest){smallest=d;pick=t;}}
        }return pick==null&&ally?a:pick;
    }
    boolean place(LivingEntity a,Vec3d pos){var w=r.game.world();
        if(Math.abs(pos.y-a.getY())>32||!w.getWorldBorder().contains(BlockPos.ofFloored(pos))||!w.isChunkLoaded(BlockPos.ofFloored(pos))||
            !w.isSpaceEmpty(a,a.getBoundingBox().offset(pos.subtract(a.getPos()))))return false;
        a.requestTeleport(pos.x,pos.y,pos.z);a.fallDistance=0;return true;}
    boolean blink(LivingEntity a,double range){Vec3d base=a.getPos(),max=aim(a,range).subtract(a.getEyePos()),v=max.normalize();
        for(double dist=Math.min(range,max.length()-.55);dist>=1;dist-=.5){Vec3d p=base.add(v.multiply(dist));if(place(a,p))return true;}return false;}
    void later(int delta,Runnable work){if(tasks.size()<8192)tasks.add(new TickTask(now()+Math.max(1,delta),work));}
    void periodic(int dur,int interval,Runnable fn){for(int t=interval;t<=dur;t+=interval)later(t,fn);}
    static int ticks(Catalog.Item i,String key,double fallback){return (int)Math.round(i.number(key,fallback)*20);}
    void shield(LivingEntity t,double health,int dur){if(!valid(t))return;float before=t.getAbsorptionAmount();float add=(float)Math.max(0,health/40d);float total=Math.max(before,add);
        t.setAbsorptionAmount(total);later(dur,()->{if(valid(t)&&t.getAbsorptionAmount()<=total)t.setAbsorptionAmount(Math.min(before,t.getAbsorptionAmount()));});}
    boolean proc(LivingEntity a,String effect,long delay){var m=procTimes.computeIfAbsent(a.getUuid(),k->new HashMap<>());if(m.getOrDefault(effect,0L)>now())return false;m.put(effect,now()+Math.max(1,delay));return true;}
    void tick(){long t=now();if(t%200==0)procs.trim(t);while(!tasks.isEmpty()&&tasks.peek().due<=t)tasks.remove().task.run();
        if(t%20==0){buffs.values().forEach(l->l.removeIf(b->b.until<=t));buffs.values().removeIf(List::isEmpty);
            procTimes.values().forEach(m->m.values().removeIf(end->end<=t));procTimes.values().removeIf(Map::isEmpty);
            if(!tribute.isEmpty())for(var a:r.game.participants())if(tribute.contains(a.getUuid())){
                if(!r.member(a)||!r.build(a).owns("upgrade_blood_tribute")||a.getHealth()<=1.5){tribute.remove(a.getUuid());continue;}
                a.setHealth(Math.max(1,a.getHealth()-1.25f));buff(a,"tribute","fire_rate_mult",.35,22,false);buff(a,"tribute","move_speed_mult",2d/7,22,false);
            }
        }}
    int activate(LivingEntity a,Catalog.Item i){String id=i.id();int cd=i.cooldown(),dur=ticks(i,"AbilityDuration",5);
        double range=Math.min(48,i.number("AbilityCastRange",28));LivingEntity t=null;ActionKit.Action act=ActionKit.of(i);
        switch(act){
            case HEX,BARREL,DISARM,SAP,SILENCE,STUN,CURSE,FOCUS,DECAY,PORT,BOLT,VORTEX -> {t=target(a,range,false);if(t==null)return -1;}
            case WARD,RITE,RESCUE,SCOURGE -> t=target(a,range,true);
            default -> {}
        }
        final LivingEntity b=t;
        switch(act){
        case EGG -> {var bld=r.build(a);long generation=bld.egg.generation;Vec3d start=a.getPos();int chan=ticks(i,"AbilityChannelTime",2);
            later(chan,()->{if(!r.member(a)||bld.egg.generation!=generation||!bld.owns(EggProgress.ID)||a.squaredDistanceTo(start)>1||value(a,"stunned")>0)return;
                int payout=bld.hatch(now(),n->a.getRandom().nextInt(n));if(payout>0){r.game.addSouls(a,payout);r.dirty();particles(a.getPos(),true,12);}});cd=chan;}
        case BARRIER -> shield(a,i.number("CombatBarrier",200),ticks(i,"BarrierDuration",4));
        case WARD -> {dur=ticks(i,"BuffDuration",6);shield(t,i.number("GuardianWardCombatBarrier",i.number("CombatBarrier",250)),dur);buff(t,id,"move_speed_mult",i.number("BonusMoveSpeed",2)/7,dur,false);if(t!=a)cd=(int)(cd*(1-i.number("CooldownReductionPctOnOthers",50)/100));}
        case RITE -> {int total=ticks(i,"RegenDuration",20);long start=now();double per=i.number("TotalHealthRegen",300)/40/(total/20d);buff(t,id,"sprint_speed_mult",i.number("BonusSprintSpeed",2)/7,total,false);periodic(total,20,()->{if(valid(b)&&r.lastCombat(b)<=start)heal(b,per);});}
        case NOVA -> {int d=ticks(i,"RegenDuration",2);double hp=i.number("TotalHealthRegen",325)/40/(d/5d);for(var ally:around(a,a.getPos(),i.number("AuraRadius",18),true))periodic(d,5,()->heal(ally,hp));}
        case CLEANSE -> {clean(a);heal(a,i.number("HealOnActivate",250)/40);buff(a,id,"move_speed_mult",i.number("ActiveBonusMoveSpeed",2)/7,ticks(i,"BuffDuration",3),false);}
        case FLEET -> buff(a,id,"move_speed_mult",i.number("ActiveBonusMoveSpeed",3)/7,dur,false);
        case FROST,ARCTIC -> {for(var enemy:around(a,a.getPos(),i.number("EndRadius",10),false)){
            hit(a,enemy,i.number("Damage",95)/40);slow(enemy,id,i.number("MovementSpeedSlow",i.number("SlowPercent",48)),ticks(i,"SlowDuration",4));if(act==ActionKit.Action.ARCTIC)stun(enemy,id,ticks(i,"FreezeDuration",1));}}
        case HEX -> {slow(t,id,i.number("SlowPercent",16),dur);buff(t,id,"dash_locked",1,dur,true);}
        case BARREL -> {buff(t,id,"fire_rate_mult",-i.number("FireRateSlow",32)/100,dur,true);buff(t,id,"bullet_resist",i.number("BulletArmorReduction",-8)/100,dur,true);}
        case DISARM -> {buff(t,id,"disarmed",1,dur,true);buff(t,id,"bullet_resist",i.number("BulletArmorReduction",-13)/100,dur,true);}
        case SILENCE -> {hit(a,t,i.number("Damage",75)/40);buff(t,id,"silenced",1,dur,true);}
        case SAP,FOCUS -> {int weakness=ticks(i,"ResistReductionDuration",dur/20d);buff(t,id,"spirit_resist",i.number("MagicResistReduction",-9)/100,weakness,true);buff(t,id,"spirit_power",i.number("TechPowerReduction",-30),weakness,true);if(act==ActionKit.Action.FOCUS)buff(t,id,"silenced",1,dur,true);}
        case STUN -> {int delay=ticks(i,"StunDelay",2);double extra=Math.max(0,Math.min(1,(t.getY()-a.getY())/i.number("MaxHeightForBonus",30)));int st=ticks(i,"StunDuration",.5)+(int)(extra*ticks(i,"MaxBonusDuration",1.5));later(delay,()->{if(foe(a,b)){stun(b,id,st);b.addVelocity(0,-.8,0);b.velocityModified=true;particles(b.getPos(),false,8);}});}
        case BLINK -> {if(!blink(a,range))return -1;buff(a,id,"bullet_resist",i.number("BulletResist",30)/100,ticks(i,"CasterBuffDuration",6),false);}
        case LEAP -> {a.setVelocity(a.getVelocity().add(a.getRotationVector().multiply(.45)).add(0,1.3,0));a.velocityModified=true;a.fallDistance=0;shield(a,i.number("CombatBarrier",200),ticks(i,"BarrierDuration",8));}
        case METAL -> {buff(a,id,"bullet_immune",1,dur,false);buff(a,id,"move_speed_mult",i.number("ActiveMoveSpeedPenalty",-1.5)/7,dur,false);}
        case INVULN -> {for(String k:List.of("invulnerable","silenced","disarmed","dash_locked","item_locked"))buff(a,id,k,1,dur,false);buff(a,id,"move_speed_mult",-.95,dur,false);effect(a,StatusEffects.SLOWNESS,dur,8);}
        case BULK -> {buff(a,id,"bullet_resist",i.number("BuffBulletResist",35)/100,dur,false);buff(a,id,"spirit_resist",i.number("BuffTechResist",35)/100,dur,false);buff(a,id,"melee_damage_mult",i.number("BonusMeleeDamagePercent",30)/100,dur,false);periodic(dur,10,()->{if(valid(a))for(var e:around(a,a.getPos(),i.number("Radius",14),false))slow(e,id,i.number("SlowPercent",24),14);});}
        case UNSTOP -> {clean(a);buff(a,id,"unstoppable",1,dur,false);}
        case HASTE -> {buff(a,id,"fire_rate_mult",i.number("ActiveBonusFireRate",32)/100,dur,false);if(i.name().equals("Vampiric Burst")){buff(a,id,"bullet_lifesteal",i.number("ActiveBonusLifesteal",75)/100,dur,false);Services.find(CombatService.class).ifPresent(x->x.restoreMagazine(a,.75));}else{buff(a,id,"spirit_resist",i.number("TechResist",40)/100,dur,false);buff(a,id,"move_speed_mult",i.number("ActiveBonusMoveSpeed",1.5)/7,dur,false);}}
        case INFUSE -> {buff(a,id,"spirit_power",i.number("BonusSpirit",30),dur,false);buff(a,id,"spirit_lifesteal",i.number("AbilityLifestealPercentHero",75)/100,dur,false);}
        case AURA -> {for(var e:around(a,a.getPos(),i.number("ActiveRadius",35),true)){buff(e,id,"fire_rate_mult",i.number("BonusFireRate",26)/100,dur,false);buff(e,id,"move_speed_mult",i.number("ActiveBonusMoveSpeed",2.25)/7,dur,false);}}
        case VEIL -> {effect(a,StatusEffects.INVISIBILITY,dur,0);buff(a,id,"move_speed_mult",i.number("InvisMoveSpeedMod",5)/7,dur,false);}
        case DECAY -> {buff(t,id,"healing_received_mult",i.number("HealAmpReceivePenaltyPercent",-55)/100,dur,true);periodic(dur,20,()->{if(foe(a,b))hit(a,b,b.getMaxHealth()*i.number("DotHealthPercent",1.95)/100);});}
        case CURSE -> {for(String k:List.of("silenced","disarmed","item_locked","dash_locked"))buff(t,id,k,1,dur,true);}
        case BOLT -> {hit(a,t,i.number("Damage",100)/40);slow(t,id,i.number("MaxSlowPercent",60),ticks(i,"SlowDuration",3));}
        case VORTEX -> {for(var e:around(a,t.getPos(),i.number("CaptureRadius",12),false)){slow(e,id,i.number("SlowPercent",28),dur);buff(e,id,"dash_locked",1,dur,true);}}
        case SCORCH -> {Vec3d pos=aim(a,22);int d=dur;for(int elapsed=10;elapsed<=d;elapsed+=10){double damage=Math.min(i.number("DPSMax",95),i.number("DPS",45)+i.number("DPSIncrease",7)*elapsed/20d)/80;later(elapsed,()->{if(valid(a)){particles(pos,true,10);for(var e:around(a,pos,i.number("Radius",10),false)){hit(a,e,damage);buff(e,id,"bullet_resist",i.number("BulletArmorReduction",-7)/100,15,true);}}});}}
        case PORT -> {Vec3d dir=a.getPos().subtract(t.getPos()).multiply(1,0,1).normalize();if(!place(a,t.getPos().add(dir.multiply(1.7))))return -1;hit(a,t,i.number("ImpactDamage",75)/40);slow(t,id,i.number("SlowPercent",40),ticks(i,"SlowDuration",3));buff(t,id,"disarmed",1,ticks(i,"SlowDuration",3),true);}
        case SCOURGE -> {buff(t,id,"spirit_resist",i.number("TechResist",40)/100,dur,false);periodic(dur,10,()->{if(valid(b)&&valid(a))for(var e:around(a,b.getPos(),i.number("AuraRadius",10),false))hit(a,e,e.getMaxHealth()*i.number("MaxHealthPercentAsDPS",2.3)/200);});}
        case RETURN -> {buff(a,id,"return_bullet",i.number("BulletDamageReflectedPct",65)/100,dur,false);buff(a,id,"return_spirit",i.number("SpiritDamageReflectedPct",25)/100,dur,false);}
        case REFRESH -> {if(!Services.find(AbilityService.class).map(x->x.resetCooldowns(a,id.equals("upgrade_ability_refresher")?-1:0)).orElse(false))return -1;}
        case RESCUE -> {if(t==a)return -1;int d=ticks(i,"AbilityChannelTime",2.5);periodic(d,5,()->{if(valid(a)&&valid(b)&&a.squaredDistanceTo(b)<=range*range&&visible(a,b)){heal(b,b.getMaxHealth()*i.number("HealPercentAmount",20)/100*5/d);b.addVelocity(a.getPos().subtract(b.getPos()).normalize().multiply(.14));b.velocityModified=true;}});}
        case CARPET -> {effect(a,StatusEffects.SLOW_FALLING,dur,0);effect(a,StatusEffects.LEVITATION,25,2);buff(a,id,"move_speed_mult",.4,dur,false);}
        case TRIBUTE -> {if(!tribute.remove(a.getUuid()))tribute.add(a.getUuid());}
        case MULTISHOT -> buff(a,id,"split_shot",1,ticks(i,"BonusShotsDuration",5),false);
        default -> {return -1;}
        }
        particles(t!=null?t.getPos():a.getPos(),act==ActionKit.Action.SCORCH||i.category()==Catalog.Category.WEAPON,8);return cd;
    }
    float beforeHit(LivingEntity a,LivingEntity b,DamageService.Kind kind,float hp,boolean head){
        if(!r.member(a)||!foe(a,b)||hp<=0)return hp;double out=hp;
        for(String id:r.build(a).ids()){var i=r.catalog.find(id);
            if(kind==DamageService.Kind.SPIRIT&&id.equals("upgrade_escalating_exposure"))out+=hp*procs.exposure(new ProcTracker.Pair(a.getUuid(),b.getUuid()),now())*i.number("MagicIncreasePerStack",4.5)/100;
            if(kind==DamageService.Kind.BULLET){
                if(i.tuning().containsKey("CloseRangeBonusWeaponPower")&&a.squaredDistanceTo(b)<=Math.pow(i.number("CloseRangeBonusDamageRange",15),2))out+=hp*i.number("CloseRangeBonusWeaponPower",0)/100;
                if(i.tuning().containsKey("LongRangeBonusWeaponPower")&&a.squaredDistanceTo(b)>=Math.pow(i.number("LongRangeBonusWeaponPowerMinRange",15),2))out+=hp*i.number("LongRangeBonusWeaponPower",0)/100;
                if(id.equals("upgrade_hollow_point_rounds")&&a.getHealth()>a.getMaxHealth()*i.number("LifeThreshold",65)/100)out+=hp*i.number("BaseAttackDamagePercent",35)/100;
                if(head&&i.tuning().containsKey("HeadShotBonusDamage")&&proc(a,id,i.cooldown()))out+=i.number("HeadShotBonusDamage",45)/40;
            }
        }if(r.build(a).owns(EggProgress.ID))out*=1+r.catalog.find(EggProgress.ID).number("OutgoingDamagePenaltyPercent",-12)/100;return (float)Math.min(10000,out);
    }
    void knockedOut(LivingEntity who){
        if(who==null||!r.ready()||who.getWorld()!=r.game.world()||r.game.hero(who).isBlank())return;
        for(UUID id:procs.reap(who.getUuid(),now()))if(r.game.world().getEntity(id) instanceof LivingEntity a&&r.member(a)&&r.build(a).owns("upgrade_healbane"))
            heal(a,r.catalog.find("healbane").number("HealOnKill",170)/40);
    }
    void onHit(LivingEntity a,LivingEntity b,DamageService.Kind kind,float lost,boolean head){
        if(!valid(a)||b==null||b.getWorld()!=r.game.world()||!r.game.enemies(a,b))return;
        if(kind==DamageService.Kind.BULLET&&value(b,"return_bullet")>0)hit(b,a,lost*value(b,"return_bullet"));
        else if(kind==DamageService.Kind.SPIRIT&&value(b,"return_spirit")>0)hit(b,a,lost*value(b,"return_spirit"));
        if(!r.member(a))return;ShopBuild build=r.build(a);boolean bullet=kind==DamageService.Kind.BULLET,spirit=kind==DamageService.Kind.SPIRIT,melee=kind==DamageService.Kind.MELEE;
        if(bullet&&value(a,"split_shot")>0&&proc(a,"split_hit",2)){
            Vec3d dir=b.getPos().subtract(a.getPos()).normalize();for(var e:around(a,b.getPos(),10,false).stream().filter(e->e!=b&&e.getPos().subtract(a.getPos()).normalize().dotProduct(dir)>.9).limit(4).toList())hit(a,e,lost*.5);
        }
        var pair=new ProcTracker.Pair(a.getUuid(),b.getUuid());
        for(String id:build.ids()){
            var i=r.catalog.find(id);int d=ticks(i,"AbilityDuration",6);
            switch(id){
            case "upgrade_medic_bullets" -> {if(bullet&&proc(a,id,i.cooldown()))heal(a,i.number(r.isHero(b)?"HealFromHero":"HealFromNPC",20)/40);}
            case "upgrade_crackshot" -> {if(bullet&&proc(a,id,i.cooldown()))hit(a,b,i.number("ProcBonusMagicDamage",40)/40);}
            case "upgrade_chain_lightning","upgrade_capacitor" -> {if(bullet&&a.getRandom().nextFloat()*100<i.number("ProcChance",15)&&proc(a,id,ticks(i,"ProcCooldown",.2))){
                for(var e:around(a,b.getPos(),i.number("ChainRadius",8),false).stream().limit((long)i.number("ChainCount",4)).toList()){hit(a,e,i.number("DamagePerChain",33)/40);particles(e.getPos(),false,4);}}}
            case "upgrade_headhunter" -> {if(head&&bullet&&proc(a,id+"_heal",i.cooldown())){heal(a,a.getMaxHealth()*i.number("HealPercentPerHeadshot",4)/100);buff(a,id,"move_speed_mult",i.number("BonusMoveSpeed",1.75)/7,ticks(i,"MovementSpeedBonusDuration",3),false);}}
            case "upgrade_headshot_booster2","upgrade_banshee_slugs" -> {if(head&&bullet){int sec=ticks(i,"DebuffDuration",12);buff(b,id,"bullet_resist",i.number("BulletResistReduction",-12)/100,sec,true);buff(b,id,"spirit_resist",i.number("MagicResistReduction",0)/100,sec,true);buff(b,id,"healing_received_mult",i.number("HealAmpReceivePenaltyPercent",0)/100,sec,true);}}
            case "upgrade_magic_burst","upgrade_magic_shock" -> {if(spirit&&lost>=i.number("MinimumDamage",80)/40&&proc(a,id,i.cooldown()))hit(a,b,i.number("Damage",40)/40+b.getHealth()*i.number("CurrentHealthDamage",0)/100);}
            case "upgrade_lifestrike_gauntlets","upgrade_boxing_glove" -> {if(melee&&proc(a,id,i.cooldown())){double scale=r.isHero(b)?1:i.number("NonHeroHealPct",30)/100;heal(a,scale*(i.number("LifestrikeHeal",i.number("LifestealHeal",100))/40+lost*i.number("LifestealHealPercent",0)/100));if(i.tuning().containsKey("SlowPercent"))slow(b,id,i.number("SlowPercent",48),ticks(i,"SlowDuration",2.5));}}
            case "upgrade_acolytes_glove","upgrade_spirit_snatch" -> {if(melee&&proc(a,id,i.cooldown())){buff(b,id,"spirit_resist",i.number("TechArmorDamageReduction",-6)/100,d,true);buff(b,id,"spirit_power",i.number("TechPowerReduction",0),d,true);buff(a,id,"spirit_power",i.number("TechPowerGain",0),d,false);buff(a,id,"spirit_resist",i.number("TechArmorGain",0)/100,d,false);hit(a,b,i.number("SpiritDamage",40)/40);}}
            case "upgrade_bullet_resist_shredder" -> {if(spirit)buff(b,id,"bullet_resist",i.number("BulletArmorReduction",-10)/100,d,true);}
            case "upgrade_magic_vulnerability","upgrade_escalating_exposure" -> {if(spirit){buff(b,id,"spirit_resist",i.number("TechArmorDamageReduction",-8)/100,d,true);
                if(id.equals("upgrade_escalating_exposure"))procs.expose(pair,now(),(int)i.number("MaxStacks",12),ticks(i,"ProcCooldown",.7),d);}}
            case "upgrade_spirit_burn" -> {if(spirit&&procs.burn(pair,now(),lost,i.number("DamageThreshold",500)/40,ticks(i,"DamageThresholdDuration",5),ticks(i,"ImmunityDuration",20))){
                int dur=ticks(i,"DebuffDuration",7),step=ticks(i,"TickRate",.5);double scale=r.isHero(b)?1:i.number("DamagePctVsNonHeroes",50)/100;
                Vec3d center=b.getPos();particles(center,true,12);for(var other:around(a,center,i.number("ExplosionRadius",3),false))
                    hit(a,other,i.number("ExplosionDamage",50)/40*(r.isHero(other)?1:i.number("DamagePctVsNonHeroes",50)/100));
                buff(b,id,"healing_received_mult",i.number("HealAmpReceivePenaltyPercent",-70)/100,dur,true);
                periodic(dur,step,()->{if(foe(a,b)){hit(a,b,scale*i.number("DPS",24)/40*step/20);particles(b.getPos(),true,2);}});
            }}
            case "upgrade_magic_slow" -> {if(spirit)slow(b,id,i.number("MovementSpeedSlow",24),d);}
            case "upgrade_suppressor" -> {if(spirit)buff(b,id,"fire_rate_mult",-i.number("FireRateSlow",28)/100,d,true);}
            case "upgrade_healbane" -> {if(spirit){buff(b,id,"healing_received_mult",i.number("HealAmpReceivePenaltyPercent",-35)/100,d,true);if(!r.game.hero(b).isBlank())procs.bane(pair,now(),d);}}
            case "upgrade_tech_defense_shredders","upgrade_spellslinger_headshots" -> {if(bullet)buff(b,id,"spirit_resist",i.number("TechArmorDamageReduction",-8)/100,ticks(i,"DebuffDuration",8),true);}
            case "upgrade_close_quarter_combat" -> {if(bullet&&a.squaredDistanceTo(b)<=Math.pow(i.number("CloseRangeBonusDamageRange",15),2))slow(b,id,i.number("SlowPercent",20),ticks(i,"SlowDuration",2.5));}
            case "upgrade_hollow_point_rounds" -> {if(bullet&&a.getHealth()>a.getMaxHealth()*i.number("LifeThreshold",65)/100)buff(b,id,"bullet_resist",i.number("BulletArmorReduction",-10)/100,ticks(i,"DebuffDuration",8),true);}
            }
        }
        if(!b.isAlive()||(!r.game.hero(b).isBlank()&&!r.game.participant(b)))knockedOut(b);
    }
}
