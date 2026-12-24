package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
/** Additive modifiers. _mult, _resist, cooldown_reduction, lifesteal are fractions: +0.20 means +20%.
 * max_health, spirit_power, stamina, magazine_flat etc. are flat additions. */
public interface StatsProvider {
    double value(LivingEntity entity,String key);
    static double get(LivingEntity entity,String key){return Services.find(StatsProvider.class).map(s->s.value(entity,key)).orElse(0.0);}
}
