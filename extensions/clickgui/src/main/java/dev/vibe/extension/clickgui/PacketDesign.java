package dev.vibe.extension.clickgui;

import dev.vibe.fabric.module.VisualModules;
import dev.vibe.fabric.screen.Glass;
import java.awt.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class PacketDesign extends PanelDesign {
    private final ThemeSettings settings;

    PacketDesign(ThemeSettings settings) {
        super(Glass.Theme.PACKETV3, 0xef1b1b1d, BORDER, TEXT, VisualModules.tint(settings.packetColor.value()));
        this.settings = settings;
    }

    @Override public int columnTop(int height) { return 36; }
    @Override public boolean expandArrows() { return false; }

    @Override public void background(GuiGraphicsExtractor g, int width, int height) { fill(g, 0, 0, width, height, 0x36000000); }

    @Override public void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        glow(g, x, y, w, h, columnRadius(), 12, accent(.5f, y, System.currentTimeMillis()), 53);
        Glass.round(g, x, y, w, h, columnRadius(), surface);
    }

    /** Light around a panel, strongest at its edge. */
    private static void glow(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int spread, int color, int strength) {
        float outer = 0;
        for (int i = spread; i > 0; i--) {
            float edge = 1 - (i - 1f) / spread, level = strength * edge * edge;
            Glass.round(g, x - i, y - i, w + 2 * i, h + 2 * i, radius + i, alpha(color, Math.round(level) - Math.round(outer)));
            outer = level;
        }
    }

    @Override protected void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h, float enabled, boolean hot, int tint) {
        if (enabled > .01f) {
            long now = System.currentTimeMillis();
            gradient(g, x, y, w, h, mix(surface, accent(0, y, now), enabled), mix(surface, accent(1, y, now), enabled));
        } else if (hot) fill(g, x, y, w, h, 0x0cffffff);
        int right = detail.isEmpty() ? 6 : 16;
        settingFont().scroll(g, label, x + 6, y, w - right - 6, h, text, true);
        rowArrow(g, detail, x, y, w, h);
    }

    @Override public void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) { Glass.round(g, x, y, w, h, 5, 0xd5111114); }

    private int accent(float x, int y, long now) {
        int first = VisualModules.tint(settings.packetColor.value());
        double phase = now / 10000.0 * settings.packetSpeed.decimal();
        return switch (settings.packetMode.value()) {
            case "Static" -> first;
            case "Rainbow" -> Color.HSBtoRGB((float)((phase + x * .12 + y * .0004) % 1), .72f, 1);
            default -> mix(first, VisualModules.tint(settings.packetFade.value()),
                    (float)(.5 - .5 * Math.cos(phase * 2 * Math.PI + x * Math.PI + y * .002)));
        };
    }
}
