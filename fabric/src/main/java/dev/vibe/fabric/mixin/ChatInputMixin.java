package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ChatActions;
import dev.vibe.fabric.screen.ChatTranslation;
import dev.vibe.fabric.screen.HudOverlays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
abstract class ChatInputMixin extends Screen {
    @Shadow public abstract String normalizeChatMessage(String message);
    @Shadow public abstract void handleChatInput(String message, boolean addToHistory);
    @Shadow protected EditBox input;
    @Shadow @Final private boolean closeOnSubmit;
    @Unique private ChatTranslation vibe$translation;

    protected ChatInputMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void vibe$init(CallbackInfo ci) {
        if (vibe$translation != null) vibe$translation.invalidate();
        vibe$translation = new ChatTranslation(minecraft, input, width, height);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void vibe$translationControls(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (vibe$translation != null) vibe$translation.draw(graphics);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void vibe$chatClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (vibe$translation != null && vibe$translation.click(event, doubleClick) || ChatActions.click(minecraft, event))
            cir.setReturnValue(true);
    }

    @Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true)
    private void vibe$onlineConfigClick(Style style, boolean insertion, CallbackInfoReturnable<Boolean> cir) {
        if (!insertion && dev.vibe.fabric.command.OnlineConfigChat.click(minecraft, style)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void vibe$languageScroll(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (vibe$translation != null && vibe$translation.scroll(x, y, dy)) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void vibe$languageKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (vibe$translation != null && vibe$translation.key(event)) cir.setReturnValue(true);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        return vibe$translation != null && vibe$translation.type(event) || super.charTyped(event);
    }

    @Override public boolean preeditUpdated(PreeditEvent event) {
        return vibe$translation != null && vibe$translation.preedit(event) || super.preeditUpdated(event);
    }

    @Inject(method = "keyPressed", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/ChatScreen;handleChatInput(Ljava/lang/String;Z)V"))
    private void vibe$translateOutgoing(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        String normalized = normalizeChatMessage(input.getValue());
        if (vibe$translation != null && vibe$translation.submit(normalized, message -> {
            minecraft.gui.hud.getChat().addRecentChat(normalized);
            handleChatInput(message, false);
            input.setValue("");
            if (closeOnSubmit) onClose();
            else minecraft.gui.hud.getChat().resetChatScroll();
        })) cir.setReturnValue(true);
    }

    @Inject(method = {"onEdited", "removed"}, at = @At("HEAD"))
    private void vibe$cancelTranslation(CallbackInfo ci) {
        if (vibe$translation != null) vibe$translation.invalidate();
    }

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
