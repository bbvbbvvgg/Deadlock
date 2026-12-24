package dev.deadlockmc.combat;

/** Scalar rules in Minecraft HP; avoid nonfinite item modifiers leaking to game state. */
public final class DamageMath {
    private DamageMath() {}
    public static float scaled(double amount,double bonus,double resistance){
        if(!(amount>0)||!Double.isFinite(amount))return 0;
        return (float)Math.min(2048,amount*(1+Gun.safe(bonus,-.95,8))*(1-Gun.safe(resistance,-1,.88)));
    }
    /** Upper 22% of a humanoid hitbox; only eligible head-bearing actors receive the crit. */
    public static boolean head(double y,double minY,double height){return height>0 && y>=minY+height*.78 && y<=minY+height+.001;}
    public static final class Shield {
        private float hp,cap;private long lastHit=Long.MIN_VALUE/2;
        public float soak(float incoming,float max,long now){
            if(!Float.isFinite(max)||max<0)max=0;
            if(now-lastHit>=240)hp=max;
            else if(max!=cap)hp=Math.max(0,Math.min(max,hp+Math.max(0,max-cap)));
            cap=max;
            float absorbed=Math.min(Math.max(0,incoming),hp);hp-=absorbed;lastHit=now;return incoming-absorbed;
        }
        public float left(){return hp;}
    }
}
