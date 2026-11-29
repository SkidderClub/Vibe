package dev.vibe.mixin.client.renderer.entity;

import dev.vibe.ui.render.AuraBlockVisual;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was the {@code setModelVisibilities} half of {@code MoveFixTransformer}'s BlockModelVisitor.
 *
 * <p>Vanilla has just decided which armour and held-item parts are visible for this player; the
 * aura visual rewrites that decision afterwards so a third-person aura body still shows the
 * weapon it will actually hit with.
 */
@Mixin(RenderPlayer.class)
public abstract class RenderPlayerMixin {

    @Inject(method = "setModelVisibilities", at = @At("RETURN"))
    private void vibe$auraBlock(AbstractClientPlayer clientPlayer, CallbackInfo ci) {
        AuraBlockVisual.applyThirdPerson(this, clientPlayer);
    }
}
