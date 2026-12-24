package dev.deadlockmc.combat;

import java.util.Set;

/** Factual profile data in game units. A block ≈ one map metre; source HP do NOT equal Minecraft HP. */
public record Gun(String heroId, String alias, int sourceId, String name, boolean alt,
                  double damage, double roundsPerSecond, int clip, double reloadSec, double reloadDelaySec,
                  boolean shellLoad, double falloffStart, double falloffEnd, double minimumScale,
                  int pellets, int burst, double burstInterval, boolean oncePerTarget, boolean canCrit,
                  int cost, double speed, double light, double heavy, double damageGrowth,
                  double lightGrowth, double heavyGrowth, Set<String> styles, double gravity, double splash, double splashEdge,
                  double spinRps,double spinAccel,double spinDecay) {
    public static final double HP_SCALE = 40;
    static String key(String s) {
        if(s==null)return ""; StringBuilder out=new StringBuilder(s.length());
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='&')out.append("and");
            else if(c>='A'&&c<='Z')out.append((char)(c+32));else if((c>='a'&&c<='z')||(c>='0'&&c<='9'))out.append(c);}
        return out.toString();
    }
    public Gun {
        if (!(roundsPerSecond>0 && clip>0 && pellets>0 && burst>0 && cost>0 && Double.isFinite(damage)))
            throw new IllegalArgumentException("Invalid combat profile: " + name);
        styles = Set.copyOf(styles);
    }
    public double falloff(double distance) {
        double f=Math.max(0, Math.min(1,(distance-falloffStart)/Math.max(0.001,falloffEnd-falloffStart)));
        return 1-f*(1-minimumScale);
    }
    public double spread() {
        // Authored game-feel; not a claim about Valve's spread algorithm. Centre pellet guaranteed.
        return pellets>1 ? (styles.contains("CloseRange")?5.0:3.3) : (styles.contains("RapidFire")?0.65:0.18);
    }
    public boolean travelling(){return pellets==1 && !styles.contains("BeamWeapon") && (speed<140||splash>0||styles.contains("Projectile"));}
    public double headMultiplier() { return canCrit?1.65:1; }
    public int maxClip(double bonus, double flat) {
        return clamp((int)Math.round(clip*(1+safe(bonus,-.8,4))+safe(flat,-100,100)),1,512);
    }
    static int clamp(int x,int a,int b) { return Math.min(b,Math.max(a,x)); }
    static double safe(double x,double a,double b) { return Double.isFinite(x)?Math.max(a,Math.min(b,x)):0; }
}
