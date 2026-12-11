package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
abstract class ChatInputMixin {
    @Shadow public abstract String normalizeChatMessage(String message);

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void vibe$localCommands(String message, boolean addToHistory, CallbackInfo callback) {
        String normalized = normalizeChatMessage(message);
        if (!normalized.startsWith(".")) return;
        if (addToHistory) Minecraft.getInstance().gui.hud.getChat().addRecentChat(normalized);
        VibeFabric.COMMANDS.execute(normalized);
        callback.cancel();
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0))
    private void vibe$inputBackground(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color,
                                      Operation<Void> original) {
        if (HudOverlays.active(VibeFabric.HUD.chat)) HudOverlays.chatInput(graphics, x, y, right - x, bottom - y);
        else original.call(graphics, x, y, right, bottom, color);
    }
}
