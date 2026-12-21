package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.awt.Color;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Carries text animation through vanilla's wrapped chat lines. */
public final class VibeChat {
    private static final int PREFIX = 0x01564200, ALIAS = 0x01564e00;

    private VibeChat() {}

    public static MutableComponent tag() {
        return rainbow("Vibe");
    }

    public static MutableComponent prefix() {
        return Component.empty()
                .append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                .append(tag())
                .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY))
                .withStyle(ChatFormatting.GRAY);
    }

    private static MutableComponent rainbow(String text) {
        var result = Component.empty();
        long now = System.currentTimeMillis();
        for (int i = 0; i < text.length(); i++) {
            result.append(Component.literal(text.substring(i, i + 1))
                    .setStyle(aliasGlyph(Style.EMPTY.withColor(rainbowColor(now, i)), PREFIX, i)));
        }
        return result;
    }

    private static int rainbowColor(long now, int offset) {
        return Color.HSBtoRGB((now % 6000L) / 6000f + offset * .075f, .8f, 1) & 0xffffff;
    }

    private static Style aliasGlyph(Style style, int marker, int index) {
        return style.withShadowColor(marker | Math.min(255, index));
    }

    public static Style aliasGlyph(Style style, int index) {
        return aliasGlyph(style, ALIAS, index);
    }

    static boolean animated(Style style) {
        Integer marker = style.getShadowColor();
        return marker != null && ((marker & ~255) == ALIAS || (marker & ~255) == PREFIX);
    }

    public static boolean prefixGlyph(Style style) {
        Integer marker = style.getShadowColor();
        return marker != null && (marker & ~255) == PREFIX;
    }

    public static FormattedCharSequence animate(FormattedCharSequence text) {
        long now = System.currentTimeMillis();
        var name = VibeFabric.MODULES.nameProtect;
        return sink -> text.accept((index, style, codepoint) -> {
            Integer marker = style.getShadowColor();
            if (marker != null) {
                int offset = marker & 255;
                if ((marker & ~255) == ALIAS) style = style.withColor(name.style.colorAt(now, offset) & 0xffffff).withShadowColor(0);
                if ((marker & ~255) == PREFIX) {
                    style = style.withColor(rainbowColor(now, offset)).withShadowColor(0);
                }
            }
            return sink.accept(index, style, codepoint);
        });
    }
}
