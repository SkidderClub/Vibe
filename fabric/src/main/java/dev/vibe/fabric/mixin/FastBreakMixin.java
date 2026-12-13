package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
abstract class FastBreakMixin {
    @org.spongepowered.asm.mixin.injection.Inject(method = "destroyBlock", at = @At("HEAD"))
    private void vibe$breakVoice(BlockPos pos, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        VibeFabric.DECORATIONS.watchBreak(pos);
        var companion = VibeFabric.MODULES.girlfriend;
        var world = net.minecraft.client.Minecraft.getInstance().level;
        if (world != null && companion.module.active())
            companion.broken(world.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.BedBlock);
    }

    @ModifyExpressionValue(method = "continueDestroyBlock", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;destroyDelay:I", opcode = Opcodes.GETFIELD, ordinal = 0))
    private int vibe$delay(int original, BlockPos pos, Direction face) {
        return VibeFabric.MODULES.fastBreak.delay(original, (MultiPlayerGameMode)(Object)this, pos);
    }

    @ModifyExpressionValue(method = "continueDestroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float vibe$increment(float original, BlockPos pos, Direction face) {
        return VibeFabric.MODULES.fastBreak.step(original, (MultiPlayerGameMode)(Object)this, pos);
    }

    @WrapOperation(method = "continueDestroyBlock", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;destroyProgress:F", opcode = Opcodes.PUTFIELD, ordinal = 0))
    private void vibe$progress(MultiPlayerGameMode controller, float progress, Operation<Void> write, BlockPos pos, Direction face) {
        write.call(controller, VibeFabric.MODULES.fastBreak.progress(progress, controller, pos));
    }
}
