package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.BigbrainModels;
import dev.vibe.features.BigbrainProportions;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

abstract class BigbrainRenderMixin {
    @Mixin(LivingEntityRenderer.class)
    abstract static class Body {
        @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
                at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", ordinal = 0, shift = At.Shift.AFTER))
        private void vibe$scaleBody(LivingEntityRenderState state, PoseStack poses, SubmitNodeCollector collector,
                                    CameraRenderState camera, CallbackInfo ci) {
            if (!VibeFabric.MODULES.bigbrain.active()) return;
            float scale = BigbrainModels.bodyScale(((LivingEntityRenderer<?, ?, ?>)(Object)this).getModel());
            poses.scale(scale, scale, scale);
        }
    }

    @Mixin(EnderDragonRenderer.class)
    abstract static class Dragon {
        @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EnderDragonRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
                at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
        private void vibe$scaleDragon(EnderDragonRenderState state, PoseStack poses, SubmitNodeCollector collector,
                                      CameraRenderState camera, CallbackInfo ci) {
            if (VibeFabric.MODULES.bigbrain.active())
                poses.scale(BigbrainProportions.BODY, BigbrainProportions.BODY, BigbrainProportions.BODY);
        }
    }

    @Mixin(ModelFeatureRenderer.class)
    abstract static class Heads {
        @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
        private void vibe$scaleHeads(Model<?> model, PoseStack poses, VertexConsumer vertices, int light, int overlay,
                                     int color, Operation<Void> draw, ModelFeatureRenderer.Submit<?> submit) {
            if (!VibeFabric.MODULES.bigbrain.active() || !(submit.state() instanceof LivingEntityRenderState
                    || submit.state() instanceof EnderDragonRenderState) || BigbrainModels.bodyScale(model) != BigbrainProportions.BODY) {
                draw.call(model, poses, vertices, light, overlay, color);
                return;
            }
            var heads = BigbrainModels.heads(model);
            float factor = BigbrainModels.HEAD_FACTOR;
            for (var part : heads) {
                part.xScale *= factor;
                part.yScale *= factor;
                part.zScale *= factor;
            }
            try { draw.call(model, poses, vertices, light, overlay, color); }
            finally {
                for (var part : heads) {
                    part.xScale /= factor;
                    part.yScale /= factor;
                    part.zScale /= factor;
                }
            }
        }
    }

    @Mixin(CustomHeadLayer.class)
    abstract static class Headwear {
        @WrapOperation(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HeadedModel;translateToHead(Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
        private void vibe$headItem(HeadedModel model, PoseStack poses, Operation<Void> translate) {
            translate.call(model, poses);
            if (VibeFabric.MODULES.bigbrain.active()) {
                float scale = BigbrainModels.HEAD_FACTOR;
                poses.scale(scale, scale, scale);
            }
        }
    }
}
