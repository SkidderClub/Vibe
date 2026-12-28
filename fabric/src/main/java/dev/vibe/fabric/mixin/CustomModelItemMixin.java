package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.extension.CustomModelRenderer;
import dev.vibe.fabric.render.CustomModelHooks;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public final class CustomModelItemMixin {
    private CustomModelItemMixin() { }
    @Mixin(ItemModelResolver.class)
    public abstract static class Resolver {
        @Inject(method = "updateForTopItem", at = @At("RETURN"))
        private void vibe$markItem(ItemStackRenderState state, ItemStack item, ItemDisplayContext display, Level level,
                                    ItemOwner owner, int seed, CallbackInfo ci) {
            ((CustomModelHooks.SwordRenderFlag)state).vibe$sword(item.is(ItemTags.SWORDS) ? VibeFabric.EXTENSIONS.queryService(
                    CustomModelRenderer.class, models -> models.swordSlot(display, item, owner), -1) : -1);
        }
    }

    @Mixin(ItemStackRenderState.class)
    public abstract static class State implements CustomModelHooks.SwordRenderFlag {
        @Unique private int vibe$customSword = -1;
        @Override public void vibe$sword(int value) { vibe$customSword = value; }

        @Inject(method = "clear", at = @At("HEAD"))
        private void vibe$clearCustom(CallbackInfo ci) { vibe$customSword = -1; }

        @WrapMethod(method = "submit")
        private void vibe$submitModel(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int border, Operation<Void> draw) {
            int previous = CustomModelHooks.SWORD_SCOPE.get();
            CustomModelHooks.SWORD_SCOPE.set(vibe$customSword);
            try { draw.call(pose, collector, light, overlay, border); }
            finally { CustomModelHooks.SWORD_SCOPE.set(previous); }
        }
    }

    @Mixin(targets = "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState")
    public abstract static class Layer {
        @WrapOperation(method = "submit", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILnet/minecraft/client/resources/model/geometry/ItemQuads;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"))
        private void vibe$submitSword(SubmitNodeCollector submits, PoseStack pose, ItemDisplayContext display, int light, int overlay,
                                       int outline, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil, Operation<Void> draw) {
            int slot = CustomModelHooks.SWORD_SCOPE.get();
            if (slot < 0 || !VibeFabric.EXTENSIONS.queryService(CustomModelRenderer.class, models -> models.submitSword(slot,
                    pose, submits, light, overlay, foil != ItemStackRenderState.FoilType.NONE), false))
                draw.call(submits, pose, display, light, overlay, outline, tints, quads, foil);
        }
    }
}
