package dev.vibe.mixin.client.model;

import dev.vibe.features.EmotePoses;
import dev.vibe.module.impl.meme.BigbrainModule;
import dev.vibe.module.impl.meme.DabModule;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the ModelBiped half of {@code MemeAnimationTransformer} and of {@code BigbrainTransformer}.
 *
 * <p>The scale hook needs the entity vanilla passed to {@code render}, which a redirect handler
 * cannot read from the enclosing frame, so the parameter is captured on entry.
 */
@Mixin(ModelBiped.class)
public abstract class ModelBipedMixin {

    @Unique
    private Entity vibe$entity;

    @Inject(method = "setRotationAngles", at = @At("HEAD"))
    private void vibe$restoreEmotePose(float f, float f1, float f2, float f3, float f4, float f5,
            Entity entity, CallbackInfo ci) {
        EmotePoses.before(this);
    }

    @Inject(method = "setRotationAngles", at = @At("RETURN"))
    private void vibe$applyEmotePose(float f, float f1, float f2, float f3, float f4, float f5,
            Entity entity, CallbackInfo ci) {
        DabModule.basePoseHook(this, entity, f2);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void vibe$captureEntity(Entity entity, float f, float f1, float f2, float f3, float f4,
            float f5, CallbackInfo ci) {
        vibe$entity = entity;
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelRenderer;render(F)V"))
    private void vibe$renderPart(ModelRenderer part, float scale) {
        BigbrainModule.renderPart(part, scale, this, vibe$entity);
    }
}
