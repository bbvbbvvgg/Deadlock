package dev.deadlockmc.items;

import java.util.*;

/** Server-tick based. Never lets one attacker claim another's stacks, burns or assists. */
final class ProcTracker {
    record Pair(UUID source,UUID victim){}
    record Exposure(int n,long expires,long next){}
    record Hit(long at,double amount){}
    private final Map<Pair,Exposure> exposures=new HashMap<>();
    private final Map<Pair,ArrayDeque<Hit>> windows=new HashMap<>();
    private final Map<Pair,Long> burnImmune=new HashMap<>(),healBaned=new HashMap<>();
    int exposure(Pair pair,long t){Exposure e=exposures.get(pair);return e!=null&&e.expires>t?e.n:0;}
    void expose(Pair pair,long t,int cap,int interval,int duration){Exposure e=exposures.get(pair);
        if(e!=null&&e.expires>t&&e.next>t)return;exposures.put(pair,new Exposure(Math.min(cap,exposure(pair,t)+1),t+duration,t+interval));}
    boolean burn(Pair pair,long t,double dealt,double threshold,int window,int immunity){
        if(!Double.isFinite(dealt)||dealt<=0||burnImmune.getOrDefault(pair,0L)>t)return false;
        ArrayDeque<Hit> q=windows.computeIfAbsent(pair,k->new ArrayDeque<>());while(!q.isEmpty()&&q.peekFirst().at<=t-window)q.removeFirst();
        if(!q.isEmpty()&&q.peekLast().at==t){dealt+=q.removeLast().amount;}q.addLast(new Hit(t,dealt));
        double sum=0;for(Hit h:q)sum+=h.amount;if(sum<threshold)return false;windows.remove(pair);burnImmune.put(pair,t+immunity);return true;}
    void bane(Pair p,long t,int duration){healBaned.put(p,t+duration);}
    Set<UUID> reap(UUID victim,long t){Set<UUID> out=new HashSet<>();healBaned.entrySet().removeIf(x->{if(!x.getKey().victim.equals(victim))return false;
        if(x.getValue()>t)out.add(x.getKey().source);return true;});return out;}
    void trim(long t){exposures.values().removeIf(x->x.expires<=t);windows.values().removeIf(q->q.isEmpty()||q.peekLast().at<=t-1200);
        burnImmune.values().removeIf(v->v<=t);healBaned.values().removeIf(v->v<=t);}
    void clear(){exposures.clear();windows.clear();burnImmune.clear();healBaned.clear();}
}
