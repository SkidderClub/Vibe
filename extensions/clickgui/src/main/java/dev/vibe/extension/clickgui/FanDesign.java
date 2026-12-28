package dev.vibe.extension.clickgui;

import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class FanDesign extends PanelDesign {
    FanDesign() { super(Glass.Theme.FAN, 0xf2202230, BORDER, TEXT, 0xff5865f2); }

    @Override public int columnRadius() { return 7; }
    @Override public boolean popupChoices() { return true; }
    @Override public void background(GuiGraphicsExtractor g, int width, int height) { fill(g, 0, 0, width, height, 0x660f1121); }

    @Override protected void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        boolean closed = detail.equals("+");
        g.enableScissor(x, y, x + w, y + h);
        roundedDown(g, x, y, w, h + (closed ? 0 : 7), 7, 0xff34385c, 0xff2d3150);
        g.disableScissor();
        Glass.round(g, x + 8, y + 6, 3, 13, 2, tint);
        left(g, settingFont(), title, x + 16, y, w - 21, h, text);
        chevron(g, x + w - 13, y + h / 2f, !closed, muted);
    }

    @Override protected void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h, float enabled, boolean hot, int tint) {
        int tile = hot ? 0xff363d57 : 0xff292c3d;
        HudPrimitives.roundedGradient(g, x + 4, y + 1, w - 8, h - 2, 4, mix(tile, tint, enabled * .72f), mix(tile, 0xff383e7b, enabled));
        if (enabled > .02f) fill(g, x + 6, y + 5, 2, h - 10, alpha(tint, Math.round(255 * enabled)));
        settingFont().scroll(g, label, x + 12, y, w - 12 - (detail.isEmpty() ? 5 : 17), h, text, false);
        rowArrow(g, detail, x, y, w, h);
    }

    @Override public void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) { Glass.round(g, x, y, w, h, 5, 0xff232637); }
}
