package dev.vibe.mixin.client.gui;

import dev.vibe.command.VibeChatGui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Routes local command suggestions through the vanilla tab-completion cycle. */
@Mixin(GuiChat.class)
public abstract class GuiChatMixin {

    /** Dot commands answer locally before the completion request is sent. */
    @Redirect(
            method = "sendAutocompleteRequest",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/network/NetHandlerPlayClient;addToSendQueue(Lnet/minecraft/network/Packet;)V"))
    private void vibe$sendAutocomplete(NetHandlerPlayClient handler, Packet packet) {
        VibeChatGui.sendAutocomplete(handler, packet, this);
    }

    /** The word-parse that seeds vanilla's cycle is replaced so local candidates win. */
    @Redirect(
            method = "autocompletePlayerNames",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiTextField;func_146197_a(IIZ)I"))
    private int vibe$completionStart(GuiTextField field, int words, int position, boolean skipSpaces) {
        return VibeChatGui.completionStart(field, words, position, skipSpaces, this);
    }

    @Redirect(
            method = "onAutocompleteResponse",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiTextField;func_146197_a(IIZ)I"))
    private int vibe$responseStart(GuiTextField field, int words, int position, boolean skipSpaces) {
        return VibeChatGui.completionStart(field, words, position, skipSpaces, this);
    }

    @Redirect(
            method = "onAutocompleteResponse",
            at = @At(value = "INVOKE", target = "Ljava/lang/String;substring(I)Ljava/lang/String;", remap = false))
    private String vibe$completionPrefix(String text, int start) {
        return VibeChatGui.completionPrefix(text, start, this);
    }
}
