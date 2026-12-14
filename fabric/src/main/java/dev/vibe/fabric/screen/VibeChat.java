package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.awt.Color;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Carries text animation through vanilla's wrapped chat lines. */
public final class VibeChat {
    private static final int PREFIX = 0x01564200, ALIAS = 0x01564e00;

    private VibeChat() {}

    public static MutableComponent tag() {
        var tag = Component.empty();
        for (int i = 0; i < "Vibe".length(); i++) {
            tag.append(Component.literal("Vibe".substring(i, i + 1))
                    .setStyle(aliasGlyph(Style.EMPTY.withColor(0x71dce9), PREFIX, i)));
        }
        return tag;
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

    public static FormattedCharSequence animate(FormattedCharSequence text) {
        long now = System.currentTimeMillis();
        var name = VibeFabric.MODULES.nameProtect;
        return sink -> text.accept((index, style, codepoint) -> {
            Integer marker = style.getShadowColor();
            if (marker != null) {
                int offset = marker & 255;
                if ((marker & ~255) == ALIAS) style = style.withColor(name.style.colorAt(now, offset) & 0xffffff).withShadowColor(0);
                if ((marker & ~255) == PREFIX) {
                    float hue = (now % 6000L) / 6000f + offset * .075f;
                    style = style.withColor(Color.HSBtoRGB(hue, .65f, 1) & 0xffffff).withShadowColor(0);
                }
            }
            return sink.accept(index, style, codepoint);
        });
    }
}
