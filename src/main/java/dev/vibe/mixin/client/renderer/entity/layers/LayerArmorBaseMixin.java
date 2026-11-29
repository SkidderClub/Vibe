package dev.vibe.mixin.client.renderer.entity.layers;

import dev.vibe.module.impl.visual.EnchantmentGlintModule;
import dev.vibe.ui.render.esp.ChamsRenderer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Was: the armour half of {@code GlintTransformer} and the armour half of {@code ChamsTransformer}.
 *
 * <p>Chams keeps vanilla's {@code ModelBase} instance and only filters the colour and glint
 * results, so other mods that redirect {@code ItemArmor.getColor} here still resolve their target.
 *
 * <p>A redirect handler receives the redirected call's receiver and arguments, and may append the
 * enclosing method's arguments. The wearer the armour pass is drawing is the first argument of
 * {@code renderLayer}, so it is appended instead of being cached in a field.
 *
 * <p>The glint pass here takes its animation time from {@code ticksExisted}, not from
 * {@code Minecraft.getSystemTime()}, so only the colour and matrix calls are intercepted.
 */
@Mixin(LayerArmorBase.class)
public abstract class LayerArmorBaseMixin {

    @Redirect(
            method = "renderGlint",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;color(FFFF)V"))
    private void vibe$glintColor(float red, float green, float blue, float alpha) {
        EnchantmentGlintModule.color(red, green, blue, alpha);
    }

    @Redirect(
            method = "renderGlint",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;translate(FFF)V"))
    private void vibe$glintTranslate(float x, float y, float z) {
        EnchantmentGlintModule.translate(x, y, z);
    }

    // ------------------------------------------------------------------ chams armour pass

    @Redirect(
            method = "renderLayer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void vibe$chamsArmor(ModelBase model, Entity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        ChamsRenderer.renderArmor(model, entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw,
                headPitch, scale);
    }

    @Redirect(
            method = "renderLayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemArmor;getColor(Lnet/minecraft/item/ItemStack;)I"))
    private int vibe$armorColor(ItemArmor armor, ItemStack stack, EntityLivingBase wearer,
            float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
            float netHeadYaw, float headPitch, float scale, int slot) {
        return ChamsRenderer.armorColor(armor.getColor(stack), wearer);
    }

    @Redirect(
            method = "renderLayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;hasEffect()Z"))
    private boolean vibe$armorGlint(ItemStack stack, EntityLivingBase wearer, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw,
            float headPitch, float scale, int slot) {
        return ChamsRenderer.armorHasEffect(stack.hasEffect(), wearer);
    }
}
