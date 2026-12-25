package dev.deadlockmc.combat.client.mixin;
import dev.deadlockmc.combat.client.FirstPersonProps;
import dev.deadlockmc.api.ClientState;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Client-only viewmodel, does not create items or alter the player's inventory. */
@Mixin(HeldItemRenderer.class)
abstract class FirstPersonCombatMixin {
    @Inject(method="renderFirstPersonItem",at=@At("HEAD"),cancellable=true)
    private void deadlockmc$held(AbstractClientPlayerEntity player,float delta,float pitch,Hand hand,float swing,
                                ItemStack stack,float equip,MatrixStack matrices,VertexConsumerProvider buffers,int light,CallbackInfo ci){
        var s=ClientState.get();
        if(!s.active()||!s.participating()||player.isSpectator()||!player.isAlive()||player.isInvisible())return;
        if(hand==Hand.MAIN_HAND)FirstPersonProps.draw(s.hero(),player,delta,matrices,buffers,light);
        ci.cancel();
    }
}
