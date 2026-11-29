package dev.vibe.mixin.client.gui;

import dev.vibe.chat.ClientChatRenderer;
import dev.vibe.hud.ContainerThemes;
import dev.vibe.hud.HudFontFilter;
import dev.vibe.hud.NameProtectRenderer;
import dev.vibe.language.LanguageManager;
import dev.vibe.ui.ScriptTextRenderer;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: {@code FontLocalizationTransformer}.
 *
 * <p>Every entry point that accepts a {@code String} routes it through the Vibe catalog, exactly
 * like the transformer did at instruction 0 of each method. Nested calls translate again, which is
 * what the transformer did too, so the two stay byte-for-byte equivalent in behaviour.
 */
@Mixin(FontRenderer.class)
public abstract class FontRendererMixin {

    private static final int UNHANDLED = Integer.MIN_VALUE;

    // ------------------------------------------------------------------ catalog lookups

    @ModifyVariable(method = "drawStringWithShadow", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeDrawShadow(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "drawString(Ljava/lang/String;III)I", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeDrawInt(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeDraw(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "renderString", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeRender(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "renderStringAligned", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeAligned(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "renderStringAtPos", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeAtPos(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "renderSplitString", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeSplit(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "bidiReorder", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeBidi(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "trimStringNewline", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeNewline(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "getStringWidth", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeWidth(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "trimStringToWidth(Ljava/lang/String;I)Ljava/lang/String;", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeTrim(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "trimStringToWidth(Ljava/lang/String;IZ)Ljava/lang/String;", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeTrimReverse(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "sizeStringToWidth", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeSize(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "splitStringWidth", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeSplitWidth(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "listFormattedStringToWidth", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeList(String text) { return LanguageManager.translate(text); }

    @ModifyVariable(method = "drawSplitString", at = @At("HEAD"), argsOnly = true)
    private String vibe$localizeDrawSplit(String text) { return LanguageManager.translate(text); }

    // ------------------------------------------------------------------ themed label colour

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), index = 4)
    private int vibe$containerColor(int color) { return ContainerThemes.fontColor(color); }

    @ModifyVariable(method = "renderString", at = @At("HEAD"), index = 4)
    private int vibe$containerColorRender(int color) { return ContainerThemes.fontColor(color); }

    // ------------------------------------------------------------------ dedicated script fonts

    @Inject(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), cancellable = true)
    private void vibe$scriptFont(String text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        int width = ScriptTextRenderer.draw(this, text, x, y, color, shadow);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    @Inject(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), cancellable = true)
    private void vibe$chatFont(String text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        int width = ClientChatRenderer.draw(this, text, x, y, color, shadow);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    @Inject(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), cancellable = true)
    private void vibe$nameProtect(String text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        int width = NameProtectRenderer.draw(this, text, x, y, color, shadow);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    @Inject(method = "renderString", at = @At("HEAD"), cancellable = true)
    private void vibe$scriptFontNative(String text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        int width = ScriptTextRenderer.draw(this, text, x, y, color, shadow);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    @Inject(method = "renderString", at = @At("HEAD"), cancellable = true)
    private void vibe$chatFontNative(String text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        int width = ClientChatRenderer.draw(this, text, x, y, color, shadow);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    @Inject(method = "renderString", at = @At("HEAD"), cancellable = true)
    private void vibe$nameProtectNative(String text, float x, float y, int color, boolean shadow,
            CallbackInfoReturnable<Integer> cir) {
        int width = NameProtectRenderer.draw(this, text, x, y, color, shadow);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    /** Script text has its own metrics; the vanilla width is meaningless for it. */
    @Inject(method = "getStringWidth", at = @At("HEAD"), cancellable = true)
    private void vibe$scriptWidth(String text, CallbackInfoReturnable<Integer> cir) {
        int width = ScriptTextRenderer.width(text);
        if (width != UNHANDLED) cir.setReturnValue(width);
    }

    // ------------------------------------------------------------------ font atlas

    @Redirect(
            method = "bindTexture",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V"))
    private void vibe$filteredAtlas(TextureManager manager, ResourceLocation location) {
        HudFontFilter.bind(manager, location);
    }
}
