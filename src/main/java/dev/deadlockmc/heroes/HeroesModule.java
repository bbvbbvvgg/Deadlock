package dev.deadlockmc.heroes;
import dev.deadlockmc.api.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.lang.reflect.Method;
import java.util.*;

public final class HeroesModule {
 public static final Identifier ACT=new Identifier("deadlockmc","heroes/action"),PICK=new Identifier("deadlockmc","heroes/pick"),STATE=new Identifier("deadlockmc","heroes/state");
 public static void initServer(MatchAccess game){
  HeroEngine e=new HeroEngine(game);Services.register(AbilityService.class,e);Services.register(DamageHooks.class,e);
  Services.register(HeroCatalog.class,new HeroCatalog(){
   private Method weapon;private boolean checked;
   public List<String> ids(){return HeroRoster.PLAYABLE;}
   public double health(String id){var h=HeroRoster.get(id);return h==null?20:h.health();}
   public double stamina(String id){var h=HeroRoster.get(id);return h==null?3:h.stamina();}
   public WeaponProfile weapon(String id){if(!checked){checked=true;try{weapon=Class.forName("dev.deadlockmc.combat.WeaponCatalog").getMethod("publicProfile",String.class);}catch(ClassNotFoundException ignored){}catch(ReflectiveOperationException r){throw new IllegalStateException(r);}}if(weapon==null)return WeaponProfile.DEFAULT;try{return (WeaponProfile)weapon.invoke(null,id);}catch(ReflectiveOperationException r){throw new IllegalStateException(r);}}
  });
  Map<UUID,Long> picks=new HashMap<>(),inputs=new HashMap<>();ServerPlayNetworking.registerGlobalReceiver(PICK,(server,p,handler,buf,reply)->{String id=buf.readString(48);
   server.execute(()->{long n=server.getTicks();if(picks.getOrDefault(p.getUuid(),Long.MIN_VALUE)>n)return;picks.put(p.getUuid(),n+6);if(!HeroRoster.playable(id))return;boolean selected=game.selectHero(p,id);p.sendMessage(Text.literal(selected?"Selected "+HeroRoster.get(id).name():"Pick a hero in the lobby before the match."),true);});});
  ServerPlayNetworking.registerGlobalReceiver(ACT,(server,p,handler,buf,reply)->{int slot=buf.readUnsignedByte(),op=buf.readUnsignedByte();if(slot>3||op>1)return;
   server.execute(()->{long n=server.getTicks();if(inputs.getOrDefault(p.getUuid(),Long.MIN_VALUE)>n)return;inputs.put(p.getUuid(),n+1);if(op==1)e.upgrade(p,slot);else e.cast(p,slot);});});
  ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{UUID u=handler.player.getUuid();picks.remove(u);inputs.remove(u);});
  ServerTickEvents.END_SERVER_TICK.register(server->{e.tick();if(server.getTicks()%6==0)for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList())if(ServerPlayNetworking.canSend(p,STATE)){var b=PacketByteBufs.create();List<net.minecraft.entity.LivingEntity> actors=game.active()?game.participants().stream().filter(x->x.getWorld()==p.getWorld()&&e.legal(x)).limit(12).toList():List.of();b.writeVarInt(actors.size());for(var x:actors){b.writeVarInt(x.getId());b.writeString(game.hero(x),48);}boolean own=e.legal(p);b.writeBoolean(own);if(own){b.writeString(game.hero(p),48);for(int i=0;i<4;i++){b.writeVarInt(e.wait(p,i));b.writeByte(e.st(p).clock.rank(i));b.writeByte(e.st(p).clock.charges(i,e.now,e.cap(p,i),e.cd(p,i)));b.writeBoolean(e.passive(p,i));}b.writeByte(Math.round(e.st(p).rage));}ServerPlayNetworking.send(p,STATE,b);}});
  ServerLifecycleEvents.SERVER_STOPPING.register(s->{e.clear();picks.clear();inputs.clear();});
 }
 private HeroesModule(){}
}
