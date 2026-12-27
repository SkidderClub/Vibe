package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.VoiceMenus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs before the Wii lettering in ChatGuiFillMixin, which darkens the light text this produces. */
@Mixin(value = GuiGraphicsExtractor.class, priority = 900)
abstract class VoiceMenuPaintMixin {
    private static final String SPRITE = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V";

    @Inject(method = "blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V", at = @At("HEAD"), cancellable = true)
    private void vibe$voiceWindow(GuiPipeline pipeline, Identifier texture, int x, int y, float u, float v, int w, int h, int sw, int sh, CallbackInfo ci) {
        if (VoiceMenus.texture((GuiGraphicsExtractor)(Object)this, texture, x, y, w, h)) ci.cancel();
    }

    @Inject(method = SPRITE, at = @At("HEAD"), cancellable = true)
    private void vibe$voiceWidget(GuiPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, CallbackInfo ci) {
        if (VoiceMenus.sprite((GuiGraphicsExtractor)(Object)this, sprite, x, y, w, h)) ci.cancel();
    }

    @Inject(method = "fill(IIIII)V", at = @At("HEAD"), cancellable = true)
    private void vibe$voiceRow(int left, int top, int right, int bottom, int color, CallbackInfo ci) {
        if (VoiceMenus.row((GuiGraphicsExtractor)(Object)this, left, top, right, bottom, color)) ci.cancel();
    }

    @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int vibe$voiceText(int color) { return VoiceMenus.text(color); }
}
