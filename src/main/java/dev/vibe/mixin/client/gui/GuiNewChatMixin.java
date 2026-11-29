package dev.vibe.mixin.client.gui;

import dev.vibe.hud.HudChat;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: the GuiNewChat half of {@code HudChatTransformer}.
 *
 * <p>Only geometry, hit testing and the history cap change; vanilla keeps the message list,
 * wrapping and click actions.
 */
@Mixin(GuiNewChat.class)
public abstract class GuiNewChatMixin {

    @Inject(method = "getChatWidth", at = @At("RETURN"), cancellable = true)
    private void vibe$chatWidth(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(HudChat.width(cir.getReturnValue()));
    }

    @Inject(method = "getChatScale", at = @At("RETURN"), cancellable = true)
    private void vibe$chatScale(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(HudChat.scale(cir.getReturnValue()));
    }

    @Inject(method = "getLineCount", at = @At("RETURN"), cancellable = true)
    private void vibe$chatLines(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(HudChat.lines(cir.getReturnValue()));
    }

    /** The whole body is replaced: hit testing belongs to the custom layout. */
    @Inject(method = "getChatComponent", at = @At("HEAD"), cancellable = true)
    private void vibe$chatHitTest(int mouseX, int mouseY, CallbackInfoReturnable<IChatComponent> cir) {
        cir.setReturnValue((IChatComponent) HudChat.component(this, mouseX, mouseY));
    }

    @ModifyConstant(method = "setChatLine", constant = @Constant(intValue = 100))
    private int vibe$historyLimit(int original) {
        return HudChat.historyLimit(original);
    }
}
