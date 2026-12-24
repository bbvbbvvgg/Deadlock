package dev.deadlockmc.platform.client.mixin;
import dev.deadlockmc.platform.client.MatchHud;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Narrow named injections; never cancel the composite render, debug, scoreboard or chat. */
@Mixin(InGameHud.class)
public abstract class MatchHudMixin {
    @Inject(method={"renderHotbar","renderStatusBars","renderExperienceBar","renderHeldItemTooltip","renderMountHealth","renderMountJumpBar"},at=@At("HEAD"),cancellable=true)
    private void deadlockmc$replaceSurvivalBars(CallbackInfo ci){if(MatchHud.scoped())ci.cancel();}
}
