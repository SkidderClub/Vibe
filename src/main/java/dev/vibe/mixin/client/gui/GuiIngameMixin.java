package dev.vibe.mixin.client.gui;

import dev.vibe.hud.HudManager;
import dev.vibe.module.impl.client.ChatterModule;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: {@code ChatterTitleTransformer} and the vanilla half of {@code HotbarOverlayTransformer}.
 */
@Mixin(GuiIngame.class)
public abstract class GuiIngameMixin {

    /** Observes the applied title/subtitle on the render thread, after vanilla's packet thread check. */
    @Inject(method = "displayTitle", at = @At("HEAD"))
    private void vibe$observeTitle(String title, String subtitle, int fadeIn, int stay, int fadeOut,
            CallbackInfo ci) {
        ChatterModule.titleHook(title, subtitle);
    }

    /** The replacement hotbar draws its own caption, so vanilla's copy is suppressed. */
    @Inject(method = "renderSelectedItem", at = @At("HEAD"), cancellable = true)
    private void vibe$skipVanillaCaption(ScaledResolution resolution, CallbackInfo ci) {
        if (HudManager.replacesHotbar()) ci.cancel();
    }
}
