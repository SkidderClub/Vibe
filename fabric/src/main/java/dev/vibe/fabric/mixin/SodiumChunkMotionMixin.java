package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.Std140Builder;
import dev.vibe.fabric.render.ChunkMotion;
import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager$GlobalUniforms", remap = false)
abstract class SodiumChunkMotionMixin {
    @WrapOperation(method = "write(Ljava/nio/ByteBuffer;)V", remap = false, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/buffers/Std140Builder;get()Ljava/nio/ByteBuffer;"))
    private ByteBuffer vibe$motionUniforms(Std140Builder builder, Operation<ByteBuffer> original) {
        builder.putFloat(ChunkMotion.inverseDuration()).putInt(ChunkMotion.mode())
                .putFloat(ChunkMotion.distance()).putFloat(ChunkMotion.enabledMillis());
        return original.call(builder);
    }

    @Pseudo
    @Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager", remap = false)
    abstract static class Region {
        @Unique private static final String UPLOAD = "uploadResults(Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;Ljava/util/Collection;Lnet/caffeinemc/mods/sodium/client/render/chunk/UniformBufferManager;)V";
        @Unique private int vibe$sectionX, vibe$sectionZ;

        @ModifyExpressionValue(method = UPLOAD, remap = false, at = @At(value = "INVOKE", remap = false,
                target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;getCenterX()I"))
        private int vibe$sectionX(int center) { return vibe$sectionX = center; }

        @ModifyExpressionValue(method = UPLOAD, remap = false, at = @At(value = "INVOKE", remap = false,
                target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;getCenterZ()I"))
        private int vibe$sectionZ(int center) { return vibe$sectionZ = center; }

        /** Sections closer than this distance appear without a fade time, and so without an animation. */
        @ModifyConstant(method = UPLOAD, remap = false, constant = @Constant(doubleValue = 768.0))
        private double vibe$animatedSections(double threshold) {
            if (ChunkMotion.mode() == 0) return threshold;
            return ChunkMotion.still(vibe$sectionX >> 4, vibe$sectionZ >> 4) ? Double.POSITIVE_INFINITY : 0;
        }
    }
}
