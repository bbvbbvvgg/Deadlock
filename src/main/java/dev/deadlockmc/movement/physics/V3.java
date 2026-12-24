package dev.deadlockmc.movement.physics;

/** Immutable simulation vector, in Minecraft blocks per server tick. */
public record V3(double x, double y, double z) {
    public static final V3 ZERO = new V3(0,0,0);
    public V3 { if (!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)) throw new IllegalArgumentException("nonfinite vector"); }
    public V3 add(V3 b) {return new V3(x+b.x,y+b.y,z+b.z);}
    public V3 sub(V3 b) {return new V3(x-b.x,y-b.y,z-b.z);}
    public V3 mul(double a) {return new V3(x*a,y*a,z*a);}
    public V3 withY(double value) {return new V3(x,value,z);}
    public V3 flat() {return withY(0);}
    public double dot(V3 b) {return x*b.x+y*b.y+z*b.z;}
    public double lengthSq() {return dot(this);}
    public double length() {return Math.sqrt(lengthSq());}
    public double horizontal() {return Math.hypot(x,z);}
    public V3 unit() {double n=length();return n<1e-8?ZERO:mul(1/n);}
    public static V3 wish(float yaw,int forward,int strafe) {
        double a=Math.toRadians(yaw);
        // Positive strafe = left in Minecraft.
        return new V3(-Math.sin(a)*Integer.signum(forward)+Math.cos(a)*Integer.signum(strafe),0,
            Math.cos(a)*Integer.signum(forward)+Math.sin(a)*Integer.signum(strafe)).unit();
    }
}
