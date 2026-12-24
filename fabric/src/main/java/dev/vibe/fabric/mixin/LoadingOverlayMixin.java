package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.StartupScreen;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vibe's loading screen, with the original fade timing. */
@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private boolean fadeIn;
    @Shadow private float currentProgress;
    @Shadow private long fadeOutStart;

    @Shadow private float fadeOutAnim() { throw new AssertionError(); }
    @Shadow private float fadeInAnim() { throw new AssertionError(); }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vibe$loadingScreen(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!StartupScreen.available()) return;
        float fadeOut = fadeOutAnim(), opacity = 1;
        boolean revealing = fadeOut >= 1;
        if (revealing || fadeIn) {
            opacity = revealing ? 2 - Math.clamp(fadeOut, 1, 2) : Math.clamp(fadeInAnim(), 0, 1);
            opacity = opacity * opacity * (3 - 2 * opacity);
            var screen = minecraft.gui.screen();
            if (screen == null || opacity >= 1) minecraft.gui.hud.extractDeferredSubtitles();
            else if (revealing) graphics.extractWithoutMouse(() -> screen.extractRenderStateWithTooltipAndSubtitles(graphics));
            else screen.extractRenderStateWithTooltipAndSubtitles(graphics);
            graphics.nextStratum();
        } else {
            ARGB.setVector4fFromARGB32(minecraft.gameRenderer.gameRenderState().guiRenderState.clearColorOverride, 0xff080b10);
        }
        if (StartupScreen.draw(graphics, fadeOutStart > -1 ? 1 : currentProgress, opacity)) ci.cancel();
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void vibe$finished(DeltaTracker delta, CallbackInfo ci) {
        if (minecraft.gui.overlay() != (Object)this) StartupScreen.close();
    }
}
