package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.VisualModules;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderType.class)
abstract class GlintVisualMixin {
    @Shadow @Final private RenderPipeline nonOitPipeline;

    @WrapOperation(method = "writeDynamicTransforms", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice vibe$glintColor(DynamicGpuData uniforms, Matrix4f model, Matrix4f texture,
                                           Operation<GpuBufferSlice> draw) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.glint.active() || !nonOitPipeline.getLocation().getPath().contains("glint"))
            return draw.call(uniforms, model, texture);
        int color = VisualModules.tint(v.glintColor.value());
        float opacity = v.glintOpacity.number() / 100f;
        float gain = opacity * 1.65f / 255f;
        return uniforms.writeTransform(model, new Vector4f((color >>> 16 & 255) * gain, (color >>> 8 & 255) * gain,
                (color & 255) * gain, opacity), new Vector3f(), texture);
    }
}
