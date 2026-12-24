package dev.deadlockmc.movement.physics;

import java.util.ArrayList;
import java.util.List;

/** Rail anchors refer to the cable itself; riders' feet hang below it. Distances are arc lengths. */
public final class ZipRail {
    public static final double HANG = 2.15;
    private final String id; private final int team; private final List<V3> points; private final double[] distances;
    public record Projection(double distance,V3 nearest,double errorSq) {}
    public ZipRail(String id,int team,List<V3> input) {
        if(id==null||id.isBlank()||id.length()>100||team < -1||team>1||input==null||input.size()<2||input.size()>512)
            throw new IllegalArgumentException("rail id, team or anchor count");
        this.id=id;this.team=team;
        ArrayList<V3> clean=new ArrayList<>();
        for(V3 p:input) if(clean.isEmpty()||clean.get(clean.size()-1).sub(p).lengthSq()>.0001) clean.add(p);
        if(clean.size()<2) throw new IllegalArgumentException("zero-length rail");
        points=List.copyOf(clean); distances=new double[points.size()];
        for(int i=1;i<points.size();i++) distances[i]=distances[i-1]+points.get(i).sub(points.get(i-1)).length();
    }
    public String id(){return id;} public int team(){return team;} public double length(){return distances[distances.length-1];}
    public boolean allows(int side){return team==-1||team==side;}
    public V3 at(double s) {
        s=Math.max(0,Math.min(length(),s));
        int i=segment(s);
        return points.get(i).add(points.get(i+1).sub(points.get(i)).mul((s-distances[i])/(distances[i+1]-distances[i])));
    }
    public V3 tangent(double s) {int i=segment(s);return points.get(i+1).sub(points.get(i)).unit();}
    private int segment(double s) {int i=java.util.Arrays.binarySearch(distances,s);return Math.max(0,Math.min(points.size()-2,i>=0?i:-i-2));}
    public Projection project(V3 p) {
        double best=Double.POSITIVE_INFINITY,s=0;V3 point=points.get(0);
        for(int i=0;i<points.size()-1;i++) {
            V3 a=points.get(i),v=points.get(i+1).sub(a);
            double t=Math.min(1,Math.max(0,p.sub(a).dot(v)/v.lengthSq()));
            V3 n=a.add(v.mul(t));double d=n.sub(p).lengthSq();
            if(d<best){best=d;s=distances[i]+t*(distances[i+1]-distances[i]);point=n;}
        }
        return new Projection(s,point,best);
    }
}
