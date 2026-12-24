package dev.deadlockmc.movement.physics;

/** Bounded last-held state + one rising-edge bit per key. A press released between two server ticks still counts once. */
public final class IntentMailbox {
    public record Batch(MoveInput held,int pressed){}
    private MoveInput latest=MoveInput.NONE;private int pressed;private boolean dirty;
    public synchronized void offer(MoveInput next){
        pressed|=next.keys()&~latest.keys();latest=next;dirty=true;
    }
    public synchronized Batch drain(){
        if(!dirty)return null;var result=new Batch(latest,pressed);pressed=0;dirty=false;return result;
    }
    public synchronized void clear(){latest=MoveInput.NONE;pressed=0;dirty=false;}
}
