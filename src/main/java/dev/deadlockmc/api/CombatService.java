package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface CombatService {
    boolean fire(LivingEntity shooter);
    default boolean reload(LivingEntity shooter){return false;}
    default boolean melee(LivingEntity shooter,boolean heavy){return false;}
    default boolean parry(LivingEntity actor){return false;}
}
