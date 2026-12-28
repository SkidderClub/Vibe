package dev.vibe.extension.clickgui;

import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Rows of dropdown panels in the shared dark tones. */
abstract class PanelDesign extends ClickThemeDesign {
    PanelDesign(Glass.Theme theme, int surface, int border, int text, int accent) {
        super(theme, Layout.DROPDOWN, surface, 0xff1b1b1e, border, text, 0xffa4a4ab, accent);
    }

    static final int BORDER = 0xff28272a, TEXT = 0xfff0f1f5;

    static void roundedDown(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int top, int bottom) {
        g.pose().pushMatrix().translate(x + w, y).rotate((float)(Math.PI / 2));
        HudPrimitives.roundedGradient(g, 0, 0, h, w, radius, top, bottom);
        g.pose().popMatrix();
    }

    /** The name of a module, with room for the arrow on its right. */
    final void rowText(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h, int color, boolean rightAligned) {
        settingFont().scroll(g, label, x, y, w - (detail.isEmpty() ? rightAligned ? 6 : 5 : rightAligned ? 16 : 17), h, color, rightAligned);
        rowArrow(g, detail, x, y, w, h);
    }

    @Override public int settingHeight(dev.vibe.fabric.module.Modules.Option option, int fallback) {
        return option.numeric() || option.editableText() ? 32 : 22;
    }
    @Override public int choiceHeight(dev.vibe.fabric.module.Modules.Option option, int fallback) { return option.multi() ? 18 : 20; }
    @Override protected void paintToggle(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, boolean on, float animation, int tint, String group) {
        toggle(g, x, y, w, h, animation, tint);
    }
}
