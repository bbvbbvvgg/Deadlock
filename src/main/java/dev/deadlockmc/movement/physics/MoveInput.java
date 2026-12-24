package dev.deadlockmc.movement.physics;

/** No client position, speed, stamina, hit results, or wall/rail coordinates cross the wire. */
public record MoveInput(int keys,int forward,int strafe) {
    public static final int DASH=1,JUMP=2,CROUCH=4,BOOST=8,GRAB=16,ALL=31;
    public static final MoveInput NONE=new MoveInput(0,0,0);
    public MoveInput { if(keys<0||keys>ALL||Math.abs((long)forward)>1||Math.abs((long)strafe)>1) throw new IllegalArgumentException("invalid movement input"); }
    public boolean held(int key){return (keys&key)!=0;}
}
