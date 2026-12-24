import dev.deadlockmc.heroes.KitClock;
public class KitClockTest {
 static void ck(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){var c=new KitClock();ck(!c.ready(-1,0,1,1));ck(c.consume(0,0,2,100,10));ck(!c.ready(0,9,2,100));ck(c.consume(0,10,2,100,10));ck(!c.consume(0,11,2,100,10));ck(c.waitTicks(0,25,2,100)==75);ck(c.charges(0,100,2,100)==1);ck(c.charges(0,199,2,100)==1);ck(c.charges(0,200,2,100)==2);int[] costs={1,2,5};for(int cost:costs){ck(c.nextPrice(1)==cost);ck(c.promote(1));}ck(!c.promote(1));ck(c.consume(2,200,1,120,1));c.shorten(2,200,2);ck(!c.ready(2,259,1,120));ck(c.ready(2,260,1,120));System.out.println("kit clock: all checks passed");}
}
