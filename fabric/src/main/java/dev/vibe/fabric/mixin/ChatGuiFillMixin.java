package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.HudOverlays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class ChatGuiFillMixin {
    @Inject(method = "fill(IIIII)V", at = @At("HEAD"), cancellable = true)
    private void vibe$captureChatRow(int left, int top, int right, int bottom, int color, CallbackInfo ci) {
        if (HudOverlays.collectChatRow((GuiGraphicsExtractor)(Object)this, left, top, right, bottom, color)) ci.cancel();
    }
}
