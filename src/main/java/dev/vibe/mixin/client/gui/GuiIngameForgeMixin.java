package dev.vibe.mixin.client.gui;

import dev.vibe.hud.HudManager;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.GuiIngameForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the Forge half of {@code HotbarOverlayTransformer}.
 *
 * <p>Forge replaces {@code GuiIngame.renderSelectedItem} with its own
 * {@code renderToolHightlight}, so the suppression has to be attached to that class as well.
 * Note Forge's method name really does contain the "Hightlight" typo.
 */
@Mixin(value = GuiIngameForge.class, remap = false)
public abstract class GuiIngameForgeMixin {

    @Inject(method = "renderToolHightlight", at = @At("HEAD"), cancellable = true)
    private void vibe$skipVanillaCaption(ScaledResolution resolution, CallbackInfo ci) {
        if (HudManager.replacesHotbar()) ci.cancel();
    }
}
