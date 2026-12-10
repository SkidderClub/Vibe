package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void vibe$noBob(CameraRenderState camera, PoseStack pose, CallbackInfo callback) {
        if (VibeFabric.MODULES.noBob.active()) callback.cancel();
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void vibe$noHurt(CameraRenderState camera, PoseStack pose, CallbackInfo callback) {
        if (VibeFabric.MODULES.noHurtCam.active()) callback.cancel();
    }
}
