package dev.deadlockmc.items;

import java.util.*;
import java.util.function.IntUnaryOperator;

/** One egg at a time; grows only during live, non-downed game time. Rewards persist for the round. */
final class EggProgress {
    static final String ID="upgrade_goose_egg";
    static final String[] KEYS={"fire_rate_mult","magazine_mult","cooldown_reduction","weapon_damage_mult","max_health","spirit_power","bullet_resist","spirit_resist","move_speed_mult","ability_range_mult"};
    static final double[][] REWARD={{.015,.02,.025},{.03,.05,.07},{.005,.0075,.01},{.03,.04,.06},{15/40d,20/40d,30/40d},{2,3,4},{.005,.01,.015},{.005,.01,.015},{.1/7,.2/7,.4/7},{.005,.0075,.01}};
    static final int[] TICKETS={2,2,2,2,4,2,2,2,1,1};
    final int[] deck=new int[KEYS.length];final double[] permanent=new double[KEYS.length];
    long generation;int aliveTicks;boolean owned;
    void start(){owned=true;aliveTicks=0;generation++;}
    void discard(){owned=false;aliveTicks=0;generation++;}
    void advance(int count){if(owned&&count>0)aliveTicks=(int)Math.min(20L*60*60*24,aliveTicks+(long)count);}
    int price(){return owned?400+aliveTicks/15:0;} // 80 souls per 1200 ticks
    int count(){return owned?aliveTicks/1200:0;}
    double value(String key){for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(key))return permanent[i];return 0;}
    int hatch(long matchTick,IntUnaryOperator random){
        if(!owned)return 0;int payout=price(),count=count(),level=matchTick>=36000?2:matchTick>=12000?1:0;
        for(int n=0;n<count;n++){int total=Arrays.stream(deck).sum();if(total==0){System.arraycopy(TICKETS,0,deck,0,deck.length);total=20;}
            int k=random.applyAsInt(total),j=0;while(j<deck.length-1&&k>=deck[j])k-=deck[j++];deck[j]--;permanent[j]+=REWARD[j][level];}
        discard();return payout;}
}
