package dev.vibe.mixin.client.gui;

import dev.vibe.command.VibeChatGui;
import dev.vibe.hud.HudChat;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Was: the GuiChat half of {@code HudChatTransformer}.
 *
 * <p>Vanilla samples the raw LWJGL pointer in {@code mouseClicked}; the custom layout needs the
 * value in its own coordinate space, so the two reads are rerouted.
 */
@Mixin(GuiChat.class)
public abstract class GuiChatMixin {

    /**
     * The custom layout hit-tests in raw display pixels; vanilla re-samples the pointer here.
     * A redirect may not read the redirected call's result, so the sample is repeated in place.
     */
    @Redirect(
            method = "mouseClicked",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getX()I"))
    private int vibe$mouseX() {
        return HudChat.mouseX(Mouse.getX());
    }

    @Redirect(
            method = "mouseClicked",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getY()I"))
    private int vibe$mouseY() {
        return HudChat.mouseY(Mouse.getY());
    }

    // ------------------------------------------------------------------ dot-command completion

    /** Dot commands answer locally, so the outgoing C01 is routed before it hits the network. */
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
            at = @At(value = "INVOKE", target = "Ljava/lang/String;substring(I)Ljava/lang/String;"))
    private String vibe$completionPrefix(String text, int start) {
        return VibeChatGui.completionPrefix(text, start, this);
    }
}
