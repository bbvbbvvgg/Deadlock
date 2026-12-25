package dev.deadlockmc.platform;
import dev.deadlockmc.platform.client.HudLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class HudLayoutTest{
    @Test void fitShopAbilityAndAmmoZones(){
        for(int[] size:new int[][]{{320,240},{427,240},{854,480},{1280,720}}){
            int w=size[0],h=size[1];var l=HudLayout.fit(w,h);
            assertTrue(l.scoreX()>117);assertTrue(l.scoreX()+l.scoreW()<=w-3);
            assertTrue(l.hpY()>h-42);assertTrue(l.hpX()+l.hpW()<w-100);
            assertTrue(l.hpY()+28<h);
        }
    }
    @Test void visibleDamageScaleAndClampedBars(){
        assertEquals(785,HudLayout.scaledHealth(19.625f));assertEquals(200,HudLayout.scaledHealth(5));
        assertEquals(1,HudLayout.fill(.01f,20,100));assertEquals(100,HudLayout.fill(25,20,100));
        assertEquals(0,HudLayout.fill(Float.NaN,20,100));assertEquals(50,HudLayout.fill(10,20,100));
    }
}
