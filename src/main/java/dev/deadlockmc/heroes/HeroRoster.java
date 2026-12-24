package dev.deadlockmc.heroes;
import com.google.gson.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** Audited factual snapshot; media and descriptions are deliberately not redistributed. */
public final class HeroRoster {
 public static final List<String> PLAYABLE=List.of("abrams","infernus","billy","kelvin","vindicta","shiv","drifter");
 public record Ability(int slot,String name,Map<String,Double> params,List<Map<String,Double>> tiers, Map<String,Double> scaling) {
  public double value(String key,double fallback,int rank,double spirit){double v=n(key,fallback),scale=scaling.getOrDefault(key,0d);for(int i=0;i<Math.min(rank,tiers.size());i++){v+=tiers.get(i).getOrDefault(key,0d);scale+=tiers.get(i).getOrDefault("scale:"+key,0d);}return v+scale*spirit;}
  public double n(String key,double fallback){return params.getOrDefault(key,fallback);}
  public int cd(){return Math.max(10,(int)Math.round(20*n("AbilityCooldown",10)));}
  public int capacity(){return Math.max(1,(int)n("AbilityCharges",1));}
  public int lock(){return Math.max(3,(int)Math.round(20*n("AbilityCooldownBetweenCharge",.15)));}
 }
 public record Hero(int id,String slug,String name,double health,int stamina,int color,List<Ability> skills){}
 private static final Map<String,Hero> MAP=load();
 public static Collection<Hero> all(){return MAP.values();}
 public static Hero get(String slug){return MAP.get(slug);}
 public static boolean playable(String id){return PLAYABLE.contains(id);}
 private static Map<String,Double> numeric(JsonObject j){var r=new HashMap<String,Double>();j.entrySet().forEach(x->r.put(x.getKey(),x.getValue().getAsDouble()));return Map.copyOf(r);}
 private static Map<String,Hero> load(){
  var map=new LinkedHashMap<String,Hero>();
  try(var stream=Objects.requireNonNull(HeroRoster.class.getResourceAsStream("/data/deadlockmc/heroes/roster.json"));var in=new InputStreamReader(stream,StandardCharsets.UTF_8)){
   for(var el:JsonParser.parseReader(in).getAsJsonArray()){
    var j=el.getAsJsonObject();var slots=new ArrayList<Ability>();
    for(var ae:j.getAsJsonArray("abilities")){var a=ae.getAsJsonObject();var p=new HashMap<String,Double>();a.getAsJsonObject("params").entrySet().forEach(x->p.put(x.getKey(),x.getValue().getAsDouble()));if(slots.size()!=a.get("slot").getAsInt())throw new IllegalStateException("slot order");slots.add(new Ability(slots.size(),a.get("name").getAsString(),Map.copyOf(p),java.util.stream.StreamSupport.stream(a.getAsJsonArray("tiers").spliterator(),false).map(v->numeric(v.getAsJsonObject())).toList(),numeric(a.getAsJsonObject("scaling"))));}
    var hero=new Hero(j.get("id").getAsInt(),j.get("slug").getAsString(),j.get("name").getAsString(),j.get("health").getAsDouble()/40.,j.get("stamina").getAsInt(),Integer.decode(j.get("color").getAsString()),List.copyOf(slots));
    if(slots.size()!=4||map.put(hero.slug,hero)!=null)throw new IllegalStateException("bad hero "+hero.slug);
   }
  }catch(IOException e){throw new UncheckedIOException(e);}if(!map.keySet().containsAll(PLAYABLE))throw new IllegalStateException("missing playable hero");return Collections.unmodifiableMap(map);
 }
 private HeroRoster(){}
}
