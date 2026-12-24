package dev.deadlockmc.platform.client.mixin;
import dev.deadlockmc.platform.client.MatchHud;
import net.minecraft.client.gui.hud.SpectatorHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(SpectatorHud.class)
public abstract class KnockoutHudMixin {
    @Inject(method={"renderSpectatorMenu(Lnet/minecraft/client/gui/DrawContext;)V","render(Lnet/minecraft/client/gui/DrawContext;)V"},at=@At("HEAD"),cancellable=true)
    private void deadlockmc$hideSpectatorMenu(CallbackInfo ci){if(MatchHud.scoped())ci.cancel();}
}
