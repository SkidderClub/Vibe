package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ContainerScale;
import dev.vibe.fabric.screen.GuiParticleOverlay;
import dev.vibe.fabric.screen.WaifuOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Screen.class)
abstract class ScreenOverlaysMixin {
    @org.spongepowered.asm.mixin.injection.Inject(method = {"extractTransparentBackground", "extractBlurredBackground",
            "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V"}, at = @At("HEAD"), cancellable = true)
    private void vibe$menuBackdrop(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (dev.vibe.fabric.module.QualityOfLife.hideBackground((Screen)(Object)this)) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void vibe$themedPanorama(GuiGraphicsExtractor graphics, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (dev.vibe.fabric.screen.MenuForms.themed((Screen)(Object)this) && dev.vibe.fabric.screen.MenuForms.backdrop(graphics)) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "extractPanorama", at = @At("RETURN"))
    private void vibe$panoramaSnow(GuiGraphicsExtractor graphics, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        dev.vibe.fabric.screen.MenuForms.snow(graphics);
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void vibe$sharpBackdrop(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (dev.vibe.fabric.screen.MenuForms.themed((Screen)(Object)this)) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At("HEAD"), cancellable = true)
    private void vibe$backdropShade(GuiGraphicsExtractor graphics, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (dev.vibe.fabric.screen.MenuForms.shade(graphics, (Screen)(Object)this)) ci.cancel();
    }

    @WrapOperation(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void vibe$screenOverlays(Screen screen, GuiGraphicsExtractor graphics, Operation<Void> draw) {
        boolean behind = GuiParticleOverlay.behindControls(screen);
        if (behind) GuiParticleOverlay.extract(screen, graphics, true);
        ContainerScale.extract(graphics, ContainerScale.current(screen), () -> dev.vibe.fabric.screen.Wii.lettering(screen, () -> {
            dev.vibe.fabric.screen.VoiceMenus.setupPanel(graphics, screen);
            if (dev.vibe.fabric.screen.MenuForms.message(graphics, screen)) return;
            dev.vibe.fabric.screen.MenuForms.panel(graphics, screen);
            draw.call(screen, graphics);
        }));
        if (!behind && VibeFabric.MODULES.guiParticles.module.active()) GuiParticleOverlay.extract(screen, graphics, false);
        WaifuOverlay.extract(screen, graphics);
        var client = net.minecraft.client.Minecraft.getInstance();
        VibeFabric.HUD.drawChestProgress(graphics, client);
        VibeFabric.HUD.drawOverScreen(graphics, client);
    }
}
