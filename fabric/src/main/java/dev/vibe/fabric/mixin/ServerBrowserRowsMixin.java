package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerSelectionList.class)
abstract class ServerBrowserRowsMixin {
    @Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true)
    private void vibe$legacyRowWidth(CallbackInfoReturnable<Integer> cir) {
        if (Minecraft.getInstance().gui.screen() instanceof VibeMultiplayer) {
            cir.setReturnValue(Math.max(1, ((AbstractWidget)(Object)this).getWidth() - 20));
        }
    }
}
