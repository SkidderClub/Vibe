package dev.vibe.mixin.client.renderer.entity.layers;

import dev.vibe.module.impl.meme.BigbrainModule;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Was: the LayerCustomHead half of {@code BigbrainTransformer}. */
@Mixin(LayerCustomHead.class)
public abstract class LayerCustomHeadMixin {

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
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelRenderer;postRender(F)V"))
    private void vibe$postRenderHead(ModelRenderer part, float scale) {
        BigbrainModule.postRenderHead(part, scale, vibe$entity);
    }
}
