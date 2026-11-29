package dev.vibe.mixin.client.renderer.entity.layers;

import dev.vibe.module.impl.meme.BigbrainModule;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Was: the LayerHeldItem half of {@code BigbrainTransformer}. */
@Mixin(LayerHeldItem.class)
public abstract class LayerHeldItemMixin {

    @Unique
    private EntityLivingBase vibe$entity;

    @Inject(method = "doRenderLayer", at = @At("HEAD"))
    private void vibe$captureEntity(EntityLivingBase entity, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale,
            CallbackInfo ci) {
        vibe$entity = entity;
    }

    @Redirect(
            method = "doRenderLayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelBiped;postRenderArm(F)V"))
    private void vibe$postRenderArm(ModelBiped part, float scale) {
        BigbrainModule.postRenderArm(part, scale, vibe$entity);
    }
}
