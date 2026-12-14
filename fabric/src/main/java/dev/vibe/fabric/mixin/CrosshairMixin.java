package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.render.VisualOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Hud.class)
abstract class CrosshairMixin {
    @org.spongepowered.asm.mixin.injection.Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vibe$droneHud(GuiGraphicsExtractor graphics, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var camera = dev.vibe.fabric.VibeFabric.CAMERA;
        if (!camera.flying()) return;
        camera.droneHud(graphics);
        if (dev.vibe.fabric.VibeFabric.MODULES.visuals.flight.hideHud.isEnabled()) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "extractCrosshair", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;attackIndicator()Lnet/minecraft/client/OptionInstance;"))
    private void vibe$replaceIndicator(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var options = dev.vibe.fabric.VibeFabric.MODULES.visuals;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (options.crosshair.active() && options.crosshairCooldown.on() && player != null && !player.isSpectator())
            ci.cancel();
    }

    @WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void vibe$crosshair(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite, int x, int y, int w, int h,
                                Operation<Void> draw) {
        if (!sprite.getPath().equals("hud/crosshair") || !VisualOverlay.crosshair(graphics))
            draw.call(graphics, pipeline, sprite, x, y, w, h);
    }
}
