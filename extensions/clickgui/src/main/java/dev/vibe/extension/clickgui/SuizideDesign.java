package dev.vibe.extension.clickgui;

import dev.vibe.fabric.module.VisualModules;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.ModuleHint;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class SuizideDesign extends PanelDesign {
    private static final int LIGHT_INK = 0xff20272b;
    private final ThemeSettings settings;

    SuizideDesign(ThemeSettings settings) {
        super(Glass.Theme.SUIZIDEX, settings.suizideDark.on() ? 0xf20c0c11 : 0xebedf5f0, BORDER, TEXT, VisualModules.tint(settings.suizideColor.value()));
        this.settings = settings;
    }

    private boolean light() { return !settings.suizideDark.on(); }

    @Override public ModuleHint.Look hint() { return light() ? hint(0xfff4f7f6, LIGHT_INK, 0xff5c686c) : super.hint(); }
    @Override public int columnTop(int height) { return 20; }
    @Override public boolean popupChoices() { return true; }
    @Override public boolean lightPopups() { return light(); }

    @Override public void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        int radius = columnRadius(), header = headerHeight();
        Glass.round(g, x, y, w, h, radius, surface);
        if (!light() || h <= header) return;
        g.enableScissor(x, y + header, x + w, y + h);
        roundedDown(g, x, y, w, h, radius, surface, 0xe5c7ffe6);
        g.disableScissor();
    }

    @Override protected void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        g.enableScissor(x, y, x + w, y + h);
        HudPrimitives.roundedGradient(g, x, y, w, h + (detail.equals("+") ? 0 : columnRadius()), 4, tint, settings.suizideFade.argb());
        g.disableScissor();
        centered(g, dev.vibe.fabric.screen.LegacyMenuFont.BOLD, title, x, y, w, h, text);
    }

    @Override protected void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h, float enabled, boolean hot, int tint) {
        int row = light() ? hot ? 0xfffaffff : 0xf4f0f3f3 : hot ? 0xef30303a : 0xef202027;
        HudPrimitives.roundedGradient(g, x + 4, y + 1, w - 8, h - 3, 5, mix(row, tint, enabled), mix(row, settings.suizideFade.argb(), enabled));
        int right = detail.isEmpty() ? 6 : 16;
        settingFont().scroll(g, label, x + 6, y, w - right - 6, h, light() ? mix(LIGHT_INK, text, enabled) : text, true);
        rowArrow(g, detail, x, y, w, h);
    }

    @Override public void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int first = settings.suizideColor.argb(), last = settings.suizideFade.argb();
        HudPrimitives.roundedGradient(g, x, y, w, h, 6, light() ? first : mix(surface, first, .16f), light() ? last : mix(surface, last, .16f));
    }
}
