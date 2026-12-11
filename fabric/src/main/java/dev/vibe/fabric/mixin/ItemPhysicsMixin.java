package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.DroppedItemRenderPose;
import dev.vibe.ui.render.DroppedItemPose;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
abstract class ItemPhysicsMixin {
    @Unique private final Map<ItemEntity, DroppedItemPose> vibe$poses = new WeakHashMap<>();

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("RETURN"))
    private void vibe$itemGround(ItemEntity entity, ItemEntityRenderState state, float partial, CallbackInfo ci) {
        DroppedItemRenderPose data = (DroppedItemRenderPose)state;
        var options = VibeFabric.MODULES.visuals;
        if (!options.itemPhysics.active() || state.item.isEmpty()) {
            data.vibe$setPitch(Float.NaN);
            if (!options.itemPhysics.active()) vibe$poses.clear();
            return;
        }
        double phase = Math.toDegrees(entity.bobOffs);
        double spin = options.itemAirSpin.on() ? (entity.getAge() + partial) * options.itemSpin.decimal() * 12 : 0;
        float pitch = vibe$poses.computeIfAbsent(entity, ignored -> new DroppedItemPose())
                .pitch(entity.onGround(), spin + phase, options.itemSettle.decimal(), System.nanoTime());
        data.vibe$setPitch((float)Math.toRadians(pitch));
    }

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void vibe$itemHeight(PoseStack pose, float x, float y, float z, Operation<Void> draw, ItemEntityRenderState state) {
        if (!Float.isNaN(((DroppedItemRenderPose)state).vibe$getPitch())) {
            var layer = ((ModelAccess)state.item).vibe$firstLayer();
            var transform = ((LayerAccess)layer).vibe$getTransform();
            if (transform != null) y = .25f * transform.scale().y();
        }
        draw.call(pose, x, y, z);
    }

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lcom/mojang/math/Axis;F)V"))
    private void vibe$itemRolling(PoseStack pose, Axis axis, float angle, Operation<Void> draw,
                                  ItemEntityRenderState state) {
        float pitch = ((DroppedItemRenderPose)state).vibe$getPitch();
        draw.call(pose, axis, Float.isNaN(pitch) ? angle : state.bobOffset);
        if (!Float.isNaN(pitch)) draw.call(pose, Axis.XP, pitch);
    }

    @Mixin(ItemEntityRenderState.class)
    abstract static class State implements DroppedItemRenderPose {
        @Unique private float vibe$pitch = Float.NaN;
        @Override public void vibe$setPitch(float pitch) { vibe$pitch = pitch; }
        @Override public float vibe$getPitch() { return vibe$pitch; }
    }

    @Mixin(ItemStackRenderState.class)
    interface ModelAccess {
        @Invoker("firstLayer")
        ItemStackRenderState.LayerRenderState vibe$firstLayer();
    }

    @Mixin(ItemStackRenderState.LayerRenderState.class)
    interface LayerAccess {
        @Accessor("itemTransform")
        ItemTransform vibe$getTransform();
    }
}
