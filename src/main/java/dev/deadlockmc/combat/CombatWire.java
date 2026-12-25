package dev.deadlockmc.combat;
import net.minecraft.util.Identifier;
/** Intent-only C2S: one byte, no target IDs, timings, ammo counts, camera coordinates or damage values. */
final class CombatWire {
    static final Identifier INTENT=new Identifier("deadlockmc","combat/intent");
    static final Identifier STATE=new Identifier("deadlockmc","combat/state");
    static final Identifier POSE=new Identifier("deadlockmc","combat/pose");
    static final Identifier TRAIL=new Identifier("deadlockmc","combat/trail");
    static final Identifier IMPACT=new Identifier("deadlockmc","combat/impact");
    static final int RELEASE=0, PRIMARY=1, ALT=2, RELOAD=3, PRESS_MELEE=4, RELEASE_MELEE=5, PARRY=6, CANCEL=7;
    private CombatWire(){}
}
