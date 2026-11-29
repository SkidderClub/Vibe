package dev.vibe.mixin.client.gui.inventory;

import dev.vibe.hud.ContainerThemes;
import dev.vibe.module.impl.client.ShopSaverModule;
import net.minecraft.client.gui.inventory.GuiContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the container half of {@code ShopSaverTransformer} and of
 * {@code ContainerThemeTransformer}. Slot drawing and clicking stay vanilla.
 */
@Mixin(GuiContainer.class)
public abstract class GuiContainerMixin {

    /** Only a local dismissal is held back; a server close packet takes the native path. */
    @Inject(method = "onGuiClosed", at = @At("HEAD"), cancellable = true)
    private void vibe$keepContainer(CallbackInfo ci) {
        if (ShopSaverModule.keepContainerHook(this)) ci.cancel();
    }

    @Redirect(
            method = "drawScreen",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/inventory/GuiContainer;drawGuiContainerForegroundLayer(II)V"))
    private void vibe$themedForeground(GuiContainer self, int mouseX, int mouseY) {
        ContainerThemes.foreground(this, mouseX, mouseY);
    }
}
