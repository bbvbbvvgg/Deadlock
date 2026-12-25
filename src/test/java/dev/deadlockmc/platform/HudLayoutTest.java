package dev.deadlockmc.platform;
import dev.deadlockmc.platform.client.HudLayout;
import dev.deadlockmc.combat.AmmoHudLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class HudLayoutTest{
    @Test void fitShopAbilityAndAmmoZones(){
        for(int[] size:new int[][]{{256,160},{320,240},{427,240},{854,480},{1280,720}}){
            int w=size[0],h=size[1];var l=HudLayout.fit(w,h);
            assertTrue(l.scoreX()>117);assertTrue(l.scoreX()+l.scoreW()<=w-3);
            var ammo=AmmoHudLayout.fit(w,h);
            // Ability cards occupy H-62..H-42 in ClientHeroesModule regardless of width.
            assertTrue(l.hpY()>h-42);assertTrue(ammo.top()>h-42);
            assertEquals(l.hpY(),ammo.top());
            assertTrue(l.hpX()+l.hpW()<ammo.left());
            assertTrue(l.hpY()+28<h);
            assertTrue(ammo.bottom()<h);assertTrue(ammo.right()<w);assertTrue(ammo.left()<ammo.right());
            assertEquals(22,ammo.bottom()-ammo.top());
        }
    }
    @Test void visibleDamageScaleAndClampedBars(){
        assertEquals(785,HudLayout.scaledHealth(19.625f));assertEquals(200,HudLayout.scaledHealth(5));
        assertEquals(1,HudLayout.fill(.01f,20,100));assertEquals(100,HudLayout.fill(25,20,100));
        assertEquals(0,HudLayout.fill(Float.NaN,20,100));assertEquals(50,HudLayout.fill(10,20,100));
    }
}
