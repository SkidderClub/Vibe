package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ThemedContainers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class ContainerPaintMixin {
    @Inject(method = "blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void vibe$containerBackground(GuiPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                                          int w, int h, int sw, int sh, CallbackInfo ci) {
        if (ThemedContainers.backdrop((GuiGraphicsExtractor)(Object)this, pipeline, texture, x, y, u, v, w, h, sw, sh)) ci.cancel();
    }

    @Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("HEAD"), cancellable = true)
    private void vibe$inventoryEffect(GuiPipeline pipeline, Identifier sprite, int x, int y, int w, int h, CallbackInfo ci) {
        if (ThemedContainers.effectBackdrop((GuiGraphicsExtractor)(Object)this, sprite, x, y, w, h)) ci.cancel();
    }

    @ModifyVariable(method = {"text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V",
            "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V"},
            at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private int vibe$containerLabel(int color) { return ThemedContainers.textColor(color); }
}
