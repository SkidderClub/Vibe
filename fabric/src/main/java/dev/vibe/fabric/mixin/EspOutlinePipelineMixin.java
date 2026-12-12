package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderPipelines.class)
abstract class EspOutlinePipelineMixin {
    @WrapOperation(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;withFragmentShader(Ljava/lang/String;)Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;"))
    private static RenderPipeline.Builder vibe$outlineFragment(RenderPipeline.Builder builder, String shader,
                                                               Operation<RenderPipeline.Builder> vanilla) {
        return "core/rendertype_outline".equals(shader)
                ? builder.withFragmentShader(Identifier.fromNamespaceAndPath("vibe", "core/esp_outline"))
                : vanilla.call(builder, shader);
    }
}
