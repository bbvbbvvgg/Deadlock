package dev.deadlockmc.world;

import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.effect.*;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.HitResult;
import java.util.*;
import static dev.deadlockmc.world.CityLayout.*;

/** Authority for generated arena geometry, its registered actors and objective progression. */
public final class WorldModule implements WorldHooks, SpawnProvider, ObjectiveProgress {
    static final String ARENA="deadlockmc:cursed_apple", ACTOR="deadlockmc_actor";
    private final MatchAccess match;
    private Round r;
    private WorldModule(MatchAccess match){this.match=match;}
    public static void initServer(MatchAccess match){
        WorldArt.register();var m=new WorldModule(match);
        Services.register(WorldHooks.class,m);Services.register(SpawnProvider.class,m);Services.register(ObjectiveProgress.class,m);
        ServerTickEvents.END_SERVER_TICK.register(s->{if(m.r!=null&&match.active())m.r.tick();});
        ServerLivingEntityEvents.AFTER_DEATH.register((e,src)->{if(m.r!=null&&e.getWorld()==m.r.w)m.r.onDeath(e,src);});
        ServerEntityEvents.ENTITY_LOAD.register((e,w)->{if(isArena(w)&&e.getCommandTags().contains(ACTOR)&&(m.r==null||!e.getCommandTags().contains(m.r.token)))w.getServer().execute(()->{if(!e.isRemoved())e.discard();});});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{if(m.r!=null)m.r.shutdown(true);m.r=null;});
        CommandRegistrationCallback.EVENT.register((d,reg,env)-> d.register(CommandManager.literal("dlworld").then(CommandManager.literal("status")
            .executes(c->{c.getSource().sendFeedback(()->Text.literal(m.r==null?"cursed apple: idle":m.r.status()),false);return 1;})).then(CommandManager.literal("map")
            .executes(c->{c.getSource().sendFeedback(()->Text.literal("york • west | broadway • mid | greenwich • east. bases (0,81,±100). shops at z=±26. mid boss lies below times square; stairs on the west side."),false);return 1;}))));
    }
    static boolean isArena(ServerWorld w){return w!=null&&w.getRegistryKey().getValue().toString().equals(ARENA);}
    @Override public BlockPos spawn(int team){var p=base(team);return new BlockPos(p.x(),p.y(),p.z());}
    @Override public void onMatchStart(ServerWorld w){
        if(!isArena(w))throw new IllegalArgumentException("refusing to build Cursed Apple outside its dedicated dimension");
        if(r!=null){if(r.w==w&&r.round==match.roundId())return;r.shutdown();}
        r=new Round(match,w);r.start();
    }
    @Override public void onMatchStop(ServerWorld w){if(r!=null&&r.w==w){r.shutdown();r=null;}}
    @Override public int destroyedEnemyWalkers(int team){return r!=null&&(team==0||team==1)?r.siege.walkersFallen(1-team):0;}
    @Override public boolean consumeRejuvenation(LivingEntity victim){
        // AFTER_DEATH on a bot runs after its HP has reached zero: participant(victim) is false here.
        if(r==null||r.ended||victim==null||victim.getWorld()!=r.w||match.team(victim)<0||
                !r.saved.reviveCredits.remove(victim.getUuid()))return false;
        if(!(victim instanceof ServerPlayerEntity))r.quickBotReturns.put(victim.getUuid(),victim.getBlockPos());
        r.saved.markDirty();return true;
    }
    @Override public boolean atShop(LivingEntity e,int t){
        if(r==null||e.getWorld()!=r.w||t<0||t>1)return false;
        int s=t==0?-1:1;
        if(base(t).distance2(e.getX(),e.getY(),e.getZ())<=13*13)return true;
        for(var loc:SHOPS){var p=loc.p();if(Integer.signum(p.z())!=s)continue;
            if(Math.abs(p.z())<50){Lane lane=p.x()<-20?Lane.YORK:p.x()>20?Lane.GREENWICH:Lane.BROADWAY;
                if(r.siege.objectives().stream().anyMatch(o->o.team()==t&&o.lane()==lane&&o.kind()==Siege.Kind.GUARDIAN&&r.siege.dead(o)))continue;}
            if(p.distance2(e.getX(),e.getY(),e.getZ())<=9*9)return true;
        }return false;
    }
    enum Role {BOT,TROOPER,MEDIC,OBJECTIVE,CAMP,BOSS,ORB,CRYSTAL}
    record Respawn(int due,Role role,int team,Lane lane,Point pos,String name,int tier){}
    static final class Actor {
        final MobEntity e;final Role role;final int team;final Lane lane;final Point home;
        final String name;final int tier; Siege.Objective objective;Lane dutyLane;String order="lane";Point goal;List<Point> route=List.of();int nextMacro,routeStep;
        int fire,action,shop,skill,expiry,orbsFor,orbValue,homeLife;boolean retreat;net.minecraft.entity.decoration.DisplayEntity.ItemDisplayEntity display;
        Actor(MobEntity e,Role role,int team,Lane lane,Point home,String name,int tier){this.e=e;this.role=role;this.team=team;this.lane=lane;this.home=home;this.name=name;this.tier=tier;this.dutyLane=lane;}
    }
    static final class Round {
        private static final int CITY_VERSION=2,MAX_UNITS=168;
        final MatchAccess m; final ServerWorld w; final String token="deadlockmc_session_"+UUID.randomUUID().toString().substring(0,8);
        final long round; final Siege siege=new Siege();final CitySave saved;
        final Map<UUID,Actor> actors=new LinkedHashMap<>();
        final List<Respawn> pending=new ArrayList<>(); final Map<UUID,Integer> portalCd=new HashMap<>();
        StreetGraph streets;
        final BlockState[] palette=new BlockState[CityBlocks.M.values().length];
        CityBlocks plan;int cursor,age,waves,secured,denied;boolean ready=false,ended=false,urnWest=true,urnLive=false;
        int nextUrn=20*60*10,urnHold=0,urnAt=0,urnTeam=-1,rejuvUntil[]=new int[]{0,0};
        UUID urnCarrier; Point urnDrop;
        Round(MatchAccess m,ServerWorld w){this.m=m;this.w=w;this.round=m.roundId();
            saved=w.getPersistentStateManager().getOrCreate(CitySave::read,CitySave::new,"deadlock_city_v1");}
        void start(){
            for(var mat:CityBlocks.M.values()){Identifier id=new Identifier(mat.id());if(!Registries.BLOCK.containsId(id))throw new IllegalStateException("unknown "+id);palette[mat.ordinal()]=Registries.BLOCK.get(id).getDefaultState();}
            if(saved.round==round)siege.restore(saved.destroyed);else{saved.destroyed.clear();saved.reviveCredits.clear();saved.round=round;saved.markDirty();}
            for(int t=0;t<2;t++){Point p=base(t);for(int x=-7;x<=7;x++)for(int z=-3;z<=3;z++)w.setBlockState(new BlockPos(p.x()+x,80,p.z()+z),Blocks.POLISHED_DEEPSLATE.getDefaultState(),Block.NOTIFY_LISTENERS);}
            CityBlocks geometry=new CityBlocks();streets=new StreetGraph(geometry);if(saved.cityVersion!=CITY_VERSION)plan=geometry;
            say("the cursed apple • york / broadway / greenwich");
            if(siege.winner()>=0){ended=true;m.win(siege.winner());}
        }
        void pin(){
            for(int cx=Math.floorDiv(-W,16);cx<=Math.floorDiv(W,16);cx++)for(int cz=Math.floorDiv(-D,16);cz<=Math.floorDiv(D,16);cz++){
                long id=ChunkPos.toLong(cx,cz);
                if(!w.getForcedChunks().contains(id)){w.setChunkForced(cx,cz,true);saved.ownedTickets.add(id);}
            }saved.markDirty();
        }
        void unpin(){for(long id:new ArrayList<>(saved.ownedTickets))w.setChunkForced(ChunkPos.getPackedX(id),ChunkPos.getPackedZ(id),false);saved.ownedTickets.clear();saved.markDirty();}
        void tick(){
            if(ended)return;
            if(!ready){
                if(plan!=null){
                    int placed=0,scanned=0;var mutable=new BlockPos.Mutable();
                    while(cursor<CityBlocks.N&&placed<2400&&scanned++<180000){int i=cursor++;var mat=plan.get(i);if(mat==CityBlocks.M.AIR)continue;
                        BlockState state=palette[mat.ordinal()];
                        if(mat==CityBlocks.M.CHAIN&&plan.y(i)==89)state=state.with(net.minecraft.state.property.Properties.AXIS,Direction.Axis.Z);
                        w.setBlockState(mutable.set(plan.x(i),plan.y(i),plan.z(i)),state,Block.NOTIFY_LISTENERS|Block.FORCE_STATE);placed++;}
                    if(cursor<CityBlocks.N)return;
                    saved.cityVersion=CITY_VERSION;saved.markDirty();plan=null;
                }
                ready=true;pin();registerRails();spawnWorld();say("lanes open • defend your patron");
            }
            age++;
            if(age==1||age%(age<42000?500:400)==0)wave();
            if(age==2||age%100==0||botDeaths.containsValue(age))balance();
            if(!pending.isEmpty()){var due=pending.stream().filter(q->q.due<=age).toList();pending.removeAll(due);
                for(var q:due){if(q.role==Role.BOT)continue; spawn(q.role,q.team,q.lane,q.pos,q.name,q.tier);}}
            if(age%4==0){
                for(Actor a:new ArrayList<>(actors.values())){if(!a.e.isAlive()||a.e.isRemoved())continue;think(a);}
                environmental();
            }
            if(age%60==0)actors.values().removeIf(a->{if(a.e.isRemoved()){if(a.display!=null)a.display.discard();m.unregisterActor(a.e);return true;}return false;});
        }
        private void registerRails(){Services.find(RailService.class).ifPresent(r->{r.clearRails(w);
            for(var l:Lane.values())for(int t=0;t<2;t++){
                var points=new ArrayList<>(l.rail());if(t==1)Collections.reverse(points);
                // Team rail can go from spawn to the front Guardian at the opposing edge.
                int max=5;for(var o:siege.objectives())if(o.team()==1-t&&o.lane()==l&&o.kind()==Siege.Kind.GUARDIAN&&siege.dead(o))max=8;
                double[][] path=points.stream().limit(max+1).map(p->new double[]{p.x()+.5,p.y()+.5,p.z()+.5}).toArray(double[][]::new);
                r.registerRail(w,"lane_"+l.name().toLowerCase(Locale.ROOT)+"_"+t,t,path);
            }});}
        void spawnWorld(){
            for(var o:siege.objectives()){if(siege.dead(o)||o.kind()==Siege.Kind.WEAKENED&&!siege.vulnerable(o))continue;objective(o);}
            for(int n=0;n<CAMPS.size();n++){var c=CAMPS.get(n);spawn(Role.CAMP,-1,Lane.BROADWAY,c.p(),c.name(),n%3);}
            spawn(Role.BOSS,-1,Lane.BROADWAY,MID,"mid boss",2);
        }
        void wave(){waves++;for(int t=0;t<2;t++)for(var l:Lane.values())for(int i=0;i<4;i++){Point p=stand(l,t,85,i-2);spawn(i==3?Role.MEDIC:Role.TROOPER,t,l,p,i==3?"candle medic":i==2?"candle bruiser":"candle trooper",siege.supers(t,l)?1:0);}}
        static final String[] HEROES={"abrams","infernus","kelvin","vindicta","shiv","warden","haze","bebop","dynamo","wraith","lash","pocket"};
        final Map<String,Integer> botDeaths=new HashMap<>();
        final Map<UUID,BlockPos> quickBotReturns=new HashMap<>();
        static UUID botId(long round,int team,int index){
            return UUID.nameUUIDFromBytes(("deadlockmc:bot:"+round+":"+team+":"+index).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        Point botReturn(int team,int index){
            var foot=quickBotReturns.get(botId(round,team,index));
            if(foot==null||w.isOutOfHeightLimit(foot)||!w.getWorldBorder().contains(foot)||!w.isChunkLoaded(foot))return base(team);
            // Conservative space for either humanoid body; never place a revived bot inside walls or mid-air.
            if(!w.getFluidState(foot).isEmpty()||!w.getFluidState(foot.up()).isEmpty()||
               !w.getBlockState(foot.down()).isSideSolidFullSquare(w,foot.down(),Direction.UP)||
               !w.isSpaceEmpty(null,new Box(foot.getX()+.15,foot.getY(),foot.getZ()+.15,foot.getX()+.85,foot.getY()+2,foot.getZ()+.85)))return base(team);
            return new Point(foot.getX(),foot.getY(),foot.getZ());
        }
        void balance(){
            for(int t=0;t<2;t++){final int team=t;int humans=(int)m.participants().stream().filter(e->e instanceof ServerPlayerEntity&&m.team(e)==team).count();
                var bots=actors.values().stream().filter(a->a.role==Role.BOT&&a.team==team&&a.e.isAlive()).toList();
                int desired=Math.max(0,6-humans);
                for(int i=desired;i<bots.size();i++)remove(bots.get(i));
                if(bots.size()>=desired)continue;
                int add=desired-bots.size();
                for(int i=0;i<desired&&add>0;i++){int index=i;
                    var catalog=Services.find(HeroCatalog.class);
                    String candidate=HEROES[(team*6+i)%HEROES.length];
                    String hero=catalog.map(c->c.exists(candidate)?candidate:c.ids().isEmpty()?"abrams":c.ids().get(index%c.ids().size())).orElse("abrams");
                    if(botDeaths.getOrDefault(team+":"+index,0)>age||bots.stream().anyMatch(a->a.tier==index))continue;
                    var a=spawn(Role.BOT,team,Lane.values()[i%3],botReturn(team,index),hero,index);if(a!=null){m.registerBot(a.e,team,hero);if(m.team(a.e)==team){add--;botDeaths.remove(team+":"+index);quickBotReturns.remove(a.e.getUuid());}else remove(a);}
                }
            }
        }
        Actor objective(Siege.Objective o){var a=spawn(Role.OBJECTIVE,o.team(),o.lane(),o.pos(),o.kind().name().toLowerCase(Locale.ROOT).replace('_',' '),o.kind().ordinal());
            if(a!=null){a.objective=o;lock(a);}return a;}
        void lock(Actor a){boolean locked=!siege.vulnerable(a.objective);a.e.setInvulnerable(locked);if(locked)a.e.addCommandTag("deadlockmc_locked");else a.e.removeScoreboardTag("deadlockmc_locked");}
        Actor spawn(Role role,int t,Lane lane,Point p,String name,int tier){
            if(actors.size()>=MAX_UNITS&&(role==Role.TROOPER||role==Role.MEDIC||role==Role.ORB))return null;
            boolean peace=w.getDifficulty()==Difficulty.PEACEFUL;
            EntityType<? extends MobEntity> type=switch(role){
                case BOT->peace?EntityType.VILLAGER:(t==0?EntityType.HUSK:EntityType.PILLAGER);
                case TROOPER,MEDIC->peace?EntityType.VILLAGER:EntityType.HUSK;
                case OBJECTIVE->EntityType.IRON_GOLEM;
                case CAMP->peace?EntityType.WOLF:switch(tier){case 0->EntityType.SPIDER;case 1->EntityType.HUSK;default->EntityType.VINDICATOR;};
                case BOSS->EntityType.IRON_GOLEM;case ORB,CRYSTAL->EntityType.ALLAY;
            };
            MobEntity e=type.create(w);if(e==null)return null;
            if(role==Role.BOT)e.setUuid(botId(round,t,tier));
            e.refreshPositionAndAngles(p.x()+.5,p.y(),p.z()+.5,t==0?0:180,0);
            e.setAiDisabled(true);e.setPersistent();e.setCanPickUpLoot(false);e.setSilent(true);
            e.addCommandTag(ACTOR);e.addCommandTag(token);if(t<0)e.addCommandTag("deadlockmc_neutral");
            if(role==Role.OBJECTIVE)e.addCommandTag("deadlockmc_structure");
            if(role==Role.ORB||role==Role.CRYSTAL){e.setNoGravity(true);e.setGlowing(true);e.addCommandTag("deadlockmc_orb");}
            if(role==Role.CRYSTAL)e.addCommandTag("deadlockmc_rejuv_crystal");
            var max=e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);double hp=switch(role){
                case BOT->Services.find(HeroCatalog.class).map(c->c.health(name)).orElse(22.0);
                case TROOPER,MEDIC->(tier>0?12:role==Role.MEDIC?8.75:name.equals("candle bruiser")?10:7.5)*(age>=42000?1.5:1);case ORB,CRYSTAL->1;
                case CAMP->12+tier*9;case BOSS->150;case OBJECTIVE->new int[]{48,100,34,54,105,130}[tier];};
            if(max!=null)max.setBaseValue(Math.max(1,Math.min(1024,hp)));e.setHealth(e.getMaxHealth());
            e.setCustomName(Text.literal((t==0?"◆ ":t==1?"◇ ":"")+name).formatted(t==0?Formatting.GOLD:t==1?Formatting.AQUA:Formatting.LIGHT_PURPLE));
            e.setCustomNameVisible(role==Role.BOT||role==Role.OBJECTIVE||role==Role.BOSS);
            if(role==Role.TROOPER||role==Role.MEDIC||role==Role.BOT){
                e.equipStack(EquipmentSlot.HEAD,new ItemStack(role==Role.MEDIC?Items.WHITE_CANDLE:t==0?Items.YELLOW_CANDLE:Items.CYAN_CANDLE));
                e.equipStack(EquipmentSlot.MAINHAND,new ItemStack(role==Role.MEDIC?Items.BLAZE_ROD:Items.CROSSBOW));
                if(name.equals("candle bruiser"))e.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_AXE));
                if(role==Role.BOT)e.equipStack(EquipmentSlot.CHEST,new ItemStack(t==0?Items.GOLDEN_CHESTPLATE:Items.IRON_CHESTPLATE));
                for(var slot:EquipmentSlot.values())e.setEquipmentDropChance(slot,0f);
            }
            NbtCompound n=new NbtCompound();e.writeNbt(n);n.putString("DeathLootTable","minecraft:empty");e.readNbt(n);
            Actor a=new Actor(e,role,t,lane,p,name,tier);actors.put(e.getUuid(),a);
            if(!w.spawnEntity(e)){actors.remove(e.getUuid());return null;}
            if(role!=Role.BOT)m.registerNpc(e,t);a.display=WorldArt.show(w,a,token);if(role==Role.CRYSTAL)a.expiry=age+1200;return a;
        }
        void remove(Actor a){if(a.display!=null)a.display.discard();actors.remove(a.e.getUuid());m.unregisterActor(a.e);a.e.discard();}
        void shutdown(){shutdown(false);}
        void shutdown(boolean preserveRoster){ended=true;if(urnCarrier!=null&&w.getEntity(urnCarrier) instanceof LivingEntity bearer)bearer.removeScoreboardTag("deadlockmc_urn_carrier");for(Actor a:new ArrayList<>(actors.values())){if(preserveRoster&&a.role==Role.BOT){actors.remove(a.e.getUuid());a.e.discard();}else remove(a);}pending.clear();portalCd.clear();
            Services.find(RailService.class).ifPresent(rs->rs.clearRails(w));unpin();}
        String status(){return "city "+(ready?"ready":("building "+(100*cursor/CityBlocks.N)+"%"))+" | waves "+waves+" | actors "+actors.size()+" | objectives down "+siege.snapshot().size()+" | souls secured/denied "+secured+"/"+denied+" | tick "+age;}
        void say(String s){for(var p:w.getPlayers())p.sendMessage(Text.literal(s).formatted(Formatting.GOLD),false);}
        void think(Actor a){
            var e=a.e;
            if(a.role==Role.ORB||a.role==Role.CRYSTAL){
                if(a.role==Role.ORB&&age>=a.expiry){creditOrb(a,a.orbsFor,null);remove(a);return;}
                if(a.role==Role.CRYSTAL&&age>=a.expiry&&a.expiry>0){remove(a);return;}
                if(age%8==0)particles(e,a.role==Role.ORB?2:5);return;
            }
            if(a.role==Role.OBJECTIVE&&a.objective==null)return;
            if(a.role==Role.OBJECTIVE&&siege.dead(a.objective)){remove(a);return;}
            if(a.role==Role.BOT){
                if(age%40<4&&nearOwnShop(a)){
                    var store=Services.find(ItemService.class);
                    if(store.isPresent()){
                        boolean gun=Set.of("haze","wraith","infernus","vindicta","warden").contains(a.name);
                        String[] build=gun?new String[]{"rapid_rounds","extended_magazine","bullet_lifesteal","swift_striker","titanic_magazine","extra_health"}:
                            new String[]{"extra_health","extra_spirit","extra_regen","improved_spirit","cold_front","boundless_spirit"};
                        var owned=store.get().inventory(e);
                        for(String it:build)if(!owned.contains(it)&&store.get().buy(e,it))break;
                    }
                    if(e.getHealth()<e.getMaxHealth())e.heal(Math.max(2,e.getMaxHealth()*.12f));
                }
                if(age%80<4&&m.abilityPoints(e)>0){final int slot=(a.skill++)%4;Services.find(AbilityService.class).ifPresent(x->x.upgrade(e,slot));}
                if(e.getHealth()<e.getMaxHealth()*.24f)a.retreat=true;
                if(e.getHealth()>e.getMaxHealth()*.8f)a.retreat=false;
                if(a.retreat){
                    var home=base(a.team);route(a,home,.91,"retreat");return;
                }
                if(age>=a.nextMacro){a.nextMacro=age+95+(Math.abs(e.getId())%28);planBot(a);}
                // A plausible bot will secure/deny visible souls instead of ignoring every orb.
                if(age%12<4){
                    Actor orb=actors.values().stream().filter(q->q.role==Role.ORB&&q.e.isAlive()&&e.squaredDistanceTo(q.e)<85&&sight(e,q.e))
                        .max(Comparator.comparingInt(q->q.orbsFor==a.team?0:1)).orElse(null);
                    if(orb!=null){face(e,orb.e);if(Services.find(CombatService.class).map(g->g.fire(e)).orElse(false))return;}
                }
            }
            if(a.role==Role.MEDIC&&age%40<4){
                LivingEntity wounded=null;double best=1;
                for(var b:targets()){if(!b.isAlive()||m.team(b)!=a.team||e.squaredDistanceTo(b)>100)continue;
                    double f=b.getHealth()/b.getMaxHealth();if(f<best){best=f;wounded=b;}}
                if(wounded!=null&&best<.95&&sight(e,wounded)){wounded.heal(1.3f);w.spawnParticles(ParticleTypes.HAPPY_VILLAGER,wounded.getX(),wounded.getBodyY(.75),wounded.getZ(),4,.3,.2,.3,.02);}
            }
            double range=switch(a.role){case OBJECTIVE->a.tier==1?18:14;case BOT->19;case CAMP->8;case BOSS->17;default->10;};
            var target=choose(a,range);
            if(target!=null){
                face(e,target);double d=e.distanceTo(target);
                if(a.role==Role.BOT){
                    var gun=Services.find(CombatService.class);
                    if(age>=a.action){a.action=age+28+(e.getId()%11);
                        int slot=Math.floorMod(age/29+e.getId(),4);
                        Services.find(AbilityService.class).ifPresent(service->{if(service.ready(e,slot))service.cast(e,slot);});
                    }
                    if(gun.isPresent()){
                        if(d<2.8&&age>=a.fire){gun.get().melee(e,age%12==0);a.fire=age+9;}
                        else if(!gun.get().fire(e)&&age%36<4)gun.get().reload(e);
                    }else if(age>=a.fire){a.fire=age+11;hit(e,target,1.1f);}
                    if(d>15||d<4&&e.getHealth()<e.getMaxHealth()*.6)move(e,target.getX(),target.getZ(),d<4?-.5:.5);
                }else if(a.role==Role.TROOPER||a.role==Role.MEDIC){
                    if(a.name.equals("candle bruiser")&&d>2.65){move(e,target.getX(),target.getZ(),.68);}
                    else if(age>=a.fire){a.fire=age+26+Math.floorMod(e.getId(),6);hit(e,target,(a.tier==1?1.7f:1.05f)*(a.name.equals("candle bruiser")?1.4f:1f));}
                }else if(a.role==Role.OBJECTIVE||a.role==Role.BOSS||a.role==Role.CAMP){
                    if(age>=a.fire){a.fire=age+(a.role==Role.CAMP?28:a.role==Role.BOSS?24:22);hit(e,target,
                        a.role==Role.BOSS?3.5f:a.role==Role.CAMP?1.0f+a.tier*.35f:a.tier==1?3.25f:2.4f);}
                    if(a.role==Role.CAMP&&d>3&&a.home.distance2(e.getX(),e.getY(),e.getZ())<64)move(e,target.getX(),target.getZ(),.42);
                }
            }else if(a.role==Role.TROOPER||a.role==Role.MEDIC||a.role==Role.BOT){
                if(a.role==Role.BOT&&a.goal!=null){
                    if(a.goal.distance2(e.getX(),e.getY(),e.getZ())>7){route(a,a.goal,.83,a.order);return;}
                    if(a.order.equals("urn"))return;
                    a.goal=null;a.route=List.of();a.order="lane";
                }
                // If this lane already breached the base, peel off to the two shrines, then patron.
                if((a.team==0?1:-1)*e.getZ()>72){
                    var step=siege.objectives().stream().filter(o->o.team()!=a.team&&siege.vulnerable(o)&&(o.lane()==a.dutyLane||o.kind().ordinal()>=Siege.Kind.SHRINE.ordinal()))
                        .min(Comparator.comparingDouble(o->o.pos().distance2(e.getX(),e.getY(),e.getZ())));
                    if(step.isPresent()){var dest=step.get().pos();move(e,dest.x()+.5,dest.z()+.5,.62);return;}
                }
                march(a,1,a.role==Role.BOT?.86:.60);
            }else if(a.role==Role.CAMP&&a.home.distance2(e.getX(),e.getY(),e.getZ())>4)move(e,a.home.x()+.5,a.home.z()+.5,.35);
        }
        boolean nearOwnShop(Actor a){
            if(base(a.team).distance2(a.e.getX(),a.e.getY(),a.e.getZ())<169)return true;
            return SHOPS.stream().anyMatch(p->Integer.signum(p.p().z())==(a.team==0?-1:1)&&p.p().distance2(a.e.getX(),a.e.getY(),a.e.getZ())<70);
        }
        Collection<LivingEntity> targets(){var all=new ArrayList<LivingEntity>(actors.size()+12);for(var a:actors.values())all.add(a.e);for(var p:w.getPlayers())if(m.participant(p)&&!p.isSpectator())all.add(p);return all;}
        LivingEntity choose(Actor a,double range){
            LivingEntity best=null;double bestScore=Double.POSITIVE_INFINITY;MobEntity source=a.e;
            for(var e:targets()){
                if(!e.isAlive()||e==source||e.isInvulnerable()||e.isRemoved())continue;
                int t=m.team(e);var b=actors.get(e.getUuid());
                if(b!=null&&(b.role==Role.ORB||b.role==Role.CRYSTAL))continue;
                if(a.team<0){if(!m.participant(e))continue;}else if(t<0){
                    if(a.role!=Role.BOT||b==null||!(a.order.equals("camp")&&b.role==Role.CAMP||a.order.equals("boss")&&b.role==Role.BOSS))continue;
                }else if(t==a.team)continue;
                double d=source.squaredDistanceTo(e);if(d>range*range)continue;
                double bias=0;if(a.role==Role.OBJECTIVE&&b!=null&&(b.role==Role.TROOPER||b.role==Role.MEDIC))bias=-170;
                if((a.role==Role.TROOPER||a.role==Role.MEDIC)&&b!=null&&b.role==Role.OBJECTIVE&&!siege.vulnerable(b.objective))continue;
                if(d+bias<bestScore&&sight(source,e)){bestScore=d+bias;best=e;}
            }return best;
        }
        boolean sight(LivingEntity a,LivingEntity b){return w.raycast(new RaycastContext(a.getEyePos(),b.getEyePos(),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,a)).getType()==HitResult.Type.MISS;}
        void face(LivingEntity e,LivingEntity target){
            e.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES,target.getEyePos());e.setHeadYaw(e.getYaw());e.setBodyYaw(e.getYaw());
        }
        void march(Actor a,int direction,double speed){
            var e=a.e;int sign=(a.team==0?1:-1)*direction;
            int dest=(int)Math.round(Math.max(-99,Math.min(99,e.getZ()+4*sign)));
            double off=(a.e.getId()%3-1)*.52;double x=a.dutyLane.x(dest)+.5+off;
            if(direction<0&&Math.abs(dest)>91)x=.5;
            move(e,x,dest+.5,speed);
        }
        void planBot(Actor a){
            var e=a.e;int advance=a.team==0?1:-1;
            // Delivering the urn overrides ordinary lane routines; a fallen carrier drops it via death hooks.
            if(Objects.equals(e.getUuid(),urnCarrier)){assign(a,urnWest?URN_EAST:URN_WEST,"urn");return;}
            if(urnLive&&urnCarrier==null&&a.tier==1&&urnDrop!=null){assign(a,urnDrop,"pickup");return;}
            if(a.tier>=4&&age>20*210){
                var boss=actors.values().stream().filter(v->v.role==Role.BOSS).findFirst().orElse(null);
                long allies=m.participants().stream().filter(v->m.team(v)==a.team&&Math.abs(v.getZ())<37).count();
                if(boss!=null&&allies>=3&&Math.abs(e.getZ())<28){assign(a,new Point(-5,81,1),"boss");return;}
            }
            // Avoid shopping while an enemy is within direct combat range.
            if(m.souls(e)>=800&&age>=a.shop&&m.participant(e)){
                var shop=SHOPS.stream().map(Place::p).filter(p->Integer.signum(p.z())==(a.team==0?-1:1))
                    .min(Comparator.comparingDouble(p->p.distance2(e.getX(),e.getY(),e.getZ()))).orElse(null);
                if(shop!=null&&shop.distance2(e.getX(),e.getY(),e.getZ())<1600){assign(a,shop,"buy");a.shop=age+190;return;}
            }
            // Two roamers can catch a deep enemy wave or clear a nearby camp between pushes.
            if(a.tier>=4&&age>1200){
                Actor threat=actors.values().stream().filter(v->v.team==1-a.team&&(v.role==Role.TROOPER||v.role==Role.MEDIC)&&v.e.getZ()*advance< -38)
                    .min(Comparator.comparingDouble(v->v.e.getZ()*advance)).orElse(null);
                if(threat!=null){a.dutyLane=threat.lane;assign(a,a.dutyLane.ground((int)threat.e.getZ()-advance*3),"defend");return;}
                Actor camp=actors.values().stream().filter(v->v.role==Role.CAMP&&e.squaredDistanceTo(v.e)<750)
                    .min(Comparator.comparingDouble(v->e.squaredDistanceTo(v.e))).orElse(null);
                if(camp!=null){assign(a,camp.home,"camp");return;}
            }
            a.dutyLane=a.lane;if(a.goal!=null&&!a.order.equals("retreat")){a.goal=null;a.route=List.of();}a.order="lane";
        }
        void assign(Actor a,Point target,String order){if(!target.equals(a.goal)||!a.order.equals(order))a.route=List.of();a.goal=target;a.order=order;}
        void route(Actor a,Point target,double speed,String order){
            if(!target.equals(a.goal)||!order.equals(a.order))assign(a,target,order);
            if(a.route.isEmpty()||a.routeStep>=a.route.size()){
                a.route=streets.path(a.e.getBlockX(),a.e.getBlockZ(),target.x(),target.z());a.routeStep=0;
                if(a.route.isEmpty()){march(a,order.equals("retreat")?-1:1,speed);return;}
            }
            var p=a.route.get(a.routeStep);
            if(Math.hypot(p.x()+.5-a.e.getX(),p.z()+.5-a.e.getZ())<.65){
                if(++a.routeStep>=a.route.size()){a.route=List.of();return;}p=a.route.get(a.routeStep);
            }
            move(a.e,p.x()+.5,p.z()+.5,speed);
        }
        void move(MobEntity e,double x,double z,double s){
            Vec3d step=new Vec3d(x-e.getX(),0,z-e.getZ());double n=step.length();if(n<.08)return;
            var delta=step.multiply(Math.min(Math.abs(s),n)/n*Math.signum(s));e.move(MovementType.SELF,delta);
            if(e.horizontalCollision&&e.isOnGround()){e.setVelocity(e.getVelocity().add(0,.40,0));}
            e.setYaw((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));e.setHeadYaw(e.getYaw());e.setBodyYaw(e.getYaw());
        }
        void hit(MobEntity a,LivingEntity b,float hp){
            if(b.getCommandTags().contains("deadlockmc_structure")&&age>=12000&&!b.getName().getString().contains("patron")){
                hp*=1+(float)Math.min(.25,(age-12000)/96000.0);
            }
            if(!a.isAlive()||!b.isAlive()||b.isInvulnerable())return;var damage=Services.find(DamageService.class);
            if(damage.isPresent())damage.get().damage(a,b,hp,DamageService.Kind.OBJECTIVE);
            else b.damage(w.getDamageSources().mobAttack(a),hp);
            Vec3d start=a.getEyePos(),end=b.getBodyY(.6)>0?new Vec3d(b.getX(),b.getBodyY(.6),b.getZ()):b.getEyePos();
            Vec3d d=end.subtract(start);for(int i=1;i<=5;i++){var pt=start.add(d.multiply(i/6.));w.spawnParticles(ParticleTypes.ELECTRIC_SPARK,pt.x,pt.y,pt.z,1,0,0,0,0);}
        }
        void particles(LivingEntity e,int count){w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME,e.getX(),e.getBodyY(.5),e.getZ(),count,.15,.15,.15,.005);}
        void onDeath(LivingEntity e,DamageSource cause){
            if(ended)return;
            if(Objects.equals(urnCarrier,e.getUuid()))dropUrn(e);
            Actor a=actors.remove(e.getUuid());if(a==null)return;if(a.display!=null)a.display.discard();
            LivingEntity killer=cause.getAttacker() instanceof LivingEntity l?l:e.getAttacker();
            int kt=killer==null?-1:m.team(killer);
            switch(a.role){
                case OBJECTIVE->{
                    if(a.objective!=null&&siege.destroy(a.objective)){
                        var o=a.objective;int atk=1-o.team();
                        rewardTeam(atk,switch(o.kind()){case GUARDIAN->165;case WALKER->240;case BASE_GUARDIAN->90;case SHRINE->210;default->300;});
                        saved.destroyed=new HashSet<>(siege.snapshot());saved.markDirty();
                        say(o.lane().label+" • "+a.name+" down");
                        for(var q:actors.values())if(q.objective!=null)lock(q);
                        if(o.kind()==Siege.Kind.GUARDIAN)registerRails();
                        if(o.kind()==Siege.Kind.PATRON)for(var q:siege.objectives())if(q.team()==o.team()&&q.kind()==Siege.Kind.WEAKENED)objective(q);
                        if(o.kind()==Siege.Kind.BASE_GUARDIAN&&siege.objectives().stream().filter(q->q.team()==o.team()&&q.lane()==o.lane()&&q.kind()==Siege.Kind.BASE_GUARDIAN).allMatch(siege::dead))
                            for(int i=0;i<3;i++)spawn(Role.TROOPER,atk,o.lane(),stand(o.lane(),atk,40,i-1),"reinforcement",1);
                        if(siege.winner()>=0){ended=true;m.win(siege.winner());}
                    }
                }
                case BOT->{long remaining=m.respawnTicksRemaining(e);botDeaths.put(a.team+":"+a.tier,age+(int)(remaining>0?remaining:20*(8+Math.min(9,age/1200))));}
                case CAMP->{if(kt>=0&&killer!=null)m.addSouls(killer,75+a.tier*50);pending.add(new Respawn(age+1200+400*a.tier,Role.CAMP,-1,a.lane,a.home,a.name,a.tier));}
                case BOSS->{
                    say("mid boss down • rejuvenators forming");
                    // The stepped pit has a floor at y=69 in the center and y=71 at x=±3, z=2.
                    // Crystals are no-gravity actors: place their feet above the local tread, not inside it.
                    for(int i=-1;i<=1;i++)pending.add(new Respawn(age+130,Role.CRYSTAL,-1,Lane.BROADWAY,new Point(i*3,i==0?70:72,2),"rejuvenator",2));
                    pending.add(new Respawn(age+20*60*6,Role.BOSS,-1,Lane.BROADWAY,MID,"mid boss",2));
                }
                case CRYSTAL->{if(kt>=0&&killer!=null&&m.participant(killer)){
                    saved.reviveCredits.add(killer.getUuid());saved.markDirty();
                    rejuvUntil[kt]=age+2400;rewardTeam(kt,100);say("rejuvenator claimed • "+killer.getName().getString());
                }}
                case TROOPER,MEDIC->{
                    int claim=1-a.team;
                    LivingEntity recipient=killer!=null&&m.participant(killer)&&kt==claim?killer:nearestHero(claim,e.getPos(),18);
                    if(recipient!=null)m.addSouls(recipient,25);
                    Actor orb=spawn(Role.ORB,-1,a.lane,new Point(e.getBlockX(),e.getBlockY()+2,e.getBlockZ()),"soul",0);
                    if(orb!=null){orb.orbsFor=claim;orb.orbValue=25;orb.expiry=age+42;}
                }
                case ORB->{if(kt>=0)creditOrb(a,kt,killer);}
            }
            if(a.role!=Role.BOT)m.unregisterActor(e);
        }
        LivingEntity nearestHero(int t,Vec3d pos,int range){return m.participants().stream().filter(e->e.isAlive()&&e.getWorld()==w&&m.team(e)==t&&e.getPos().squaredDistanceTo(pos)<=range*range)
            .min(Comparator.comparingDouble(p->p.getPos().squaredDistanceTo(pos))).orElse(null);}
        void creditOrb(Actor a,int t,LivingEntity shot){if(t!=0&&t!=1)return;
            var who=shot!=null&&m.participant(shot)&&m.team(shot)==t?shot:nearestHero(t,a.e.getPos(),22);
            if(who!=null){m.addSouls(who,a.orbValue);if(t==a.orbsFor)secured++;else denied++;}
        }
        void rewardTeam(int t,int n){for(var e:m.participants())if(m.team(e)==t&&e.getWorld()==w)m.addSouls(e,n);}
        void environmental(){
            for(var e:m.participants()){
                if(e.getWorld()!=w||!e.isAlive())continue;int team=m.team(e);if(team<0)continue;
                if(base(team).distance2(e.getX(),e.getY(),e.getZ())<=36&&age%20<4)e.heal(Math.max(.5f,e.getMaxHealth()*.06f));
                if(rejuvUntil[team]>age&&age%40<4)e.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION,45,0,false,false));
                if(!(e instanceof ServerPlayerEntity p))continue;
                if(e.getY()<59){Point base=base(team);p.teleport(w,base.x()+.5,base.y(),base.z()+.5,p.getYaw(),p.getPitch());}
                if(age>=portalCd.getOrDefault(p.getUuid(),0)&&p.isSneaking())for(int i=0;i<PORTALS.size();i++){
                    Point here=PORTALS.get(i);if(here.distance2(p.getX(),p.getY(),p.getZ())<=5){Point out=PORTALS.get(i^1);
                        p.teleport(w,out.x()+.5,out.y(),out.z()+1.5,p.getYaw(),p.getPitch());portalCd.put(p.getUuid(),age+80);break;}
                }
            }
            if(!urnLive&&age>=nextUrn){urnLive=true;urnDrop=urnWest?URN_WEST:URN_EAST;urnHold=0;urnTeam=-1;say("soul urn • "+(urnWest?"york":"greenwich"));}
            if(urnLive){
                if(urnCarrier==null){var p=urnDrop;w.spawnParticles(ParticleTypes.END_ROD,p.x()+.5,p.y()+1,p.z()+.5,3,.2,.3,.2,.02);
                    for(var e:m.participants())if(e.isAlive()&&e.getWorld()==w&&p.distance2(e.getX(),e.getY(),e.getZ())<5){urnCarrier=e.getUuid();e.addCommandTag("deadlockmc_urn_carrier");break;}}
                else{
                    var carrier=w.getEntity(urnCarrier);if(!(carrier instanceof LivingEntity e)||!e.isAlive()||!m.participant(e)){if(carrier instanceof LivingEntity l)dropUrn(l);else{urnCarrier=null;urnDrop=urnWest?URN_WEST:URN_EAST;}return;}
                    Point goal=urnWest?URN_EAST:URN_WEST;
                    if(goal.distance2(e.getX(),e.getY(),e.getZ())<20){
                        int team=m.team(e);var enemy=nearestHero(1-team,new Vec3d(goal.x(),goal.y(),goal.z()),5);
                        if(enemy==null){if(urnTeam!=team)urnHold=0;urnTeam=team;urnHold+=4;}
                        if(urnHold>=100){rewardTeam(team,250);say("urn delivered • team "+team);e.removeScoreboardTag("deadlockmc_urn_carrier");urnLive=false;urnCarrier=null;urnWest=!urnWest;nextUrn=age+6000;}
                    }else{urnHold=0;urnTeam=-1;}
                }
            }
        }
        void dropUrn(LivingEntity e){
            urnCarrier=null;e.removeScoreboardTag("deadlockmc_urn_carrier");urnHold=0;urnTeam=-1;
            urnDrop=inside(e.getBlockX(),e.getBlockZ())&&e.getBlockY()>=69?new Point(e.getBlockX(),e.getBlockY(),e.getBlockZ()):(urnWest?URN_WEST:URN_EAST);
        }
    }
}
