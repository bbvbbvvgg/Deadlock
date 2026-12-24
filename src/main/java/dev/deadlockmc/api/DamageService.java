package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface DamageService {
    enum Kind { BULLET, MELEE, SPIRIT, OBJECTIVE }
    boolean damage(LivingEntity source,LivingEntity target,float raw,Kind kind);
}
