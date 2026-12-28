package dev.vibe.extension.clickgui;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.fabric.screen.ToolScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class DiabloDesign extends PanelDesign {
    private static final LegacyMenuFont LABEL = LegacyMenuFont.asset("diablo/sfregular.ttf", 9);
    private static final LegacyMenuFont ICONS = LegacyMenuFont.asset(DiabloDesign.class, "diablo/guiicons.ttf", 12);
    private static final LegacyMenuFont CHECK = LegacyMenuFont.asset(DiabloDesign.class, "diablo/checkmark.ttf", 10);

    DiabloDesign() { super(Glass.Theme.DIABLO, 0xff131313, BORDER, TEXT, 0xffa2bd68); }

    @Override public int groupAccent(String group) {
        return switch (group) {
            case "Combat" -> 0xff8059b2;
            case "Movement" -> 0xff5977b2;
            case "World" -> 0xff59a4b2;
            case "SMP" -> 0xffb27859;
            case "Crystal PVP" -> 0xff6b6b78;
            case "Visual" -> 0xff595eb2;
            default -> 0xff9a59b2;
        };
    }

    @Override public int columnWidth(int viewport, int categories) { return 100; }
    @Override public int columnGap() { return 5; }
    @Override public int headerHeight() { return 15; }
    @Override public int rowHeight() { return 17; }
    @Override public int columnRadius() { return 5; }
    @Override public int firstColumn(int viewport, int content) { return 10; }
    @Override public int columnTop(int height) { return 5; }
    @Override public int columnFooter() { return 2; }
    @Override public int settingInset() { return 0; }
    @Override public boolean expandArrows() { return false; }
    @Override public boolean compactBars() { return true; }
    @Override public boolean cyclesChoices() { return true; }
    @Override public int settingHeight(Option option, int fallback) { return option.numeric() ? 12 : option.editableText() ? 24 : 15; }
    @Override public int choiceHeight(Option option, int fallback) { return option.multi() ? 17 : 20; }
    @Override public LegacyMenuFont settingFont() { return LABEL; }

    @Override public void addControls(ClickGui gui) {
        gui.button("Configs", gui.width - 205, gui.height - 25, 197, 20, () -> Minecraft.getInstance().gui.setScreen(new ToolScreen.Profiles(gui)));
    }

    @Override public void background(GuiGraphicsExtractor g, int width, int height) { g.fillGradient(0, 0, width, height, 0x990e0e0e, 0); }

    @Override public void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        Glass.round(g, x, y, w, h, 5, groupAccent(category));
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 4, surface);
    }

    @Override protected void columnHeader(GuiGraphicsExtractor g, String title, String detail, int x, int y, int w, int h, int tint, String group) {
        g.enableScissor(x, y, x + w, y + h);
        Glass.round(g, x, y, w, h + (detail.equals("+") ? 0 : 5), 5, tint);
        g.disableScissor();
        if (symbol(group) != null) drawSymbol(g, group, x + 2, y + (h - 12) / 2, 12, text);
        else {
            String icon = switch (group) {
                case "Combat" -> "c";
                case "Movement" -> "n";
                case "Visual" -> "i";
                case "World" -> "p";
                default -> "e";
            };
            centered(g, ICONS, icon, x + 1, y, 15, h, text);
        }
        left(g, LABEL, title, x + 16, y, w - 21, h, text);
    }

    @Override protected void columnRow(GuiGraphicsExtractor g, String label, String detail, int x, int y, int w, int h, float enabled, boolean hot, int tint) {
        fill(g, x, y, w, h, mix(hot ? 0xff1c1c1c : 0xff1a1a1a, tint, enabled));
        LABEL.scroll(g, label, x + 3, y, w - 3 - (detail.isEmpty() ? 5 : 17), h, mix(0xffaaaab0, text, enabled), false);
    }

    @Override public void settingBlock(GuiGraphicsExtractor g, int x, int y, int w, int h) { fill(g, x, y, w, h, 0xff252525); }

    @Override protected void paintToggle(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, boolean on, float animation, int tint, String group) {
        int size = Math.min(h, w);
        fill(g, x, y, size, size, 0xff434343);
        fill(g, x + 1, y + 1, size - 2, size - 2, 0xff232323);
        if (on) centered(g, CHECK, "a", x - 1, y, size + 2, size, text);
    }

    @Override public boolean gauge(GuiGraphicsExtractor g, ClickGui.Gauge gauge, int lower, int upper, int accent) {
        int x = gauge.left(), y = gauge.rowY(), w = gauge.right() - x, h = gauge.rowHeight();
        fill(g, x, y, w, h, 0xff252525);
        fill(g, x + lower, y, upper - lower, h, mix(accent, 0xff000000, .3f));
        String value = gauge.option().display();
        int valueW = Math.min(w * 45 / 100, (int)Math.ceil(LABEL.width(value)));
        LABEL.scroll(g, gauge.option().label(), x + 3, y, w - valueW - 9, h, text, false);
        LABEL.scroll(g, value, gauge.right() - valueW - 3, y, valueW, h, text, true);
        return true;
    }
}
