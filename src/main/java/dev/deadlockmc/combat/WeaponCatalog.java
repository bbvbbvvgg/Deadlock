package dev.deadlockmc.combat;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import dev.deadlockmc.api.WeaponProfile;

/** Only numeric/identity observations from a pinned, public reference; no original game assets. */
public final class WeaponCatalog {
    private static final Map<String,Gun> PRIMARY=new HashMap<>(), ALT=new HashMap<>();
    private static final List<Gun> ALL=new ArrayList<>();
    static {
        try(var raw=Objects.requireNonNull(WeaponCatalog.class.getResourceAsStream("/data/deadlockmc/combat/weapons.tsv"),"weapons.tsv");
            var r=new BufferedReader(new InputStreamReader(raw,StandardCharsets.UTF_8))) {
            r.readLine(); String row;
            while((row=r.readLine())!=null) {
                String[] x=row.split("\t",-1);
                if(x.length!=32) throw new IllegalArgumentException("weapon columns: "+x.length);
                Gun g=new Gun(Gun.key(x[2]),Gun.key(x[1]),i(x,0),x[2],x[3].equals("alt"),
                    d(x,4),d(x,5),i(x,6),d(x,7),d(x,8),i(x,9)==1,d(x,10),d(x,11),d(x,12),
                    i(x,13),i(x,14),d(x,15),i(x,16)==1,i(x,17)==1,i(x,18),d(x,19),d(x,20),d(x,21),d(x,22),d(x,23),d(x,24),
                    x[25].isBlank()?Set.of():Set.of(x[25].split(",")),d(x,26),d(x,27),d(x,28),d(x,29),d(x,30),d(x,31));
                Map<String,Gun> table=g.alt()?ALT:PRIMARY;
                for(String alias: List.of(g.heroId(),g.alias(),"hero"+g.alias(),Integer.toString(g.sourceId()))) table.put(alias,g);
                if(!g.alt()) ALL.add(g);
            }
            alias("mo_krill","moandkrill"); alias("doorman","thedoorman"); alias("geist","ladygeist");
            alias("harrow","nurseharrow"); alias("talon","greytalon");
        } catch(IOException e) { throw new ExceptionInInitializerError(e); }
    }
    private static void alias(String a,String b){if(PRIMARY.containsKey(b))PRIMARY.put(Gun.key(a),PRIMARY.get(b));}
    private static double d(String[] x,int i){ return Double.parseDouble(x[i]); }
    private static int i(String[] x,int i){ return Integer.parseInt(x[i]); }
    public static Optional<Gun> find(String hero) {return Optional.ofNullable(PRIMARY.get(Gun.key(hero)));}
    public static Gun primary(String hero) {return find(hero).orElse(PRIMARY.get("abrams"));}
    public static Optional<Gun> alt(String hero) { Gun p=primary(hero);return Optional.ofNullable(ALT.get(p.heroId())); }
    public static List<Gun> all(){return List.copyOf(ALL);}
    public static WeaponProfile publicProfile(String hero) {
        Gun g=primary(hero);
        return new WeaponProfile(g.name(),g.damage()/Gun.HP_SCALE,g.roundsPerSecond(),g.clip(),g.reloadSec(),
            g.falloffEnd(),g.pellets(),g.spread(),g.falloffStart(),g.minimumScale(),g.speed(),g.headMultiplier());
    }
    private WeaponCatalog(){}
}
