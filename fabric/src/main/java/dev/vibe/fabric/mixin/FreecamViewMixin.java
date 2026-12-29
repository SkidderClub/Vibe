package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The free camera may be inside a block. Its texture belongs to the player's own view only. */
@Mixin(LevelExtractor.class)
abstract class FreecamViewMixin {
    @Inject(method = "getViewBlockingState", at = @At("HEAD"), cancellable = true)
    private static void vibe$seeFromInsideBlocks(LocalPlayer player, Frustum frustum, CallbackInfoReturnable<BlockState> ci) {
        if (VibeFabric.CAMERA.flying()) ci.setReturnValue(null);
    }
}
