package dev.vibe.mixin.client.entity;

import dev.vibe.easter.EasterEggs;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @Inject(method = "getLocationSkin", at = @At("HEAD"), cancellable = true)
    private void vibe$christmasSkin(CallbackInfoReturnable<ResourceLocation> result) {
        ResourceLocation skin = EasterEggs.christmasSkin(this);
        if (skin != null) result.setReturnValue(skin);
    }

    @Inject(method = "getSkinType", at = @At("HEAD"), cancellable = true)
    private void vibe$christmasSkinType(CallbackInfoReturnable<String> result) {
        if (EasterEggs.christmasSkin(this) != null) result.setReturnValue("default");
    }
}
