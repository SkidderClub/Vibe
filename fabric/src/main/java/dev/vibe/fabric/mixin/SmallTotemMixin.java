package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.player.ItemActivation;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Vanilla only plays this animation for totems. */
@Mixin(ScreenEffectRenderer.class)
abstract class SmallTotemMixin {
    @ModifyVariable(method = "renderItemActivationAnimation", at = @At("STORE"), ordinal = 1)
    private float vibe$totemProgress(float original, PlayerRenderState player, PoseStack pose, float partial, SubmitNodeCollector collector) {
        return VibeFabric.MODULES.visuals.totems.progress(player.itemActivation.ticks, partial);
    }

    @WrapOperation(method = "renderItemActivationAnimation", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private void vibe$totemSize(PoseStack pose, float x, float y, float z, Operation<Void> original) {
        float scale = VibeFabric.MODULES.visuals.totems.scale();
        original.call(pose, x * scale, y * scale, z * scale);
    }

    @Mixin(ItemActivation.class)
    abstract static class Length {
        @ModifyExpressionValue(method = "activate", at = @At(value = "CONSTANT", args = "intValue=40"))
        private int vibe$totemTicks(int original) { return VibeFabric.MODULES.visuals.totems.start(); }
    }
}
