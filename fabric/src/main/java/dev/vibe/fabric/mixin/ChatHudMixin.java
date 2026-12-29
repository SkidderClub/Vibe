package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ChatActions;
import dev.vibe.fabric.screen.HudOverlays;
import dev.vibe.fabric.screen.MenuScale;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatComponent.class)
abstract class ChatHudMixin implements ChatActions.Access {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow public abstract void scrollChat(int distance);
    @Shadow protected abstract int getWidth();
    @Shadow protected abstract double getScale();

    @Shadow private void addMessage(Component content, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag) { }

    /** Wrapping a line can upload a glyph, which aborts the game outside the render thread. Simple Voice Chat reports a missing microphone from its own. */
    @Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
    private void vibe$renderThread(Component content, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.isSameThread()) return;
        client.execute(() -> addMessage(content, signature, source, tag));
        ci.cancel();
    }

    @Override public int vibe$lineWidth() {
        return (int)Math.floor(getWidth() / getScale());
    }

    @WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
    private List<net.minecraft.util.FormattedCharSequence> vibe$protectDisplayMessage(GuiMessage message, Font font, int width,
                                                                                    Operation<List<net.minecraft.util.FormattedCharSequence>> split) {
        var content = VibeFabric.MODULES.nameProtect.protect(Minecraft.getInstance(), message.content(), true);
        var display = content == message.content() ? message
                : new GuiMessage(message.addedTime(), content, message.signature(), message.source(), message.tag());
        return split.call(display, font, width);
    }

    @Override public boolean vibe$remove(GuiMessage.Line line, boolean single) {
        if (trimmedMessages.stream().noneMatch(entry -> entry == line)) return false;
        if (single) trimmedMessages.removeIf(entry -> entry == line);
        else {
            trimmedMessages.removeIf(entry -> entry.parent() == line.parent());
            allMessages.removeIf(entry -> entry == line.parent());
        }
        scrollChat(0);
        return true;
    }

    @WrapMethod(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V")
    private void vibe$chat(GuiGraphicsExtractor graphics, Font font, int tick, ChatComponent.DisplayMode mode,
                           boolean insertion, Operation<Void> original) {
        boolean custom = HudOverlays.active(VibeFabric.HUD.chat);
        boolean actions = mode.foreground && Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
        if (custom) HudOverlays.beginChat(graphics);
        if (actions) ChatActions.begin(graphics, (int)Math.ceil(getWidth() / getScale()));
        try {
            original.call(graphics, font, tick, mode, insertion);
        } finally {
            if (custom) HudOverlays.endChatRows();
            if (actions) ChatActions.end();
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;forEachLine(Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;)I",
                    ordinal = 0, shift = At.Shift.AFTER))
    private void vibe$chatPanel(CallbackInfo ci) { HudOverlays.endChatRows(); }

    @ModifyArg(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;updatePose(Ljava/util/function/Consumer;)V",
                    ordinal = 0))
    private Consumer<Matrix3x2f> vibe$chatPosition(Consumer<Matrix3x2f> transform) {
        if (!HudOverlays.active(VibeFabric.HUD.chat)) return transform;
        int height = MenuScale.hudHeight();
        return matrix -> {
            HudOverlays.chatPosition(matrix, height);
            transform.accept(matrix);
        };
    }

    @Inject(method = "getWidth()I", at = @At("HEAD"), cancellable = true)
    private void vibe$chatWidth(CallbackInfoReturnable<Integer> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(Math.max(24,
                Math.min(HudOverlays.chatWidth() - 12, MenuScale.hudWidth() - 12)));
    }

    @Inject(method = "getHeight()I", at = @At("HEAD"), cancellable = true)
    private void vibe$chatHeight(CallbackInfoReturnable<Integer> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(Math.max(16,
                Math.min(HudOverlays.chatHeight() - 12, MenuScale.hudHeight() - 48)));
    }

    @Inject(method = "getLineHeight", at = @At("HEAD"), cancellable = true)
    private void vibe$chatLineHeight(CallbackInfoReturnable<Integer> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(HudOverlays.chatLineHeight());
    }

    @ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At("STORE"), index = 18)
    private int vibe$renderLineHeight(int height) {
        return HudOverlays.active(VibeFabric.HUD.chat) ? HudOverlays.chatLineHeight() : height;
    }

    @ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At("STORE"), index = 19)
    private int vibe$renderLineBaseline(int offset) {
        return HudOverlays.active(VibeFabric.HUD.chat) ? (HudOverlays.chatLineHeight() + 8) / 2 : offset;
    }

    @WrapOperation(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V", ordinal = 2))
    private void vibe$scrollThumb(ChatComponent.ChatGraphicsAccess access, int x, int y, int right, int bottom, int color, Operation<Void> original) {
        if (!HudOverlays.active(VibeFabric.HUD.chat)) original.call(access, x, y, right, bottom, color);
        else if (HudOverlays.chatScrollbar()) original.call(access, x, y, right, bottom, HudOverlays.chatAccent());
    }

    @WrapOperation(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V", ordinal = 3))
    private void vibe$scrollEdge(ChatComponent.ChatGraphicsAccess access, int x, int y, int right, int bottom, int color, Operation<Void> original) {
        if (!HudOverlays.active(VibeFabric.HUD.chat)) original.call(access, x, y, right, bottom, color);
    }

    @Inject(method = "getScale", at = @At("RETURN"), cancellable = true)
    private void vibe$chatScale(CallbackInfoReturnable<Double> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(cir.getReturnValue() * VibeFabric.HUD.chat.scale());
    }

    @ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
    private int vibe$historyLimit(int vanilla) { return HudOverlays.longerHistory() ? 2_000 : vanilla; }
}
