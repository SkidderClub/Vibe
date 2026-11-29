package dev.vibe.mixin.client.renderer.entity.layers;

import dev.vibe.module.impl.meme.BigbrainModule;
import dev.vibe.ui.render.CustomModelRenderer;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.layers.LayerCape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the LayerCape half of {@code BigbrainTransformer} and of {@code CustomModelTransformer}.
 */
@Mixin(LayerCape.class)
public abstract class LayerCapeMixin {

    @Inject(method = "doRenderLayer", at = @At("HEAD"), cancellable = true)
    private void vibe$hideCape(AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale,
            CallbackInfo ci) {
        if (CustomModelRenderer.hidesCape(player)) ci.cancel();
    }

    /** The cape matrix starts right after vanilla opens it, so the scale hook belongs here. */
    @Inject(
            method = "doRenderLayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GlStateManager;pushMatrix()V",
                    shift = At.Shift.AFTER))
    private void vibe$beginCape(AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale,
            CallbackInfo ci) {
        BigbrainModule.beginCape(player);
    }
}
