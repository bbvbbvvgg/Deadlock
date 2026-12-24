package dev.deadlockmc.api;
public final class ClientState {
    private ClientState(){}
    public record Snapshot(boolean active,boolean participating,int team,String hero,int souls,int level,int abilityPoints,long elapsedTicks) {}
    private static volatile Snapshot snapshot=new Snapshot(false,false,-1,"abrams",0,1,0,0);
    public static Snapshot get(){return snapshot;}
    public static void update(Snapshot state){snapshot=state;}
    public static void reset(){snapshot=new Snapshot(false,false,-1,"abrams",0,1,0,0);}
}
