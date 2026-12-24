package dev.deadlockmc.world;

import java.util.*;
import static dev.deadlockmc.world.CityLayout.*;

/** Objective graph and finite-state patron transition. Actual HP comes from living entities. */
public final class Siege {
    public enum Kind { GUARDIAN,WALKER,BASE_GUARDIAN,SHRINE,PATRON,WEAKENED }
    public record Objective(int team, Lane lane, Kind kind, int side,Point pos) {
        public String key(){return team+":"+lane+":"+kind+":"+side;}
    }
    private final List<Objective> list=new ArrayList<>();
    private final Set<String> destroyed=new HashSet<>();
    private int winner=-1;
    public Siege(){
        for(int t=0;t<2;t++){
            for(Lane l:Lane.values()){
                add(t,l,Kind.GUARDIAN,0,32,0);add(t,l,Kind.WALKER,0,55,0);
                add(t,l,Kind.BASE_GUARDIAN,-1,76,-2);add(t,l,Kind.BASE_GUARDIAN,1,76,2);
            }
            add(t,Lane.YORK,Kind.SHRINE,-1,88,-2);add(t,Lane.GREENWICH,Kind.SHRINE,1,88,2);
            add(t,Lane.BROADWAY,Kind.PATRON,0,94,0);add(t,Lane.BROADWAY,Kind.WEAKENED,0,94,0);
        }
    }
    private void add(int t,Lane l,Kind k,int s,int z,int x){list.add(new Objective(t,l,k,s,stand(l,t,z,x)));}
    public List<Objective> objectives(){return Collections.unmodifiableList(list);}
    public boolean dead(Objective o){return destroyed.contains(o.key());}
    private long deadCount(int team,Kind k,Lane lane){return list.stream().filter(o->o.team==team&&o.kind==k&&(lane==null||o.lane==lane)&&dead(o)).count();}
    public int walkersFallen(int team){return (int)deadCount(team,Kind.WALKER,null);}
    public boolean vulnerable(Objective o){
        if(winner>=0||dead(o))return false;
        return switch(o.kind){
            case GUARDIAN->true;
            case WALKER->deadCount(o.team,Kind.GUARDIAN,o.lane)>0;
            case BASE_GUARDIAN->deadCount(o.team,Kind.WALKER,o.lane)>0;
            case SHRINE->Arrays.stream(Lane.values()).anyMatch(l->deadCount(o.team,Kind.BASE_GUARDIAN,l)==2);
            case PATRON->deadCount(o.team,Kind.SHRINE,null)==2;
            case WEAKENED->deadCount(o.team,Kind.PATRON,null)==1;
        };
    }
    public boolean destroy(Objective o){if(!vulnerable(o))return false;destroyed.add(o.key());if(o.kind==Kind.WEAKENED)winner=1-o.team;return true;}
    public int winner(){return winner;}
    public boolean supers(int team,Lane l){return deadCount(1-team,Kind.SHRINE,l)>0||(l==Lane.BROADWAY&&deadCount(1-team,Kind.SHRINE,null)>0);}
    public Set<String> snapshot(){return Set.copyOf(destroyed);}
    public void restore(Collection<String> ids){for(int n=0;n<6;n++)for(var o:list)if(ids.contains(o.key()))destroy(o);}
}
