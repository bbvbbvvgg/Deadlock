package dev.deadlockmc.items;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class ProcTrackerTest {
 final ProcTracker t=new ProcTracker();
 final UUID a=UUID.randomUUID(),b=UUID.randomUUID(),v=UUID.randomUUID();
 final ProcTracker.Pair p=new ProcTracker.Pair(a,v),q=new ProcTracker.Pair(b,v);
 @Test void separatedExposureBreakpointsAndExpiry(){t.expose(p,5,12,14,240);t.expose(p,6,12,14,240);assertEquals(1,t.exposure(p,8));assertEquals(0,t.exposure(q,8));
    t.expose(p,19,12,14,240);assertEquals(2,t.exposure(p,21));assertEquals(0,t.exposure(p,259));}
 @Test void independentRollingSpiritDamageAndTargetImmunity(){assertFalse(t.burn(p,5,4,12.5,100,400));assertFalse(t.burn(q,6,10,12.5,100,400));
    assertFalse(t.burn(p,104,4,12.5,100,400));assertFalse(t.burn(p,105,4,12.5,100,400));assertTrue(t.burn(p,106,5,12.5,100,400));
    assertFalse(t.burn(p,505,99,12.5,100,400));assertTrue(t.burn(p,506,13,12.5,100,400));assertTrue(t.burn(q,51,3,12.5,100,400));}
 @Test void reapOnceOnlyForUnexpiredSource(){t.bane(p,1,160);t.bane(q,65,160);assertEquals(java.util.Set.of(b),t.reap(v,162));assertTrue(t.reap(v,163).isEmpty());}
}
