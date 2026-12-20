package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.vibe.fabric.render.ShaderEsp;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ShulkerBoxRenderer.class)
abstract class ShulkerOutlineMixin {
    // Intercept the placed box only. Dropped boxes use ItemESP's entity mask.
    @ModifyArg(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/ShulkerBoxRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/ShulkerBoxRenderer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IILnet/minecraft/core/Direction;FLnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Lnet/minecraft/client/resources/model/sprite/SpriteId;I)V"),
            index = 8)
    private int vibe$shulkerOutline(int original, @Local(argsOnly = true) ShulkerBoxRenderState state) {
        int mask = state.blockPos == null ? 0 : ShaderEsp.chestMask(state.blockPos);
        return mask == 0 ? original : mask;
    }
}
