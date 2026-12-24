package dev.deadlockmc.items;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/** Offline, immutable catalog. No network or original game art at runtime. */
public final class Catalog {
    public enum Category { WEAPON, VITALITY, SPIRIT }
    public record Item(String id,String name,Category category,int tier,int cost,boolean active,int cooldown,
                       List<String> components,Map<String,Double> innate,Map<String,Double> tuning) {
        public double number(String key,double fallback){ return innate.getOrDefault(key,tuning.getOrDefault(key,fallback)); }
        public Item { components=List.copyOf(components);innate=Map.copyOf(innate);tuning=Map.copyOf(tuning); }
    }
    private final Map<String,Item> byId,byAlias;
    private static final String RESOURCE="/assets/deadlockmc/items/catalog.tsv";
    private static final class Holder {static final Catalog INSTANCE=load();}
    public static Catalog get(){return Holder.INSTANCE;}
    public Collection<Item> all(){return byId.values();}
    public Item find(String id){return id==null?null:byAlias.get(slug(id));}
    static String slug(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_");}
    static Map<String,Double> props(String s){Map<String,Double> m=new LinkedHashMap<>();if(!s.isEmpty())for(String e:s.split(";")){int k=e.indexOf('=');m.put(e.substring(0,k),Double.parseDouble(e.substring(k+1)));}return m;}
    public Catalog(Collection<Item> items){Map<String,Item> m=new LinkedHashMap<>(), a=new HashMap<>();for(Item i:items){
        if(m.put(i.id,i)!=null||i.tier<1||i.tier>4||i.cost<=0||i.cooldown<0)throw new IllegalArgumentException("Invalid "+i.id);
        for(String k:List.of(i.id,slug(i.name))) if(a.put(k,i)!=null)throw new IllegalArgumentException("Duplicate alias "+k);
    } byId=Collections.unmodifiableMap(m);byAlias=Map.copyOf(a);
        for(Item i:items)for(String c:i.components){Item child=m.get(c);if(child==null||child.tier>=i.tier)throw new IllegalArgumentException("Bad recipe: "+i.id+" -> "+c);}
    }
    private static Catalog load(){try(var in=Objects.requireNonNull(Catalog.class.getResourceAsStream(RESOURCE),RESOURCE);
      var r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){return new Catalog(r.lines().filter(line->!line.startsWith("#")&&!line.isBlank()).map(line->{
        String[] f=line.split("\t",-1);if(f.length!=10)throw new IllegalArgumentException("Bad item row");
        return new Item(f[0],f[1],Category.valueOf(f[2].toUpperCase(Locale.ROOT)),Integer.parseInt(f[3]),Integer.parseInt(f[4]),f[5].equals("1"),(int)Math.round(20*Double.parseDouble(f[6])),f[7].isBlank()?List.of():List.of(f[7].split(",")),props(f[8]),props(f[9]));
      }).collect(Collectors.toList()));}catch(IOException e){throw new UncheckedIOException(e);}}
}
