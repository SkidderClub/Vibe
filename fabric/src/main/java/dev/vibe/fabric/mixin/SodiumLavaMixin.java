package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.vibe.fabric.render.LavaOpacity;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sodium obtains fluid colors independently of the vanilla model tint. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
abstract class SodiumLavaMixin {
    @Shadow @Final private int[] quadColors;

    @Inject(method = "updateQuad", at = @At("RETURN"))
    private void vibe$opacity(CallbackInfo ci, @Local(argsOnly = true) FluidState state) {
        int alpha = LavaOpacity.alpha;
        if (alpha == 255 || !state.is(FluidTags.LAVA)) return;
        for (int i = 0; i < 4; i++) quadColors[i] = (quadColors[i] & 0xffffff) | alpha << 24;
    }
}
