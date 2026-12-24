package dev.deadlockmc.platform;

/** Snapshot 2026-12-24: observed required_gold and bonus-currency types shared by all 44 selectable release kits.
 * Thresholds are lifetime earnings above the starting wallet; spending and refunds never advance boons.
 * Source: https://assets.deadlock-api.com/v2/heroes (numeric data only). */
public final class MatchProgression {
    private MatchProgression(){}
    private static final int[] EARNED = {0,200,500,900,1400,2000,2600,3200,3900,4600,5300,6000,6800,7600,8400,9200,10100,11000,11900,12800,13800,14900,16100,17400,18900,20600,22500,24600,26900,29400,32100,35000,38100,41400,44900,48600};
    private static final int[] FREE_ABILITY_BOONS = {1,3,5,8};
    public static int level(int earned) {
        int idx=java.util.Arrays.binarySearch(EARNED,Math.max(0,earned));
        return idx>=0?idx+1:-idx-1;
    }
    public static int unlocksAtLevel(int level){
        int n=0;for(int boon:FREE_ABILITY_BOONS)if(level>=boon)n++;return n;
    }
    public static int totalAbilityPoints(int earned){int l=level(earned);return l-unlocksAtLevel(l);}
}
