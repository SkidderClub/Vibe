package dev.vibe.fabric.mixin;

import dev.vibe.fabric.render.LavaOpacity;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** Vanilla and Sodium both select the chunk pass from the fluid model. */
@Mixin(FluidStateModelSet.class)
abstract class FluidRendererMixin {
    @Unique private volatile LavaOpacity.Variant vibe$variant;

    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private FluidModel vibe$lava(FluidModel original, FluidState fluid) {
        int alpha = LavaOpacity.alpha;
        if (alpha == 255 || !fluid.is(FluidTags.LAVA)) return original;
        LavaOpacity.Variant variant = vibe$variant;
        if (variant != null && variant.original() == original && variant.alpha() == alpha) return variant.model();
        var model = new FluidModel(ChunkSectionLayer.TRANSLUCENT, original.stillMaterial(), original.flowingMaterial(),
                original.overlayMaterial(), state -> (alpha << 24) | 0xffffff);
        vibe$variant = new LavaOpacity.Variant(original, alpha, model);
        return model;
    }
}
