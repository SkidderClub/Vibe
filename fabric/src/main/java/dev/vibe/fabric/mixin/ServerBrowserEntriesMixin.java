package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerSelectionList.OnlineServerEntry.class)
abstract class ServerBrowserEntriesMixin {
    @Shadow private FaviconTexture icon;

    @Inject(method = "extractContent", at = @At("HEAD"), cancellable = true)
    private void vibe$legacyRow(GuiGraphicsExtractor graphics, boolean hover, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof VibeMultiplayer browser) {
            browser.drawServerRow(graphics, (ServerSelectionList.OnlineServerEntry)(Object)this, icon.textureLocation(), hover);
            ci.cancel();
        }
    }
}
