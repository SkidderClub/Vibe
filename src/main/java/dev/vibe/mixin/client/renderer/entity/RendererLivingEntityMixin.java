package dev.vibe.mixin.client.renderer.entity;

import dev.vibe.ui.render.esp.ChamsRenderer;
import dev.vibe.ui.render.esp.InvisibleModelHooks;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the body half of {@code ChamsTransformer} and the model half of {@code MoveFixTransformer}.
 *
 * <p>Both used to replace a call site outright; a redirect keeps vanilla's model instance, pose and
 * bound texture, so the chams pass and the translucent-for-invisible pass share vanilla geometry.
 */
@Mixin(RendererLivingEntity.class)
public abstract class RendererLivingEntityMixin {

    /** The translucency constant is modified by value only, so the entity is captured on entry. */
    @Unique
    private EntityLivingBase vibe$rendered;

    @Inject(method = "renderModel", at = @At("HEAD"))
    private void vibe$captureRendered(EntityLivingBase entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, float scale, CallbackInfo ci) {
        vibe$rendered = entity;
    }

    /** Chams draws the posed vanilla model through its own pass, then falls back to vanilla. */
    @Redirect(
            method = "renderModel",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void vibe$chamsBody(ModelBase model, Entity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        ChamsRenderer.renderBody(model, entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw,
                headPitch, scale);
    }

    /** A shader-free translucent pass for players the local client cannot normally see. */
    @Redirect(
            method = "renderModel",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/EntityLivingBase;isInvisibleToPlayer(Lnet/minecraft/entity/player/EntityPlayer;)Z"))
    private boolean vibe$invisibleToPlayer(EntityLivingBase self, EntityPlayer player) {
        return InvisibleModelHooks.isInvisibleToPlayer(self, player);
    }

    @ModifyConstant(method = "renderModel", constant = @Constant(floatValue = 0.15F))
    private float vibe$invisibleAlpha(float original) {
        return InvisibleModelHooks.alpha(original, vibe$rendered);
    }
}
