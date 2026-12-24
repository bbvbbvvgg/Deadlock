package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
public interface ItemHitHooks {
    default float beforeDamage(LivingEntity source,LivingEntity target,DamageService.Kind kind,float hp,boolean headshot){return hp;}
    void afterDamage(LivingEntity source,LivingEntity target,DamageService.Kind kind,float actualHpLost,boolean headshot);
}
