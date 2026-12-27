package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.ClickThemeDesign.mix;
import static dev.vibe.fabric.screen.LegacyMenuPaint.espBox;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class PhantomStyle extends PanelStyle {
    private final int panel = VibeFabric.MODULES.phantomPanel.argb();
    private final int ink = VibeFabric.MODULES.phantomText.argb();
    private final boolean light = (panel >> 16 & 255) * 3 + (panel >> 8 & 255) * 6 + (panel & 255) > 1350;
    private final int quiet = light ? 0xff434347 : mix(panel, ink, .6f);

    PhantomStyle(int width) {
        super(width, VibeFabric.MODULES.phantomAccent.argb(), 26, 28, 4, 14, 12.8f, 12);
    }

    static List<String> categories() {
        var groups = new ArrayList<>(Modules.CATEGORIES);
        groups.remove("Client");
        groups.addFirst("Client");
        return groups;
    }

    static void themeIcon(GuiGraphicsExtractor g, int x, int y, int side) {
        int tint = 0xffd0d0d0;
        g.pose().pushMatrix().translate(x, y).scale(side / 40f);
        espBox(g, 9, 10, 18, 18, 3, 2, 0, tint);
        HudPrimitives.line(g, 13, 14, 20, 21, 2f, tint);
        g.fill(19, 16, 21, 22, tint);
        g.fill(15, 20, 21, 22, tint);
        box(g, 20, 21, 14, 13, 2, 0xff141416);
        box(g, 22, 23, 10, 9, 2, tint);
        g.pose().popMatrix();
    }

    void tooltip(GuiGraphicsExtractor g, String text) {
        var lines = body.wrap(text, panelWidth - 2 * pad);
        int w = Math.min(panelWidth, 2 * pad + (int)Math.ceil(lines.stream().mapToDouble(body::width).max().orElse(0)));
        int line = px(21), h = line * lines.size() + 2 * pad;
        int x = Math.clamp(g.mouseX() + pad, 0, Math.max(0, g.guiWidth() - w));
        int y = Math.clamp(g.mouseY() + pad, 0, Math.max(0, g.guiHeight() - h));
        g.nextStratum();
        box(g, x, y, w, h, 2 * scale, 0xee000000);
        for (String value : lines) {
            body.aligned(g, value, x + pad, y + pad + line / 2f, 0xfff4f4f4);
            y += line;
        }
    }

    @Override ModuleHint.Look hint() { return hint(0xff0c0b11, 4, iconTint); }

    @Override void surface(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focus) {
        for (int i = 3; i >= 1; i--) {
            float r = i * 1.5f * scale;
            box(g, x - r, y - r + 2 * scale, w + r * 2, h + r * 2, 6 * scale + r, 0x30000000);
        }
        box(g, x, y, w, h, 5 * scale, panel);
        if (focus) espBox(g, x, y, w, h, 5 * scale, scale, 0, 0x55ffffff);
    }

    @Override void heading(GuiGraphicsExtractor g, String name, String icon, int x, int y, boolean closed, boolean hot) {
        if (light || hot) box(g, x, y, panelWidth, header, 4 * scale, light ? 0x59000000 : 0x18ffffff);
        center(g, title, name, x, y, panelWidth, header, ink, true);
        arrow(g, x + panelWidth - 14 * scale, y + header * .5f, !closed, ink);
    }

    private void arrow(GuiGraphicsExtractor g, float x, float y, boolean down, int color) {
        float rise = (down ? 2 : -2) * scale;
        float weight = Math.max(1f / net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale(), 1.4f * scale);
        HudPrimitives.line(g, x - 5 * scale, y - rise, x, y + rise, weight, color);
        HudPrimitives.line(g, x, y + rise, x + 5 * scale, y - rise, weight, color);
    }

    private void center(GuiGraphicsExtractor g, LegacyMenuFont font, String text, int x, int y, int w, int h,
                        int color, boolean shadow) {
        if (shadow) font.centered(g, text, x + .8f * scale, y + 1.4f * scale, w, h, 0xcb000000);
        font.centered(g, text, x, y, w, h, color);
    }

    private void highlight(GuiGraphicsExtractor g, float x, float y, float w, float h, float on) {
        if (on <= .001f || w <= 0) return;
        int tint = ClickThemeDesign.alpha(accent, Math.round(255 * on));
        LegacyMenuPaint.phantom(g, x, y, w, h, tint, VibeFabric.MODULES.phantomGlow.decimal(), false);
    }

    @Override void module(GuiGraphicsExtractor g, int x, int y, int w, String name, String key,
                          boolean settings, boolean expanded, boolean hot, float on) {
        float top = y + 1.5f * scale, height = row - 3 * scale;
        if (light) box(g, x, top, w, height, 2 * scale, 0xffffffff);
        else espBox(g, x, top, w, height, 2 * scale, .85f * scale, 0, 0x16ffffff);
        highlight(g, x, top, w, height, on);
        if (hot) box(g, x, top, w, height, 2 * scale, light ? 0x16000000 : 0x18ffffff);
        int color = hot && !light ? ink : mix(quiet, ink, on);
        int room = w - px(settings ? 37 : 8);
        String suffix = key.isEmpty() ? "" : " [" + key + "]";
        String text = body.fit(name, Math.max(1, room - (int)Math.ceil(body.width(suffix)))) + suffix;
        center(g, body, body.fit(text, room), x, y, w, row, color, on > .4f || hot);
        if (settings) arrow(g, x + 11 * scale, y + row * .5f, expanded,
                expanded || hot ? color : ClickThemeDesign.alpha(color, 120));
    }

    void choice(GuiGraphicsExtractor g, int x, int y, int w, int h, String text, boolean selected, boolean hot) {
        if (selected) highlight(g, x, y + scale, w, h - 2 * scale, 1);
        if (hot) box(g, x, y, w, h, scale, 0x20ffffff);
        center(g, small, small.fit(text, w - pad), x, y, w, h, selected ? ink : quiet, selected);
    }

    @Override void setting(GuiGraphicsExtractor g, Option option, int x, int y, int w, int h,
                           boolean expanded, boolean hot, float on) {
        float cy = y + h * .5f;
        int color = hot && !light ? ink : quiet;
        String label = option.label().replaceFirst("^Phantom ", "");
        if (option.numeric()) {
            String value = option.display().replace(" – ", "–");
            String suffix = ": " + value;
            String caption = small.fit(label, Math.max(1, w - (int)Math.ceil(small.width(suffix)))) + suffix;
            center(g, small, small.fit(caption, w), x, y, w, px(22), color, false);
            float start = x + pad, length = w - pad * 2;
            double span = Math.max(.000001, option.maximum() - option.minimum());
            float a = option.ranged() ? (float)((option.lower() - option.minimum()) / span) : 0;
            float b = (float)((option.upper() - option.minimum()) / span);
            float track = y + h - px(10) - 4.5f * scale;
            box(g, start, track, length, 9 * scale, scale, light ? 0x44000000 : 0xff101013);
            highlight(g, start + a * length, track, Math.max(2 * scale, length * (b - a)), 9 * scale, 1);
        } else if (ClickGui.isSwitch(option)) {
            float side = 21 * scale;
            box(g, x, cy - side / 2, side, side, 2 * scale, light ? 0x26000000 : 0xff17171a);
            highlight(g, x, cy - side / 2, side, side, on);
            if (on > .01f) {
                int check = ClickThemeDesign.alpha(ink, Math.round(255 * on));
                HudPrimitives.line(g, x + 4 * scale, cy, x + 9 * scale, cy + 5 * scale, 2.4f * scale, check);
                HudPrimitives.line(g, x + 9 * scale, cy + 5 * scale, x + 17 * scale, cy - 6 * scale, 2.4f * scale, check);
            }
            label = ClickGui.keyed(small, label, option, null, w - px(29));
            small.aligned(g, small.fit(label, w - px(29)), x + 28 * scale, cy, light ? quiet : ink);
        } else if (option.color()) {
            highlight(g, x, y + scale, w, h - 2 * scale, 1);
            center(g, small, small.fit(label, w - px(48)), x, y, w, h, ink, true);
            box(g, x + 3 * scale, cy - 7 * scale, 14 * scale, 14 * scale, 7 * scale, ink);
            box(g, x + 3 * scale, cy - 7 * scale, 7 * scale, 7 * scale, scale, accent);
            box(g, x + w - 21 * scale, cy - 9 * scale, 18 * scale, 18 * scale, 2 * scale, option.argb());
        } else {
            int room = w - px(24);
            String detail = option == VibeFabric.MODULES.theme ? "Theme" : label;
            String selection = option.display();
            if (small.width(detail + ": " + selection) <= room) detail += ": " + selection;
            else if (!option.multi()) detail = selection;
            detail = ClickGui.keyed(small, detail, option, null, room);
            center(g, small, small.fit(detail, room), x, y, w, h, light ? quiet : ink, false);
            arrow(g, x + w - 9 * scale, cy, !expanded, color);
        }
    }
}
