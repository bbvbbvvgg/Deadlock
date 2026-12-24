package dev.deadlockmc.movement.client.mixin;

import dev.deadlockmc.movement.client.MovementClient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
abstract class ShoulderReticleMixin {
    @Inject(method="renderCrosshair",at=@At("HEAD"),cancellable=true)
    private void deadlockmc$useProjectedDot(DrawContext graphics,CallbackInfo callback){
        if(MovementClient.shoulderView())callback.cancel();
    }
}
