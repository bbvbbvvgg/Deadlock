package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface MovementService {
    boolean isSliding(LivingEntity actor);
    default boolean dash(LivingEntity actor){return false;}
}
