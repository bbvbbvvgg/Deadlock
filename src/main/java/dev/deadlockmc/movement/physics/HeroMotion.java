package dev.deadlockmc.movement.physics;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Factual numerical snapshot; full source models/art are not required or distributed. */
public record HeroMotion(double walkMps,double sprintBonusMps,int stamina,double regenPerSecond,
                         double groundDashMeters,double groundDashSeconds,double airDashMeters,double airDashSeconds) {
    public HeroMotion {
        if(walkMps<1||walkMps>20||sprintBonusMps<0||sprintBonusMps>10||stamina<1||stamina>12||
            regenPerSecond<=0||regenPerSecond>2||groundDashMeters<=0||groundDashMeters>32||
            airDashMeters<=0||airDashMeters>32||groundDashSeconds<.1||groundDashSeconds>3||
            airDashSeconds<.1||airDashSeconds>3||!Double.isFinite(walkMps+sprintBonusMps+regenPerSecond+groundDashMeters+
            groundDashSeconds+airDashMeters+airDashSeconds))throw new IllegalArgumentException("Invalid hero traversal profile");
    }
    public static final HeroMotion FALLBACK=new HeroMotion(6.7,1.6,3,.222222,10,.68,8,.47);
    private static final Map<String,HeroMotion> ALL=load();
    public static HeroMotion of(String slug){return slug==null?FALLBACK:ALL.getOrDefault(slug,FALLBACK);}
    public static Set<String> ids(){return ALL.keySet();}
    private static Map<String,HeroMotion> load(){
        String path="/data/deadlockmc/movement/hero-motion.csv";
        InputStream stream=HeroMotion.class.getResourceAsStream(path);
        if(stream==null)throw new IllegalStateException("Missing hero movement snapshot: "+path);
        Map<String,HeroMotion> result=new LinkedHashMap<>();
        try(BufferedReader br=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
            String line=br.readLine();if(line==null||!line.startsWith("slug,max_move_speed,"))throw new IOException("invalid header");
            while((line=br.readLine())!=null){if(line.isBlank())continue;String[] f=line.split(",",-1);
                if(f.length!=9||!f[0].matches("[a-z0-9_]+"))throw new IOException("invalid row");
                HeroMotion h=new HeroMotion(Double.parseDouble(f[1]),Double.parseDouble(f[2]),Integer.parseInt(f[3]),Double.parseDouble(f[4]),
                    Double.parseDouble(f[5]),Double.parseDouble(f[6]),Double.parseDouble(f[7]),Double.parseDouble(f[8]));
                if(result.put(f[0],h)!=null)throw new IOException("duplicate "+f[0]);
            }
        }catch(IOException|RuntimeException e){throw new IllegalStateException("Cannot read "+path,e);}
        if(result.isEmpty())throw new IllegalStateException("Empty hero movement snapshot");
        return Collections.unmodifiableMap(result);
    }
    public int regenTicks(){return (int)Math.round(20/regenPerSecond);}
    public int dashTicks(boolean air){return Math.max(2,(int)Math.round(20*(air?airDashSeconds:groundDashSeconds)));}
    public double dashMeters(boolean air){return air?airDashMeters:groundDashMeters;}
    /** A front-loaded velocity schedule whose discrete area equals the source distance, before game collisions and drag. */
    public double dashStep(int age,boolean air,double scale){
        int n=dashTicks(air);if(age<0||age>=n)return 0;
        return dashMeters(air)/n*scale*(1.24-.48*age/(n-1.0));
    }
    /** Factor for vanilla GENERIC_MOVEMENT_SPEED, compensating vanilla's independent 30% sprint modifier. */
    public double walkMultiplier(boolean vanillaSprint,boolean outOfCombat,double itemMoveMult,double itemSprintMult,boolean hitSlow){
        double acquired=walkMps*itemMoveMult+(outOfCombat?sprintBonusMps*(1+itemSprintMult):0);
        double target=walkMps+(hitSlow&&acquired>0?acquired*.80:acquired);
        return Math.max(.22,Math.min(3.2,target/(4.317*(vanillaSprint?1.3:1.0))));
    }
}
