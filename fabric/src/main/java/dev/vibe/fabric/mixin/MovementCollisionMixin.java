package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

final class MovementCollisionMixin {
    @Mixin(LivingEntity.class)
    abstract static class StepHeight {
        @Inject(method = "maxUpStep", at = @At("RETURN"), cancellable = true)
        private void vibe$stepHeight(CallbackInfoReturnable<Float> cir) {
            var client = Minecraft.getInstance();
            if ((Object) this == client.player && client.player != null) {
                float updated = VibeFabric.MODULES.movement.step.stepHeight(client.player, cir.getReturnValueF());
                if (updated != cir.getReturnValueF()) cir.setReturnValue(updated);
            }
        }
    }

    @Mixin(LiquidBlock.class)
    abstract static class LiquidShape {
        @Inject(method = "getCollisionShape", at = @At("RETURN"), cancellable = true)
        private void vibe$jesusCollision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                CallbackInfoReturnable<VoxelShape> cir) {
            VoxelShape updated = VibeFabric.MODULES.movement.jesus.liquidCollision(pos, cir.getReturnValue());
            if (updated != cir.getReturnValue()) cir.setReturnValue(updated);
        }
    }

    @Mixin(BlockBehaviour.class)
    abstract static class PhaseShape {
        @Inject(method = "getCollisionShape", at = @At("RETURN"), cancellable = true)
        private void vibe$phaseCollision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                CallbackInfoReturnable<VoxelShape> cir) {
            VoxelShape updated = VibeFabric.MODULES.movement.phase.filterCollision(pos, state, cir.getReturnValue());
            if (updated != cir.getReturnValue()) cir.setReturnValue(updated);
        }
    }
}
