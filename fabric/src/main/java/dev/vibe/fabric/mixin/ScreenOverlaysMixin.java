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

    @WrapOperation(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void vibe$screenOverlays(Screen screen, GuiGraphicsExtractor graphics, Operation<Void> draw) {
        boolean behind = GuiParticleOverlay.behindControls(screen);
        if (behind) GuiParticleOverlay.extract(screen, graphics, true);
        ContainerScale.extract(graphics, ContainerScale.current(screen), () -> dev.vibe.fabric.screen.Wii.lettering(screen, () -> {
            dev.vibe.fabric.screen.VoiceMenus.setupPanel(graphics, screen);
            draw.call(screen, graphics);
        }));
        if (!behind && VibeFabric.MODULES.guiParticles.module.active()) GuiParticleOverlay.extract(screen, graphics, false);
        WaifuOverlay.extract(screen, graphics);
        VibeFabric.HUD.drawChestProgress(graphics, net.minecraft.client.Minecraft.getInstance());
    }
}
