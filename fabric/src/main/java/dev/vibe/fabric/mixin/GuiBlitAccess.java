package dev.vibe.fabric.mixin;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiBlitAccess {
    @Invoker("innerBlit")
    void vibe$blit(GuiPipeline pipeline, GpuTextureView texture, GpuSampler sampler,
                   int left, int top, int right, int bottom, float u0, float u1, float v0, float v1, int color);
}
