package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.vibe.fabric.render.ShaderEsp;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChestRenderer.class)
abstract class ChestOutlineMixin {
    @ModifyArg(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/ChestRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;IIILnet/minecraft/client/resources/model/sprite/SpriteId;Lnet/minecraft/client/resources/model/sprite/SpriteGetter;I)V"),
            index = 8)
    private int vibe$chestOutline(int original, @Local(argsOnly = true) ChestRenderState state) {
        if (state.blockPos == null) return original;
        int mask = ShaderEsp.chestMask(state.blockPos);
        return mask == 0 ? original : mask;
    }
}
