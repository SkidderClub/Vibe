package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractScrollArea.class)
abstract class ServerBrowserScrollMixin {
    @Shadow protected abstract boolean scrollable();
    @Shadow protected abstract int scrollBarX();
    @Shadow public abstract int scrollBarY();
    @Shadow protected abstract int scrollerHeight();

    @Inject(method = "extractScrollbar", at = @At("HEAD"), cancellable = true)
    private void vibe$legacyThumb(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if ((Object)this instanceof ServerSelectionList list
                && Minecraft.getInstance().gui.screen() instanceof VibeMultiplayer browser) {
            ci.cancel();
            if (scrollable()) browser.drawScrollbar(graphics, scrollBarX(), list.getY(), list.getHeight(), scrollBarY(), scrollerHeight());
        }
    }
}
