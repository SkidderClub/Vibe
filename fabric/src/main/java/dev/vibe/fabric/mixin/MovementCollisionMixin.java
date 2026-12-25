package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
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
    @Mixin(net.minecraft.world.entity.player.Player.class)
    abstract static class ScaffoldSafeWalk {
        @ModifyExpressionValue(method = "maybeBackOffFromEdge", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/player/Player;isStayingOnGroundSurface()Z"))
        private boolean vibe$safeWalk(boolean vanilla) {
            return vanilla || (Object)this instanceof LocalPlayer player
                    && VibeFabric.MODULES.world.scaffoldAndBlockIn.shouldSafeWalk(player);
        }
    }

    @Mixin(BlockBehaviour.BlockStateBase.class)
    abstract static class ChatterShape {
        @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
                at = @At("RETURN"), cancellable = true)
        private void vibe$chatterCollision(BlockGetter level, BlockPos pos, CollisionContext context,
                                           CallbackInfoReturnable<VoxelShape> callback) {
            if (context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entity
                    && VibeFabric.MODULES.client.chatterPhase.removes(((BlockBehaviour.BlockStateBase)(Object)this).getBlock(), entity.getEntity()))
                callback.setReturnValue(net.minecraft.world.phys.shapes.Shapes.empty());
        }
    }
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
        // ViaFabricPlus returns early from the head of this method for 1.15.2 and older, which skips
        // every injection at the return. Wrapping the whole method sees that result too.
        @WrapMethod(method = "getCollisionShape")
        private VoxelShape vibe$jesusCollision(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                Operation<VoxelShape> original) {
            return VibeFabric.MODULES.movement.jesus.liquidCollision(pos, original.call(state, level, pos, context));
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
