package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ChatActions;
import dev.vibe.fabric.screen.HudOverlays;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(targets = {
        "net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess",
        "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"
})
abstract class ChatHudTextMixin {
    @ModifyArgs(method = "handleMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/ActiveTextCollector;accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V"))
    private void vibe$chatAppearance(Args args) {
        FormattedCharSequence text = args.get(4);
        if (!HudOverlays.active(VibeFabric.HUD.chat)) {
            args.set(4, dev.vibe.fabric.screen.VibeChat.animate(text));
            return;
        }
        var parameters = (net.minecraft.client.gui.ActiveTextCollector.Parameters)args.get(3);
        args.set(3, parameters.withOpacity(HudOverlays.chatTextOpacity(parameters.opacity())));
        args.set(4, dev.vibe.fabric.screen.VibeChat.animate(HudOverlays.chatText(text)));
    }
}

@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$AlphaCalculator")
interface ChatHudFadeMixin {
    @Inject(method = "lambda$timeBased$0", at = @At("HEAD"), cancellable = true)
    private static void vibe$customChatFade(int tick, GuiMessage.Line line, CallbackInfoReturnable<Float> cir) {
        if (HudOverlays.active(VibeFabric.HUD.chat)) cir.setReturnValue(HudOverlays.chatFade(tick - line.addedTime()));
    }
}

@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$1")
abstract class ChatHudRowMixin {
    @WrapOperation(method = "accept", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;handleTag(IIIIFLnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private void vibe$chatMarker(ChatComponent.ChatGraphicsAccess graphics, int left, int top, int right, int bottom,
                                 float opacity, GuiMessageTag tag, Operation<Void> draw) {
        if (!HudOverlays.active(VibeFabric.HUD.chat)) draw.call(graphics, left, top, right, bottom, opacity, tag);
    }

    @Inject(method = "accept", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;handleMessage(IFLnet/minecraft/util/FormattedCharSequence;)Z"))
    private void vibe$captureRow(GuiMessage.Line line, int index, float alpha, CallbackInfo ci,
                                @Local(index = 4) int bottom, @Local(index = 5) int top) {
        ChatActions.row(line, top, bottom);
    }
}
