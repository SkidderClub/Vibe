package dev.vibe.mixin.client.renderer.entity;

import dev.vibe.module.impl.visual.EnchantmentGlintModule;
import dev.vibe.ui.render.CustomModelRenderer;
import dev.vibe.ui.render.HudItemGeometryRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: {@code GlintTransformer}, {@code HudItemsTransformer} and the RenderItem half of
 * {@code CustomModelTransformer}.
 *
 * <p>All three only reroute native calls: geometry, lighting and the item render state stay
 * vanilla, which is why nothing here replaces a whole method.
 */
@Mixin(RenderItem.class)
public abstract class RenderItemMixin {

    /** The camera transform vanilla already applied, captured for the custom-model draw. */
    @Unique
    private ItemCameraTransforms.TransformType vibe$transform;

    // ---------------------------------------------------------------- Glint

    @ModifyConstant(method = "renderEffect", constant = @Constant(intValue = -8372020))
    private int vibe$glintTint(int original) {
        return EnchantmentGlintModule.tint(original);
    }

    /*
     * renderEffect has no GlStateManager.color call of its own: the tint comes from the two int
     * constants above, so there is nothing to redirect for the colour.
     */

    @Redirect(
            method = "renderEffect",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J"))
    private long vibe$glintTime() {
        return EnchantmentGlintModule.time(net.minecraft.client.Minecraft.getSystemTime());
    }

    // ---------------------------------------------------------------- HudItems

    @Inject(method = "renderItemAndEffectIntoGUI", at = @At("HEAD"))
    private void vibe$prepareHudGeometry(ItemStack stack, int x, int y, CallbackInfo ci) {
        HudItemGeometryRenderer.prepareItem();
    }

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void vibe$clearHudGeometry(IResourceManager manager, CallbackInfo ci) {
        HudItemGeometryRenderer.clear();
    }

    @Inject(
            method = "renderModel(Lnet/minecraft/client/resources/model/IBakedModel;ILnet/minecraft/item/ItemStack;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void vibe$hudGeometryDraw(IBakedModel model, int color, ItemStack stack,
            CallbackInfo ci) {
        if (HudItemGeometryRenderer.draw(model, color, stack)) ci.cancel();
    }

    // ---------------------------------------------------------------- CustomModel

    @Redirect(
            method = "renderItemIntoGUI",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V"))
    private void vibe$renderGuiItem(RenderItem self, ItemStack stack, IBakedModel model) {
        CustomModelRenderer.renderGuiItem(self, stack, model);
    }

    /** Captures the transform type so the redirected draw below can forward it. */
    @Inject(
            method = "renderItemModelTransform",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V",
                    shift = At.Shift.BEFORE))
    private void vibe$captureTransform(ItemStack stack, IBakedModel model,
            ItemCameraTransforms.TransformType transform, CallbackInfo ci) {
        vibe$transform = transform;
    }

    @Redirect(
            method = "renderItemModelTransform",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V"))
    private void vibe$renderItem(RenderItem self, ItemStack stack, IBakedModel model) {
        CustomModelRenderer.renderItem(self, stack, model, vibe$transform);
    }

    @Inject(method = "renderItemModelForEntity", at = @At("HEAD"))
    private void vibe$holder(ItemStack stack, net.minecraft.entity.EntityLivingBase entity,
            ItemCameraTransforms.TransformType transform, CallbackInfo ci) {
        CustomModelRenderer.holder(transform);
    }
}
