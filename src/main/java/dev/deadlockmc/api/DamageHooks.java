package dev.deadlockmc.api;
import net.minecraft.entity.LivingEntity;
/** Optional hero/passive hooks; amounts in Minecraft HP, never source-game HP. */
public interface DamageHooks {
    default float before(LivingEntity src,LivingEntity dst,float hp,DamageService.Kind kind){return hp;}
    default void after(LivingEntity src,LivingEntity dst,float dealt,DamageService.Kind kind){}
}
