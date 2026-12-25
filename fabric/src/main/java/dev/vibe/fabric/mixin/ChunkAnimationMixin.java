package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.render.ChunkMotion;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class ChunkAnimationMixin {
    @WrapOperation(method = "extractSectionDrawGroups", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getVisibility(JJ)F"))
    private float vibe$animateSection(RenderSection section, long now, long duration, Operation<Float> original) {
        return ChunkMotion.visibility(original.call(section, now, duration), ((UploadTime) section).vibe$uploadedTime(), section.getSectionNode());
    }

    @Mixin(RenderSection.class)
    interface UploadTime {
        @Accessor("uploadedTime") long vibe$uploadedTime();
    }
}
