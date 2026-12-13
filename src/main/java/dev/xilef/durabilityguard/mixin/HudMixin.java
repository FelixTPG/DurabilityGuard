package dev.xilef.durabilityguard.mixin;

import dev.xilef.durabilityguard.WarningVignette;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {
    /** At HEAD because vanilla skips its own vignette when the video setting is off. */
    @Inject(method = "extractCameraOverlays", at = @At("HEAD"))
    private void durabilityguard$extractWarning(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        WarningVignette.extract(graphics, deltaTracker);
    }
}
