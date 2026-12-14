package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class BlockChangeVisualMixin {
    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void vibe$destroy(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (VibeFabric.VISUAL_WORLD.destroy((ClientLevel)(Object)this, pos, state)) ci.cancel();
    }

    @Inject(method = "setBlocksDirty", at = @At("RETURN"))
    private void vibe$blockChanged(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        var level = (ClientLevel)(Object)this;
        VibeFabric.VISUAL_WORLD.changed(level, pos, before, after);
        VibeFabric.DECORATIONS.changed(level, pos, before, after);
    }
}
