package dev.vibe.mixin.client.forge;

import dev.vibe.core.startup.GhostStartup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the {@code SplashProgress$*.run} half of {@code BrandingTransformer}.
 *
 * <p>Forge owns the splash thread, its GL context and the display semaphore. The transformer used
 * to replace {@code glClear} and jump over Forge's own painting; drawing immediately before the
 * semaphore acquire reaches the same result without touching Forge's control flow - our frame is
 * painted last, so it covers the vanilla one. {@code renderForge} falls back to GL clear on any
 * failure, so a broken shader leaves Forge's screen intact.
 */
@Mixin(targets = "net.minecraftforge.fml.client.SplashProgress$3", remap = false)
public abstract class SplashProgressRunnableMixin {

    @Inject(
            method = "run",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/concurrent/Semaphore;acquireUninterruptibly()V",
                    shift = At.Shift.BEFORE))
    private void vibe$drawSplash(CallbackInfo ci) {
        GhostStartup.renderForge(0);
    }
}
