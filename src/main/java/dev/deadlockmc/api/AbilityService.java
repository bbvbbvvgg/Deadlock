package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface AbilityService {
    boolean cast(LivingEntity caster,int slot);
    default boolean ready(LivingEntity caster,int slot){return true;}
    default boolean resetCooldowns(LivingEntity caster,int slot){return false;}
    default boolean upgrade(LivingEntity caster,int slot){return false;}
}
