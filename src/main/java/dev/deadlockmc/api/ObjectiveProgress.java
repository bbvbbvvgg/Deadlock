package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface ObjectiveProgress {
    int destroyedEnemyWalkers(int team);
    /** Consume at most one round-scoped midboss revive credit for this hero on a valid death. */
    default boolean consumeRejuvenation(LivingEntity victim){return false;}
    default boolean atShop(LivingEntity actor,int team){return false;}
}
