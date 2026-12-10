package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
abstract class ServerBrowserListMixin {
    @Inject(method = {"extractListBackground", "extractListSeparators"}, at = @At("HEAD"), cancellable = true)
    private void vibe$keepGlassVisible(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if ((Object)this instanceof ServerSelectionList && Minecraft.getInstance().gui.screen() instanceof VibeMultiplayer) ci.cancel();
    }

    @Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
    private void vibe$avoidVanillaBorder(CallbackInfo ci) {
        if ((Object)this instanceof ServerSelectionList && Minecraft.getInstance().gui.screen() instanceof VibeMultiplayer) ci.cancel();
    }
}
