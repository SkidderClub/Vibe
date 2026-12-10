package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.FabricModels;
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
            var options = VibeFabric.MODULES.visuals;
            boolean custom = options.customModels.active() && options.customSwords.on() && FabricModels.swordContext(display);
            ((FabricModels.SwordRenderFlag)state).vibe$sword(custom && item.is(ItemTags.SWORDS));
        }
    }

    @Mixin(ItemStackRenderState.class)
    public abstract static class State implements FabricModels.SwordRenderFlag {
        @Unique private boolean vibe$customSword;
        @Override public void vibe$sword(boolean value) { vibe$customSword = value; }

        @Inject(method = "clear", at = @At("HEAD"))
        private void vibe$clearCustom(CallbackInfo ci) { vibe$customSword = false; }

        @WrapMethod(method = "submit")
        private void vibe$submitModel(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int border, Operation<Void> draw) {
            boolean previous = FabricModels.SWORD_SCOPE.get();
            FabricModels.SWORD_SCOPE.set(vibe$customSword);
            try { draw.call(pose, collector, light, overlay, border); }
            finally { FabricModels.SWORD_SCOPE.set(previous); }
        }
    }

    @Mixin(targets = "net.minecraft.client.renderer.item.ItemStackRenderState$LayerRenderState")
    public abstract static class Layer {
        @WrapOperation(method = "submit", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILnet/minecraft/client/resources/model/geometry/ItemQuads;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"))
        private void vibe$submitSword(SubmitNodeCollector submits, PoseStack pose, ItemDisplayContext display, int light, int overlay,
                                       int outline, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil, Operation<Void> draw) {
            if (!FabricModels.SWORD_SCOPE.get() || !VibeFabric.MODELS.submitSword(pose, submits, light, overlay))
                draw.call(submits, pose, display, light, overlay, outline, tints, quads, foil);
        }
    }
}
