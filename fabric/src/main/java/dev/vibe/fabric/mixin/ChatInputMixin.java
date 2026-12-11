package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
abstract class ChatInputMixin extends Screen {
    @Shadow protected EditBox input;
    @Shadow public abstract String normalizeChatMessage(String message);

    @Unique private List<String> vibe$tabChoices = List.of();
    @Unique private int vibe$tabIndex;
    @Unique private String vibe$lastApplied;

    protected ChatInputMixin(Component title) { super(title); }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0))
    private void vibe$inputBackground(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color,
                                      Operation<Void> original) {
        if (HudOverlays.active(VibeFabric.HUD.chat)) HudOverlays.chatInput(graphics, x, y, right - x, bottom - y);
        else original.call(graphics, x, y, right, bottom, color);
    }

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void vibe$localCommands(String message, boolean addToHistory, CallbackInfo ci) {
        String normalized = normalizeChatMessage(message);
        if (normalized.isEmpty() || !normalized.startsWith(".")) return;
        if (addToHistory) Minecraft.getInstance().gui.hud.getChat().addRecentChat(normalized);
        VibeFabric.COMMANDS.execute(normalized);
        ci.cancel();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void vibe$tabComplete(KeyEvent event, CallbackInfoReturnable<Boolean> ci) {
        if (input == null) return;
        String current = input.getValue();
        if (!current.startsWith(".")) {
            vibe$tabChoices = List.of();
            vibe$lastApplied = null;
            return;
        }
        if (event.key() != InputConstants.KEY_TAB) {
            vibe$tabChoices = List.of();
            vibe$lastApplied = null;
            return;
        }
        if (vibe$lastApplied == null || !current.equals(vibe$lastApplied) || vibe$tabChoices.isEmpty()) {
            vibe$tabChoices = VibeFabric.COMMANDS.suggestions(current);
            vibe$tabIndex = 0;
        } else {
            vibe$tabIndex = (vibe$tabIndex + 1) % vibe$tabChoices.size();
        }
        if (!vibe$tabChoices.isEmpty()) {
            String next = vibe$tabChoices.get(vibe$tabIndex);
            vibe$lastApplied = next;
            input.setValue(next);
            input.moveCursorToEnd(false);
            ci.setReturnValue(true);
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void vibe$drawSuggestions(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (input == null) return;
        String current = input.getValue();
        if (!current.startsWith(".")) return;
        List<String> suggestions = vibe$lastApplied != null && current.equals(vibe$lastApplied) && !vibe$tabChoices.isEmpty()
                ? vibe$tabChoices
                : VibeFabric.COMMANDS.suggestions(current);
        if (suggestions.isEmpty()) return;
        int visible = Math.min(8, suggestions.size());
        int rowHeight = 12;
        int boxHeight = visible * rowHeight + 4;
        int boxWidth = 80;
        for (int i = 0; i < visible; i++) {
            boxWidth = Math.max(boxWidth, font.width(suggestions.get(i)) + 10);
        }
        boxWidth = Math.min(boxWidth, Math.max(120, width - 16));
        int left = 4;
        int top = Math.max(4, height - 16 - boxHeight);
        graphics.fill(left, top, left + boxWidth, top + boxHeight, 0xD00B111A);
        for (int i = 0; i < visible; i++) {
            boolean active = vibe$lastApplied != null && current.equals(vibe$lastApplied) && i == (vibe$tabIndex % visible);
            int y = top + 2 + i * rowHeight;
            if (active) graphics.fill(left + 1, y, left + boxWidth - 1, y + rowHeight, 0x6038BDF8);
            graphics.text(font, suggestions.get(i), left + 5, y + 2, active ? 0xFF7DD3FC : 0xFFE2E8F0, false);
        }
    }
}
