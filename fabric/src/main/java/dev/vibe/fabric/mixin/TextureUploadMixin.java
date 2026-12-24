package dev.vibe.fabric.mixin;

import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Minecraft packs texture uploads without alignment. After a one byte per pixel glyph, the next RGBA
 * image could start in the middle of a pixel, which swapped its color channels on Vulkan.
 */
@Mixin(VulkanCommandEncoder.class)
abstract class TextureUploadMixin {
    @ModifyArg(method = "writeToTexture", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanTransientMemory;uploadStaging(Ljava/nio/ByteBuffer;JI)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 1)
    private long vibe$alignPixels(long alignment) { return Math.max(alignment, 16); }
}
