package dev.deadlockmc.world;

import java.util.ArrayList;
import java.util.List;

/** Hand-authored gameplay topology in block units, not imported game geometry. */
public final class CityLayout {
    private CityLayout() {}
    public static final int FLOOR=80, W=79,D=107;
    public record Point(int x,int y,int z) {
        public double distance2(double X,double Y,double Z) {return (X-x-.5)*(X-x-.5)+(Y-y)*(Y-y)+(Z-z-.5)*(Z-z-.5);}
        public Point up(int dy){return new Point(x,y+dy,z);}
    }
    public record Place(String name, Point p) {}
    public enum Lane{
        YORK(-1,"York","yellow"), BROADWAY(0,"Broadway","blue"), GREENWICH(1,"Greenwich","green");
        public final int sign; public final String label,color;
        Lane(int sign,String label,String color){this.sign=sign;this.label=label;this.color=color;}
        public int x(int z){int a=Math.abs(z);return sign*(a<=54?47:a<=78?47-(a-54)*15/24:Math.max(3,32-(a-78)*29/18));}
        public Point ground(int z){return new Point(x(z),FLOOR+1,z);}
        public List<Point> rail(){var pts=new ArrayList<Point>();for(int z:new int[]{-96,-78,-54,-27,0,27,54,78,96})pts.add(ground(z).up(8));return List.copyOf(pts);}
    }
    public static Point base(int team){return new Point(0,FLOOR+1,team==0?-100:100);}
    public static Point stand(Lane lane,int team,int zabs,int off){int z=(team==0?-1:1)*zabs;return new Point(lane.x(z)+off,FLOOR+1,z);}
    public static final List<Place> SHOPS=List.of(
        new Place("hidden king west fountain",new Point(9,81,-98)),new Place("archmother east fountain",new Point(-9,81,98)),
        new Place("york curiosity",new Point(-55,81,-26)),new Place("york curiosity",new Point(-55,81,26)),
        new Place("broadway curiosity",new Point(8,81,-26)),new Place("broadway curiosity",new Point(8,81,26)),
        new Place("greenwich curiosity",new Point(55,81,-26)),new Place("greenwich curiosity",new Point(55,81,26)));
    public static final List<Place> CAMPS=List.of(new Place("gutter ghouls",new Point(-65,81,-42)),
        new Place("barrel mimics",new Point(-69,81,41)),new Place("specimens",new Point(18,81,-43)),
        new Place("past dues",new Point(67,81,-41)),new Place("crabbage pots",new Point(64,81,37)),
        new Place("theater ushers",new Point(25,81,39)),new Place("chinatown haunts",new Point(-24,81,-43)),
        new Place("haunted lot",new Point(-25,81,42)));
    public static final List<Point> PORTALS=List.of(new Point(-65,81,-63),new Point(66,81,63),new Point(65,81,-63),new Point(-66,81,63));
    public static final Point MID=new Point(0,70,0), URN_WEST=new Point(-61,81,0), URN_EAST=new Point(62,81,0);
    public static final Point BELL=new Point(-27,96,-22),PLAZA=new Point(26,75,-22);
    public static boolean inside(int x,int z){return Math.abs(x)<=W&&Math.abs(z)<=D;}
}
