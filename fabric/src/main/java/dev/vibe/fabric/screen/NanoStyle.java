package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.mix;
import static dev.vibe.fabric.screen.LegacyMenuPaint.espBox;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.ui.render.esp.EspGradient;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class NanoStyle extends PanelStyle {
    private final EspGradient gradient;
    private final int end;

    static int primary() {
        var modules = VibeFabric.MODULES;
        return switch (modules.nanoAccent.value()) {
            case "Custom" -> modules.primaryColor.argb();
            case "Violet" -> 0xff9f09ff;
            default -> 0xff0cf4f7;
        };
    }

    NanoStyle(int width) {
        super(width, primary(), 30, 34, 6, 17, 17.5f, 15);
        var modules = VibeFabric.MODULES;
        end = switch (modules.nanoAccent.value()) {
            case "Custom" -> modules.secondaryColor.argb();
            case "Violet" -> 0xff561ab9;
            default -> 0xff0aa1b7;
        };
        gradient = new EspGradient(accent, end);
    }

    ModuleHint.Look hint() { return hint(0xff16161c, 11, mix(end, TEXT, .35f)); }

    void surface(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focus) {
        float r = Math.min(h * .42f, 14 * scale);
        for (int i = 3; i >= 1; i--) {
            float spread = i * 2.8f * scale;
            box(g, x - spread, y - spread + 2 * scale, w + 2 * spread, h + 2 * spread,
                    r + spread, i == 1 ? 0x24000000 : 0x10000000);
        }
        box(g, x, y, w, h, r, 0xa61b1b22);
        espBox(g, x, y, w, h, r, Math.max(.25f, scale), 0, focus ? iconTint : 0x52d2d2da);
    }

    void heading(GuiGraphicsExtractor g, String name, String icon, int x, int y, boolean closed, boolean hot) {
        float cy = y + header * .5f;
        icon(g, icon, x + px(20), cy, px(18), hot ? TEXT : iconTint);
        title.aligned(g, name, x + px(34), cy, TEXT);
        icon(g, closed ? "right" : "down", x + panelWidth - px(18), cy, px(15), hot ? TEXT : MUTED);
        if (!closed) box(g, x + 2, y + header, panelWidth - 4, Math.max(.25f, scale), 0, 0x22ffffff);
    }

    void module(GuiGraphicsExtractor g, int x, int y, int w, String name, String key,
                boolean settings, boolean expanded, boolean hot, float on) {
        float cy = y + row * .5f;
        if (on > .001f) espBox(g, x, y + scale, w, row - 2 * scale, 7 * scale, 0, 0,
                Math.round(255 * on) << 24, gradient, false);
        if (hot) box(g, x, y + scale, w, row - 2 * scale, 7 * scale, 0x1dffffff);
        int right = x + w - px(10);
        if (settings) {
            icon(g, expanded ? "down" : "right", right - px(2), cy, px(14),
                    hot ? TEXT : mix(0xff71717e, 0xffd5fcff, on));
            right -= px(13);
        }
        float left = x + px(10);
        String bind = key.isEmpty() ? "" : caption.fit("[" + key + "]", w / 3);
        int suffix = bind.isEmpty() ? 0 : (int)Math.ceil(caption.width(bind)) + px(5);
        String label = body.fit(name, (int)(right - left) - suffix);
        // Centre on the whole row, but give way to the arrow when a long name needs the room.
        float total = body.width(label) + suffix;
        left = Math.max(left, Math.min(x + (w - total) / 2, right - total));
        int color = hot ? TEXT : mix(SOFT, TEXT, on);
        body.outlined(g, label, left, cy, color);
        if (!bind.isEmpty()) caption.outlined(g, bind, left + body.width(label) + px(4), cy, color);
    }

    void setting(GuiGraphicsExtractor g, Option option, int x, int y, int w, int h,
                 boolean expanded, boolean hot, float on) {
        float cy = y + h * .5f;
        int right = x + w;
        if (option.numeric()) {
            String value = option.display().replace(" – ", "–");
            int valueW = Math.min(w * 2 / 3, (int)Math.ceil(small.width(value)));
            small.aligned(g, small.fit(option.label(), w - valueW - pad), x, y + row * .46f, hot ? TEXT : SOFT);
            small.aligned(g, small.fit(value, valueW), right - valueW, y + row * .46f, SOFT);
            int start = x + pad, length = w - pad * 2;
            double span = Math.max(.000001, option.maximum() - option.minimum());
            float a = option.ranged() ? (float)((option.lower() - option.minimum()) / span) : 0;
            float b = (float)((option.upper() - option.minimum()) / span);
            float trackY = y + h - px(10), r = 3 * scale;
            box(g, x, trackY - r, w, r * 2, r, 0x25d1d1df);
            float from = option.ranged() ? start + a * length : x, to = start + b * length;
            if (to > from) box(g, from, trackY - r, to - from, r * 2, r, accent);
            if (option.ranged()) dot(g, from, trackY, 6 * scale);
            dot(g, to, trackY, 6 * scale);
            return;
        }
        int labelW;
        if (ClickGui.isSwitch(option)) {
            int width = px(28);
            labelW = w - width - pad;
            float r = 8 * scale;
            box(g, right - width, cy - r, width, 2 * r, r, mix(0xff38383f, accent, on));
            dot(g, right - width + r + (width - 2 * r) * on, cy, 6 * scale);
        } else if (option.color()) {
            int width = px(33);
            labelW = w - width - pad;
            box(g, right - width, cy - px(8), width, px(16), 5 * scale, option.argb());
            espBox(g, right - width, cy - px(8), width, px(16), 5 * scale, Math.max(.25f, scale), 0, 0x70ffffff);
        } else {
            String value = option.display();
            int width = Math.min(w * 55 / 100, (int)Math.ceil(small.width(value)) + px(32));
            labelW = w - width - pad;
            box(g, right - width, cy - 11 * scale, width, 22 * scale, 8 * scale,
                    expanded || hot ? 0xff383841 : 0xce2c2c34);
            small.aligned(g, small.fit(value, width - px(29)), right - width + px(9), cy, iconTint);
            icon(g, expanded ? "right" : "down", right - px(11), cy, px(14), iconTint);
        }
        small.aligned(g, small.fit(ClickGui.keyed(small, option.label(), option, null, labelW), labelW), x, cy, hot || on > .5f ? TEXT : SOFT);
    }

    private void dot(GuiGraphicsExtractor g, float x, float y, float r) {
        box(g, x - r - scale, y - r, 2 * (r + scale), 2 * (r + scale), r + scale, 0x62000000);
        box(g, x - r, y - r, 2 * r, 2 * r, r, TEXT);
    }
}
