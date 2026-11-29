package dev.vibe.mixin.client.forge;

import dev.vibe.core.startup.GhostStartup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the {@code ProgressManager$ProgressBar.step} half of {@code BrandingTransformer}.
 *
 * <p>Drives the main-thread fallback used when Forge's threaded splash is unavailable: each
 * progress step repaints at most every 33 ms, so the loading screen still animates.
 */
@Mixin(targets = "net.minecraftforge.fml.common.ProgressManager$ProgressBar", remap = false)
public abstract class ProgressBarMixin {

    @Inject(method = "step(Ljava/lang/String;)V", at = @At("RETURN"))
    private void vibe$progressChanged(String message, CallbackInfo ci) {
        GhostStartup.progressChanged();
    }
}
