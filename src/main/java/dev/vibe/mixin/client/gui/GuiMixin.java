package dev.vibe.mixin.client.gui;

import dev.vibe.hud.ContainerThemes;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the panel-interception half of {@code ContainerThemeTransformer}.
 *
 * <p>The ASM version added an override of {@code drawTexturedModalRect} to
 * {@code GuiContainer} so that every subclass inherited the interception. Mixin cannot add an
 * override, so the guard lives on the base draw and applies only to containers - which is the
 * same dispatch the override produced, without touching any other screen.
 */
@Mixin(Gui.class)
public abstract class GuiMixin {

    @Inject(method = "drawTexturedModalRect(IIIIII)V", at = @At("HEAD"), cancellable = true)
    private void vibe$containerBackdrop(int x, int y, int textureX, int textureY, int width, int height,
            CallbackInfo ci) {
        if ((Object) this instanceof GuiContainer
                && ContainerThemes.backdrop(this, x, y, textureX, textureY, width, height)) {
            ci.cancel();
        }
    }
}
