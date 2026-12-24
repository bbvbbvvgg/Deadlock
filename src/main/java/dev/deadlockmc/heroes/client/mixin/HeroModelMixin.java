package dev.deadlockmc.heroes.client.mixin;
import dev.deadlockmc.heroes.client.HeroMesh;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LivingEntityRenderer.class)
abstract class HeroModelMixin {
 @Inject(method="render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",at=@At("HEAD"),cancellable=true)
 private void deadlockmc$draw(LivingEntity entity,float yaw,float tickDelta,MatrixStack matrices,VertexConsumerProvider vertices,int light,CallbackInfo ci){if(HeroMesh.draw(entity,tickDelta,matrices,vertices,light))ci.cancel();}
}
