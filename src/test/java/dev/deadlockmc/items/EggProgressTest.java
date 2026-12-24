package dev.deadlockmc.items;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EggProgressTest {
 @Test void noFreeBuffFromStartingSouls(){var egg=new EggProgress();egg.advance(1200);egg.start();assertEquals(400,egg.price());assertEquals(400,egg.hatch(3000,n->0));assertEquals(0,egg.value("fire_rate_mult"));assertEquals(0,egg.hatch(4000,n->0));}
 @Test void hatchTimeControlsTierAndPermanentStatsSurviveRepurchase(){var egg=new EggProgress();egg.start();egg.advance(6000);assertEquals(5,egg.count());assertEquals(800,egg.hatch(12100,n->0));assertEquals(.04,egg.value("fire_rate_mult"),1e-8);
   egg.start();assertEquals(400,egg.price());assertEquals(.04,egg.value("fire_rate_mult"),1e-8);egg.advance(900);egg.discard();assertEquals(0,egg.price());}
 @Test void aSingleAuthoredBagHasDataWeights(){var egg=new EggProgress();egg.start();egg.advance(20*1200);egg.hatch(42000,n->0);
    for(int k=0;k<EggProgress.KEYS.length;k++)assertEquals(EggProgress.TICKETS[k]*EggProgress.REWARD[k][2],egg.value(EggProgress.KEYS[k]),1e-8);}
}
