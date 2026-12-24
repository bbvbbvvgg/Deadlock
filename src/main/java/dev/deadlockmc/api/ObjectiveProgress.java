package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface ObjectiveProgress {
    int destroyedEnemyWalkers(int team);
    default boolean atShop(LivingEntity actor,int team){return false;}
}
