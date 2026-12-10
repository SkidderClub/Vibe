package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$LANHeader")
abstract class ServerBrowserLanHeaderMixin {
    @Inject(method = "extractContent", at = @At("HEAD"), cancellable = true)
    private void vibe$hideScanHeading(GuiGraphicsExtractor graphics, boolean hover, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof VibeMultiplayer) ci.cancel();
    }
}
