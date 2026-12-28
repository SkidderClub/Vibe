package dev.vibe.extension.clickgui;

import static dev.vibe.fabric.screen.LegacyMenuFont.BOLD;
import static dev.vibe.fabric.screen.LegacyMenuFont.COMPACT;
import static dev.vibe.fabric.screen.LegacyMenuFont.SMALL;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.ToolScreen;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class XanaxDesign extends ClickThemeDesign {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss z yyyy", Locale.ENGLISH);
    private ClickGui.Area profiles;

    XanaxDesign() { super(Glass.Theme.XANAX, Layout.WINDOW, 0xff141414, 0xff202020, 0xff28272a, 0xfff0f1f5, 0xffa4a4ab, 0xffb7352b); }

    @Override public int frameWidth() { return 536; }
    @Override public int frameHeight() { return 598; }
    @Override public int frameX(int viewport, int width) { return (viewport - width - (viewport > width + 230 ? 230 : 0)) / 2; }
    @Override public boolean stackedSettings() { return true; }
    @Override public boolean popupChoices() { return true; }
    @Override public int settingHeight(Option option, int fallback) { return ClickGui.isSwitch(option) ? 20 : option.ranged() ? 56 : 40; }

    @Override public void build(ClickGui gui) {
        int x = gui.frame.x(), y = gui.frame.y(), w = gui.frame.w();
        gui.label(COMPACT, "Xanax", x + 7, y + 2, 100, 12, accent);
        String timestamp = TIME.format(java.time.ZonedDateTime.now());
        gui.label(COMPACT, "v" + ClickGui.VERSION + " [" + timestamp + "]", x + 7, y + 14, w - 14, 11, text);
        var groups = new ArrayList<>(Modules.CATEGORIES);
        Collections.swap(groups, 1, 2);
        gui.horizontalTabs(groups, x + 6, y + 34, w - 12, 29, true);
        int paneY = y + (gui.frame.h() < 240 ? 69 : 81), margin = w < 400 ? 14 : 24;
        int gap = w < 400 ? 20 : 36, pane = (w - margin * 2 - gap) / 2;
        gui.list = new ClickGui.Area(x + margin, paneY, pane, gui.frame.bottom() - paneY - 22, "Modules");
        gui.inspector = new ClickGui.Area(gui.list.right() + gap, paneY, pane, gui.list.h(), "Settings");
        gui.label(COMPACT, "Modules", gui.list.x() + 7, gui.list.y() - 7, 52, 14, text);
        gui.label(COMPACT, "Settings", gui.inspector.x() + 7, gui.inspector.y() - 7, 51, 14, text);
        List<Module> items = gui.visibleModules();
        gui.chooseValid(items);
        gui.moduleList(items, gui.list.inset(6, 10, 4), 20, true);
        if (gui.selected() != null) gui.settingsPane(gui.selected(), gui.inspector.inset(6, 10, 4), 20, false);
        profiles = null;
        int configX = gui.frame.right() + 32;
        if (gui.width - configX >= 180) {
            profiles = new ClickGui.Area(configX, y + 30, Math.min(198, gui.width - configX - 8), Math.min(240, gui.frame.h() - 37), "Configs");
            gui.label(BOLD, "Configs", profiles.x() + 9, profiles.y() + 7, profiles.w() - 18, 19, text);
            gui.button("Local profiles", profiles.x() + 10, profiles.y() + 32, profiles.w() - 20, 19,
                    () -> Minecraft.getInstance().gui.setScreen(new ToolScreen.Profiles(gui)));
        } else gui.button("Configs", gui.frame.right() - 78, gui.frame.bottom() - 19, 62, 16,
                () -> Minecraft.getInstance().gui.setScreen(new ToolScreen.Profiles(gui)));
    }

    @Override public void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int rail) {
        fill(g, x, y, w, h, 0xff080808);
        fill(g, x + 1, y + 1, w - 2, h - 2, 0xff343434);
        fill(g, x + 3, y + 3, w - 6, h - 6, 0xff202020);
        fill(g, x + 5, y + 30, w - 10, h - 35, surface);
        spectrum(g, x + 7, y + 28, x + w - 7, 1);
    }

    @Override public void details(GuiGraphicsExtractor g, ClickGui gui) {
        pane(g, gui.list);
        pane(g, gui.inspector);
        pane(g, profiles);
    }

    private static void pane(GuiGraphicsExtractor g, ClickGui.Area area) {
        if (area == null) return;
        fill(g, area.x(), area.y(), area.w(), area.h(), 0xff393939);
        fill(g, area.x() + 1, area.y() + 1, area.w() - 2, area.h() - 2, 0xff111111);
    }

    @Override public void button(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
                                 boolean on, boolean hot, float animation, String group) {
        if (role == Role.TOGGLE) checkbox(g, x, y, Math.min(h, w), on, group);
        else if (role == Role.MODULE) {
            if (on || hot) fill(g, x, y, w, h, on ? 0xff1d1a19 : 0xff1a1a1a);
            checkbox(g, x + 7, y + (h - 8) / 2, 8, animation > .5f, group);
            left(g, SMALL, label, x + 24, y, w - 28, h, text);
        } else {
            fill(g, x, y, w, h, on ? 0xff2e2020 : hot ? 0xff252525 : 0xff171717);
            if (on && role == Role.TAB) fill(g, x, y + h - 1, w, 1, accent);
            centered(g, COMPACT, label, x, y, w, h, on || hot ? text : muted);
        }
    }
}
