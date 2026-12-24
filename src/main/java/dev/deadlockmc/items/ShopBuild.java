package dev.deadlockmc.items;

import java.util.*;
import java.util.function.IntPredicate;
import static dev.deadlockmc.items.Catalog.Item;

/** One actor, one round. Server-thread transactions; costs/eligible components never accepted from client. */
public final class ShopBuild {
    public static final int BASE=9, FLEX=3, ACTIVES=4;
    public record Held(String id,int refund){}
    public record Quote(boolean allowed,int cost,List<String> consumed,String why){
        static Quote no(String why){return new Quote(false,0,List.of(),why);}
    }
    private final Catalog catalog;
    final EggProgress egg=new EggProgress();
    private final LinkedHashMap<String,Integer> owned=new LinkedHashMap<>();
    private final Map<String,Long> cooldown=new HashMap<>();
    private final Map<String,Double> stats=new HashMap<>();
    public ShopBuild(Catalog catalog){this.catalog=catalog;}
    public List<String> ids(){return List.copyOf(owned.keySet());}
    public List<Held> held(){return owned.entrySet().stream().map(e->new Held(e.getKey(),e.getValue())).toList();}
    public int refund(String id){return owned.getOrDefault(id,0);}
    public Map<String,Long> timers(){return Map.copyOf(cooldown);}
    public boolean owns(String id){return owned.containsKey(id);}
    public long remaining(String id,long tick){return Math.max(0,cooldown.getOrDefault(id,0L)-tick);}
    public void cooldown(String id,long until){if(catalog.find(id)!=null)cooldown.put(id,until);}
    public List<String> actives(){return ids().stream().filter(k->catalog.find(k).active()).toList();}
    public static int slots(int walkers){return BASE+Math.max(0,Math.min(FLEX,walkers));}
    public double stat(String key){return stats.getOrDefault(key,0d)+egg.value(key);}
    public int invested(Catalog.Category c){return owned.keySet().stream().map(catalog::find).filter(i->i.category()==c).mapToInt(Item::cost).sum();}
    public void closeVisit(){owned.replaceAll((id,old)->catalog.find(id).cost()/2);}
    private void collect(Item i,Set<String> consume){for(String child:i.components()) {if(owned.containsKey(child))consume.add(child);else collect(catalog.find(child),consume);}}
    public Quote quote(String requested,int flex,int balance,boolean near){
        Item i=catalog.find(requested);if(i==null)return Quote.no("unknown item");if(!near)return Quote.no("visit a shop");if(owns(i.id()))return Quote.no("already owned");
        Set<String> used=new LinkedHashSet<>();collect(i,used);
        if(owned.size()-used.size()+1>slots(flex))return Quote.no("inventory full");
        if(i.active()&&actives().stream().filter(s->!used.contains(s)).count()>=ACTIVES)return Quote.no("four active slots full");
        int cost=Math.max(0,i.cost()-used.stream().map(catalog::find).mapToInt(Item::cost).sum());
        return new Quote(balance>=cost,cost,List.copyOf(used),balance>=cost?"":"not enough souls");
    }
    public Quote buy(String requested,int flex,int balance,boolean near,IntPredicate debit){
        Quote q=quote(requested,flex,balance,near);if(!q.allowed)return q;
        Item i=catalog.find(requested);
        if(q.cost>0&&!debit.test(q.cost))return Quote.no("wallet changed");
        // Old components cannot launder their discounted resale price through an instant upgrade/undo.
        int refundable=q.cost; long cd=cooldown.getOrDefault(i.id(),0L);
        for(String child:q.consumed){refundable+=owned.remove(child);cd=Math.max(cd,cooldown.getOrDefault(child,0L));}
        if(i.id().equals(EggProgress.ID))egg.start();owned.put(i.id(),Math.min(i.cost(),refundable));if(cd>0)cooldown.put(i.id(),cd);refresh();return q;
    }
    public int sell(String requested,boolean near){Item i=catalog.find(requested);if(i==null||!near||!owns(i.id()))return -1;int value=owned.remove(i.id());if(i.id().equals(EggProgress.ID))egg.discard();refresh();return value;}
    int hatch(long clock,java.util.function.IntUnaryOperator random){if(!owns(EggProgress.ID)||!egg.owned)return 0;
        int out=egg.hatch(clock,random);owned.remove(EggProgress.ID);refresh();return out;}
    public void restore(List<Held> entries,Map<String,Long> deadlines){owned.clear();cooldown.clear();for(Held h:entries){
        Item i=catalog.find(h.id);if(i==null||owns(i.id())||owned.size()>=BASE+FLEX||(i.active()&&actives().size()>=ACTIVES))continue;
        owned.put(i.id(),Math.max(i.cost()/2,Math.min(i.cost(),h.refund)));
    } if(owns(EggProgress.ID))egg.start();else egg.discard();deadlines.forEach((s,t)->{if(t!=null&&t>0&&catalog.find(s)!=null)cooldown.put(s,t);});refresh();}
    private void refresh(){stats.clear();for(String id:owned.keySet())ItemStats.contribute(stats,catalog.find(id));
        for(Catalog.Category c:Catalog.Category.values())ItemStats.invest(stats,c,invested(c));}
}
