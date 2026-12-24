package dev.deadlockmc.items;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ShopBuildTest {
    final Catalog cat=Catalog.get();
    final ShopBuild build=new ShopBuild(cat);
    int wallet=99999;
    ShopBuild.Quote buy(String name){return build.buy(name,0,wallet,true,c->{wallet-=c;return true;});}
    @Test void catalogIsCompleteAndDevoidOfEventItems(){assertEquals(156,cat.all().size());assertEquals(44,cat.all().stream().filter(Catalog.Item::active).count());assertNull(cat.find("upgrade_snow_day"));for(var i:cat.all())assertEquals(800<<(i.tier()-1),i.cost());}
    @Test void purchaseIsAtomicAndServerPriced(){assertFalse(build.buy("rapid_rounds",0,wallet,false,c->{fail();return false;}).allowed());assertFalse(build.buy("rapid_rounds",0,799,true,c->{fail();return false;}).allowed());assertFalse(build.buy("rapid_rounds",0,800,true,c->false).allowed());assertTrue(build.ids().isEmpty());assertTrue(buy("RAPID ROUNDS").allowed());assertEquals(99199,wallet);assertFalse(buy("rapid_rounds").allowed());assertEquals(.09,build.stat("fire_rate_mult"),1e-8);}
    @Test void componentsAndInstantRefundDoNotMintSouls(){assertTrue(buy("extended magazine").allowed());build.closeVisit();int before=wallet;var q=buy("titanic magazine");assertEquals(800,q.cost());assertEquals(1,build.ids().size());assertEquals(1200,build.sell("titanic magazine",true));assertEquals(before-800,wallet);}
    @Test void transitiveComponentsAndMultipleRecipeInputs(){buy("extra spirit");assertEquals(5600,buy("boundless spirit").cost());assertEquals(1,build.ids().size());buy("bullet lifesteal");buy("spirit lifesteal");assertEquals(3200,buy("Leech").cost());assertEquals(2,build.ids().size());}
    @Test void shopVisitResaleAndDebits(){buy("extra health");assertEquals(800,build.refund("upgrade_health"));build.closeVisit();assertEquals(-1,build.sell("Extra Health",false));assertEquals(400,build.sell("Extra Health",true));assertEquals(-1,build.sell("Extra Health",true));}
    @Test void objectiveSlotsActiveCapsAndUpgradeAtFull(){for(String n:List.of("extended_magazine","rapid_rounds","extra_spirit","extra_health","extra_regen","extra_stamina","sprint_boots","mystic_burst","monster_rounds"))assertTrue(buy(n).allowed());assertFalse(buy("Healing Rite").allowed());assertTrue(buy("Titanic Magazine").allowed());assertTrue(build.buy("Healing Rite",1,wallet,true,x->true).allowed());assertEquals(12,ShopBuild.slots(200));assertEquals(9,ShopBuild.slots(-200));}
    @Test void cannotBuyFifthActiveBeforeOrAfterReload(){for(String s:List.of("Grit","Healing Rite","Cold Front","Rusted Barrel"))assertTrue(buy(s).allowed());assertFalse(buy("Warp Stone").allowed());ShopBuild clone=new ShopBuild(cat);clone.restore(build.held(),build.timers());assertEquals(build.actives(),clone.actives());}
    @Test void cooldownSurvivesSellAndComponentUpgrade(){buy("Cold Front");build.cooldown("upgrade_cold_front",320);build.sell("Cold Front",true);buy("Cold Front");assertEquals(120,build.remaining("upgrade_cold_front",200));buy("Arctic Blast");assertEquals(120,build.remaining("upgrade_arctic_blast",200));}
    @Test void vitalityAndInvestmentDependOnCurrentlyOwnedBuild(){buy("Extra Health");assertEquals(5.25,build.stat("max_health"));assertEquals(.09,build.stat("max_health_mult"),1e-8);build.sell("Extra Health",true);assertEquals(0,build.stat("max_health"));assertEquals(0,build.stat("max_health_mult"));}
}
