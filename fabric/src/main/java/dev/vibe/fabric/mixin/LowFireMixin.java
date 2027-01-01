package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ScreenEffectRenderer.class)
abstract class LowFireMixin {
    /** From the normal height down to where the flames leave the screen. */
    private static final float VIBE$DROP = .4F;

    @WrapOperation(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;submitFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V"))
    private void vibe$lowerFire(PoseStack pose, SubmitNodeCollector collector, TextureAtlasSprite sprite, Operation<Void> draw) {
        var visuals = VibeFabric.MODULES.visuals;
        int height = visuals.lowFire.active() ? visuals.fireHeight.number() : 100;
        if (height == 0) return;
        pose.pushPose();
        pose.translate(0, -VIBE$DROP * (100 - height) / 100, 0);
        draw.call(pose, collector, sprite);
        pose.popPose();
    }
}
