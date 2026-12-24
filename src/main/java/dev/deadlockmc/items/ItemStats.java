package dev.deadlockmc.items;

import java.util.*;
import static java.util.Map.entry;
import static dev.deadlockmc.items.Catalog.Category;
import static dev.deadlockmc.items.Catalog.Item;

final class ItemStats {
    private record Rule(String id,double scale) {}
    private static Rule pct(String key){return new Rule(key,0.01);}
    private static Rule flat(String key){return new Rule(key,1);}
    private static final Map<String,Rule> RULES=Map.ofEntries(
        entry("BaseAttackDamagePercent",pct("weapon_damage_mult")),entry("BonusFireRate",pct("fire_rate_mult")),
        entry("BonusClipSizePercent",pct("magazine_mult")),entry("TechResist",pct("spirit_resist")),entry("BulletResist",pct("bullet_resist")),
        entry("BonusMeleeDamagePercent",pct("melee_damage_mult")),entry("MeleeResistPercent",pct("melee_resist")),
        entry("TechPower",flat("spirit_power")),entry("SpiritPower",flat("spirit_power")),entry("SpiritPowerInnate",flat("spirit_power")),
        entry("BonusHealth",new Rule("max_health",1.0/40)),entry("OutOfCombatHealthRegen",new Rule("ooc_regen",1.0/40)),entry("BonusHealthRegen",new Rule("health_regen",1.0/40)),
        entry("BonusSprintSpeed",new Rule("sprint_speed_mult",1.0/7)),entry("BonusMoveSpeed",new Rule("move_speed_mult",1.0/7)),
        entry("Stamina",flat("stamina")),entry("StaminaCooldownReduction",pct("stamina_regen_mult")),entry("CooldownReduction",pct("cooldown_reduction")),
        entry("BulletLifestealPercent",pct("bullet_lifesteal")),entry("AbilityLifestealPercentHero",pct("spirit_lifesteal")),entry("AbilityLifestealPercentHeroPassive",pct("spirit_lifesteal")),
        entry("BonusBulletSpeedPercent",pct("bullet_speed_mult")),entry("BonusAttackRangePercent",pct("weapon_range_mult")),
        entry("TechRangeMultiplier",pct("ability_range_mult")),entry("BonusAbilityDurationPercent",pct("ability_duration_mult")),
        entry("StatusResistancePercent",pct("status_resist")),entry("InnateStatusResistancePercent",pct("status_resist")),
        entry("BonusAbilityCharges",flat("ability_charges")),entry("SlideScale",pct("slide_mult")),entry("BonusBaseHealth",pct("max_health_mult")),
        entry("MaxHealthLossPercent",pct("max_health_mult")),entry("TechPowerPercent",pct("spirit_power_mult")),
        entry("NonPlayerBonusWeaponPower",pct("npc_damage_mult")),entry("BonusSpiritForChargedAbilities",flat("charged_spirit")),
        entry("MeleeDistanceScale",pct("melee_range_mult")),entry("ParryCooldownReduction",pct("parry_cd_reduction")),entry("HealAmpCastPercent",pct("heal_amp")),
        entry("SlowResistancePercent",pct("slow_resist")),entry("UltimateCooldownReduction",pct("ult_cd_reduction")));
    static void contribute(Map<String,Double> map, Item item){
        item.innate().forEach((k,v)->{Rule r=RULES.get(k);if(r!=null)map.merge(r.id,v*r.scale,Double::sum);});
    }
    static String unit(String source){Rule r=RULES.get(source);if(r==null)return "";return r.scale==0.01?"%":"";}
    private static final int[] COST={800,1600,2400,3200,4800,6400,8000,11200,16000,22400,28800};
    private static final int[] WEAPON={9,12,15,18,46,54,62,74,86,100,115},SPIRIT={7,11,15,19,38,45,52,59,66,75,100},VITAL={9,12,15,20,38,42,46,50,54,60,66};
    static void invest(Map<String,Double> map,Category cat,int value){
        int step=-1;for(int i=0;i<COST.length&&COST[i]<=value;i++)step=i;if(step<0)return;
        switch(cat){case WEAPON->map.merge("weapon_damage_mult",WEAPON[step]/100d,Double::sum);case SPIRIT->map.merge("spirit_power",(double)SPIRIT[step],Double::sum);case VITALITY->map.merge("max_health_mult",VITAL[step]/100d,Double::sum);}
    }
    private ItemStats(){}
}
