package dev.vibe.mixin.client.renderer.entity;

import dev.vibe.module.impl.visual.ItemPhysicsModule;
import net.minecraft.client.renderer.entity.RenderEntityItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.item.EntityItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: {@code ItemPhysicsTransformer}.
 *
 * <p>Only the transform/count helper is replaced. {@link Integer#MIN_VALUE} is the hook's
 * "not handled" sentinel, exactly as in the ASM version.
 */
@Mixin(RenderEntityItem.class)
public abstract class RenderEntityItemMixin {

    /** SRG-only in MCP stable 22, hence the literal name. */
    @Inject(method = "func_177077_a", at = @At("HEAD"), cancellable = true)
    private void vibe$itemPhysics(EntityItem entity, double x, double y, double z, float partialTicks,
            IBakedModel model, CallbackInfoReturnable<Integer> cir) {
        int result = ItemPhysicsModule.transform(entity, x, y, z, partialTicks, model);
        if (result != Integer.MIN_VALUE) cir.setReturnValue(result);
    }
}
