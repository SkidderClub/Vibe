package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
abstract class ItemPhysicsMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("RETURN"))
    private void vibe$itemGround(ItemEntity entity, ItemEntityRenderState state, float partial, CallbackInfo ci) {
        if (VibeFabric.MODULES.visuals.itemPhysics.active())
            state.bobOffset = entity.onGround() ? -(entity.getId() & 1023) - 1f : entity.getId() & 1023;
    }

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void vibe$itemHeight(PoseStack pose, float x, float y, float z, Operation<Void> draw) {
        draw.call(pose, x, VibeFabric.MODULES.visuals.itemPhysics.active() ? .085f : y, z);
    }

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lcom/mojang/math/Axis;F)V"))
    private void vibe$itemRolling(PoseStack pose, Axis axis, float angle, Operation<Void> draw,
                                  ItemEntityRenderState state) {
        var v = VibeFabric.MODULES.visuals;
        if (!v.itemPhysics.active()) { draw.call(pose, axis, angle); return; }
        boolean grounded = state.bobOffset < 0;
        draw.call(pose, Axis.YP, Math.abs(state.bobOffset) * .331f);
        draw.call(pose, Axis.XP, grounded ? (float)Math.PI / 2f : state.ageInTicks * v.itemSpin.number() * .016f);
    }
}
