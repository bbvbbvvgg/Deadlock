package dev.deadlockmc.combat;

/** GUI-unit bounds of the ammo panel, next to (not above) the health panel. */
public record AmmoHudLayout(int left,int top,int right,int bottom) {
    public static AmmoHudLayout fit(int w,int h){
        return new AmmoHudLayout(Math.max(2,w-100),h-33,w-3,h-11);
    }
}
