package dev.vibe.fabric.voice.mixin;

import dev.vibe.fabric.screen.VoiceMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.gui.VoiceChatScreenBase", remap = false)
abstract class VoiceScreenMixin {
    @Shadow protected int guiLeft, guiTop, xSize, ySize;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void vibe$panel(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        VoiceMenus.panel(graphics, guiLeft, guiTop, xSize, ySize);
    }
}
