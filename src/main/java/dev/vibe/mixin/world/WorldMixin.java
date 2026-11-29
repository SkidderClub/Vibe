package dev.vibe.mixin.world;

import dev.vibe.movement.AdjustJesus;
import dev.vibe.module.impl.movement.PhaseModule;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: the world half of {@code PhaseTransformer} and of {@code AdjustTransformer}.
 *
 * <p>Both used to rewrite every {@code ARETURN}; the two filters are now applied in one place so
 * their order stays deterministic: Phase first (it may widen the list), then the Adjust pass.
 */
@Mixin(World.class)
public abstract class WorldMixin {

    @SuppressWarnings("unchecked")
    @Inject(method = "getCollidingBoundingBoxes", at = @At("RETURN"), cancellable = true)
    private void vibe$collisionFilters(Entity entity, AxisAlignedBB box,
            CallbackInfoReturnable<List<AxisAlignedBB>> cir) {
        List<AxisAlignedBB> boxes = cir.getReturnValue();
        boxes = PhaseModule.collisions(boxes, entity);
        boxes = AdjustJesus.collisions(boxes, entity, box);
        cir.setReturnValue(boxes);
    }
}
