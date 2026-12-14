package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatComponent.class)
abstract class ChatHudMixin {
    @ModifyVariable(method = "addMessageToDisplayQueue", at = @At("HEAD"), argsOnly = true)
    private GuiMessage vibe$protectDisplayMessage(GuiMessage message) {
        var content = VibeFabric.MODULES.nameProtect.protect(Minecraft.getInstance(), message.content(), true);
        return content == message.content() ? message
                : new GuiMessage(message.addedTime(), content, message.signature(), message.source(), message.tag());
    }

    @WrapMethod(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V")
    private void vibe$chat(GuiGraphicsExtractor graphics, Font font, int tick, ChatComponent.DisplayMode mode,
                           boolean insertion, Operation<Void> original) {
        if (!HudOverlays.active(VibeFabric.HUD.chat)) {
            original.call(graphics, font, tick, mode, insertion);
            return;
        }
        HudOverlays.beginChat(graphics);
        try {
            original.call(graphics, font, tick, mode, insertion);
        } finally {
            HudOverlays.endChatRows();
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
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return matrix -> {
            HudOverlays.chatPosition(matrix, height);
            transform.accept(matrix);
        };
    }

    @Inject(method = "getWidth()I", at = @At("HEAD"), cancellable = true)
    private void vibe$chatWidth(CallbackInfoReturnable<Integer> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(Math.max(24,
                Math.min(HudOverlays.chatWidth() - 12, Minecraft.getInstance().getWindow().getGuiScaledWidth() - 12)));
    }

    @Inject(method = "getHeight()I", at = @At("HEAD"), cancellable = true)
    private void vibe$chatHeight(CallbackInfoReturnable<Integer> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(Math.max(16,
                Math.min(HudOverlays.chatHeight() - 12, Minecraft.getInstance().getWindow().getGuiScaledHeight() - 48)));
    }

    @Inject(method = "getLineHeight", at = @At("HEAD"), cancellable = true)
    private void vibe$chatLineHeight(CallbackInfoReturnable<Integer> cir) {
        if (VibeFabric.HUD.chat.enabled()) cir.setReturnValue(HudOverlays.chatLineHeight());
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
