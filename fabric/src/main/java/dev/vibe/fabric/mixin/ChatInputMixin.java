package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatScreen.class)
abstract class ChatInputMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0))
    private void vibe$inputBackground(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color,
                                      Operation<Void> original) {
        if (HudOverlays.active(VibeFabric.HUD.chat)) HudOverlays.chatInput(graphics, x, y, right - x, bottom - y);
        else original.call(graphics, x, y, right, bottom, color);
    }
}
