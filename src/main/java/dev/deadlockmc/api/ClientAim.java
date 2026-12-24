package dev.deadlockmc.api;
public final class ClientAim {
    private static volatile float x=.5f,y=.5f;
    private ClientAim(){}
    public static void set(float nx,float ny){x=clamp(nx);y=clamp(ny);}
    private static float clamp(float v){return Float.isFinite(v)?Math.max(0,Math.min(1,v)):.5f;}
    public static float x(){return x;} public static float y(){return y;}
    public static void reset(){set(.5f,.5f);}
}
