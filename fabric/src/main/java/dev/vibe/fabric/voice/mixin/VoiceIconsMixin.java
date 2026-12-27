package dev.vibe.fabric.voice.mixin;

import dev.vibe.fabric.screen.HudVoice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.RenderEvents", remap = false)
abstract class VoiceIconsMixin {
    @Inject(method = "onRenderHUD", at = @At("HEAD"), cancellable = true)
    private void vibe$ownIcons(CallbackInfo ci) {
        if (HudVoice.replacesIcons()) ci.cancel();
    }
}
