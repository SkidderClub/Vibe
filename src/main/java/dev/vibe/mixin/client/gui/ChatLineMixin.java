package dev.vibe.mixin.client.gui;

import dev.vibe.hud.ChatActions;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: the {@code ChatLine.<init>} redirect of {@code HudChatTransformer}.
 *
 * <p>The custom chat rows need the untranslated root component an action belongs to. Hooking the
 * constructor keeps that association on the object that owns it, instead of redirecting the one
 * allocation site vanilla happens to use today.
 */
@Mixin(ChatLine.class)
public abstract class ChatLineMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void vibe$trackComponent(int updateCounter, IChatComponent component, int id, CallbackInfo ci) {
        ChatActions.track(this, component);
    }
}
