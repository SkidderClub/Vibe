package dev.vibe.extension.clickgui;

import static dev.vibe.fabric.screen.ClickThemeDesign.Role.*;
import static dev.vibe.fabric.screen.LegacyMenuFont.COMPACT;
import static dev.vibe.fabric.screen.LegacyMenuFont.SMALL;
import static dev.vibe.fabric.screen.LegacyMenuFont.SMALL_BOLD;
import static dev.vibe.fabric.screen.LegacyMenuFont.TINY;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.LegacyMenuPaint;
import dev.vibe.fabric.screen.SvgIconTextures;
import dev.vibe.fabric.screen.ToolScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class NeverloseDesign extends ClickThemeDesign {
    /** Height of the title bar. */
    private static final int BAR = 44;
    private ClickGui.Area account;

    NeverloseDesign() {
        super(Glass.Theme.NEVERLOSE, Layout.WINDOW, 0xff0d1015, 0xff111318, 0xff1d2027, 0xffd3d7df, 0xff7b828e, 0xff3984ff);
    }

    @Override public int frameWidth() { return 640; }
    @Override public int frameHeight() { return 460; }
    @Override public boolean inlineSettings() { return true; }
    @Override public boolean separators() { return true; }
    @Override public boolean pills() { return true; }
    @Override public boolean popupChoices() { return true; }
    @Override public int searchInset() { return 26; }
    @Override public int settingHeight(Option option, int fallback) { return 28; }

    @Override public void build(ClickGui gui) {
        gui.rail = gui.frame.w() < 430 ? 100 : 128;
        int x = gui.frame.x(), y = gui.frame.y();
        gui.label(SMALL_BOLD, "Neverlose", x + 39, y + 9, gui.rail - 44, 14, 0xfff0f2f6);
        gui.label(COMPACT, "Vibe Client", x + 39, y + 23, gui.rail - 44, 12, muted);
        boolean spacious = gui.frame.h() >= 330;
        int categoryY = y + (spacious ? 70 : 50), categoryStep = spacious
                ? Math.min(27, Math.max(12, (gui.frame.h() - 139) / Modules.CATEGORIES.size()))
                : Math.max(12, (gui.frame.h() - 98) / Modules.CATEGORIES.size());
        if (spacious) gui.label(TINY, "GAMEPLAY", x + 13, categoryY - 17, gui.rail - 24, 13, muted);
        for (String group : Modules.CATEGORIES) {
            if (spacious && group.equals("Client")) {
                categoryY += 23;
                gui.label(TINY, "WORKSPACE", x + 13, categoryY - 17, gui.rail - 24, 13, muted);
            }
            gui.tab(group, x + 6, categoryY, gui.rail - 12, categoryStep - 2, false);
            categoryY += categoryStep;
        }
        account = new ClickGui.Area(x + 6, gui.frame.bottom() - 40, gui.rail - 12, 34, "Account");
        int left = x + gui.rail + 10, space = gui.frame.right() - left - 12;
        int configWidth = Math.min(158, Math.max(70, space / 3));
        if (space - configWidth >= 53) {
            gui.control(TOOL, VibeFabric.activeProfile(), "config", left, y + 10, configWidth, 24, false, false, "",
                    () -> Minecraft.getInstance().gui.setScreen(new ToolScreen.Profiles(gui)));
            left += configWidth + 7;
        }
        gui.search(new ClickGui.Area(left, y + 10, gui.frame.right() - left - 12, 24, "Search"), "Search");
        gui.list = new ClickGui.Area(x + gui.rail + 10, y + BAR + 7, space + 7, gui.frame.h() - BAR - 17, "Modules");
        cards(gui, gui.visibleModules());
    }

    private void cards(ClickGui gui, List<Module> visible) {
        int columns = gui.list.w() >= 407 ? 2 : 1, gap = 10, cardW = (gui.list.w() - 7 - (columns - 1) * gap) / columns;
        int[] heights = new int[columns];
        List<ClickGui.ModuleCard> cards = new ArrayList<>();
        for (Module module : visible) {
            int column = columns == 1 || heights[0] <= heights[1] ? 0 : 1;
            int h = 51 + gui.inlineHeight(module, 28);
            var bounds = new ClickGui.Area(gui.list.x() + column * (cardW + gap), heights[column], cardW, h, "NeverLose card");
            cards.add(new ClickGui.ModuleCard(module, bounds, gui.list, column));
            heights[column] += h + 12;
        }
        int offset = gui.scroll(gui.list, java.util.Arrays.stream(heights).max().orElse(0));
        for (ClickGui.ModuleCard card : cards) {
            Module module = card.module();
            int top = gui.list.y() + card.bounds().y() - offset, x = card.bounds().x(), bottom = top + card.bounds().h();
            if (bottom <= gui.list.y() || top >= gui.list.bottom()) continue;
            var lane = new ClickGui.Area(x, gui.list.y(), cardW, gui.list.h(), "NeverLose lane");
            gui.card(module, new ClickGui.Area(x, top + 19, cardW, card.bounds().h() - 19, card.bounds().name()), lane, card.lane());
            boolean expandable = gui.editorRow(module) || module.options().stream().anyMatch(Option::visible);
            if (lane.row(top, 18)) {
                var header = gui.control(HEADER, module.name().toUpperCase(Locale.ROOT),
                        expandable ? gui.inlineOpen(module) ? "⌃" : "⌄" : "",
                        x + 11, top, cardW - 19, 18, false, false, module.category(), () -> gui.showModule(module));
                header.right = () -> gui.showModule(module);
                if (module.enabled() != null) header.middle = () -> gui.captureKey(module);
                header.hint = module;
            }
            if (lane.row(top + 19, 28)) {
                if (module.enabled() != null) {
                    gui.label(SMALL, "Enabled", x + 11, top + 19, cardW - 97, 28, text);
                    gui.keyButton(module, x + cardW - 82, top + 25, 40, 16);
                    var toggle = gui.control(TOGGLE, "Enabled", "", x + cardW - 36, top + 26, 26, 14,
                            gui.displayEnabled(module), gui.displayEnabled(module), module.category(), () -> gui.toggle(module));
                    toggle.motionKey = module;
                } else if (gui.hasEditor(module)) gui.button("Open editor", x + 10, top + 24, cardW - 20, 18, () -> gui.openModule(module));
            }
            gui.inline(module, lane.inset(7, 0, 0), top + 47, 28, false);
        }
    }

    @Override public void background(GuiGraphicsExtractor g, int width, int height) { fill(g, 0, 0, width, height, 0xd90a0a0d); }

    @Override public void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int rail) {
        int right = x + w, bottom = y + h;
        Glass.round(g, x, y, w, h, 8, border);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 7, surface);
        // The sidebar and the bar share the outline of the window, so its corners stay round.
        g.enableScissor(x, y, x + rail, bottom);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 7, 0xff101419);
        g.disableScissor();
        g.enableScissor(x + rail, y, right, y + BAR);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 7, 0xff0a0c11);
        g.disableScissor();
        fill(g, x + rail, y + 1, 1, h - 2, border);
    }

    @Override public void details(GuiGraphicsExtractor g, ClickGui gui) {
        var frame = gui.frame;
        fill(g, frame.x() + 1, frame.y() + BAR, frame.w() - 2, 1, border);
        Glass.round(g, frame.x() + 11, frame.y() + 11, 22, 22, 6, 0xff0f2438);
        SMALL_BOLD.centered(g, "NL", frame.x() + 11, frame.y() + 11, 22, 22, 0xff4cb4ff);
        if (account == null) return;
        String username = VibeFabric.IDENTITY.isConfigured() ? VibeFabric.IDENTITY.getGamertag() : Minecraft.getInstance().getUser().getName();
        int x = account.x(), y = account.y(), w = account.w();
        Glass.round(g, x + 5, y + 6, 22, 22, 11, 0xff16293f);
        SvgIconTextures.centered(g, "breeze", "profile", x + 16, y + account.h() / 2f, 20, accent);
        left(g, SMALL, username, x + 33, y + 4, w - 35, 14, text);
        left(g, COMPACT, "Vibe " + ClickGui.VERSION, x + 33, y + 17, w - 35, 12, muted);
    }

    @Override public boolean searchBox(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
        Glass.round(g, x, y, w, h, 4, border);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 3, focused ? raised : surface);
        neverIcon(g, "search", x + 14, y + h / 2f, 12, muted);
        return true;
    }

    @Override public boolean card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        Glass.round(g, x, y, w, h, 7, border);
        Glass.round(g, x + 1, y + 1, w - 2, h - 2, 6, raised);
        return true;
    }

    @Override public void button(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
                                 boolean on, boolean hot, float animation, String group) {
        int color = on || hot ? text : muted;
        float middle = y + h / 2f;
        switch (role) {
            case MODULE -> {
                Glass.round(g, x, y, w, h, 5, hot ? 0xff1a1d23 : raised);
                left(g, SMALL, label, x + 9, y, w - 44, h, text);
                toggle(g, x + w - 30, y + (h - 13) / 2, 24, 13, animation, accent);
            }
            case HEADER -> {
                COMPACT.scroll(g, label, x, y, w - 14, h, hot ? text : muted, false);
                if (!detail.isEmpty()) neverIcon(g, detail.equals("⌃") ? "up" : "down", x + w - 5, middle, 10, hot ? text : muted);
            }
            case VALUE -> {
                Glass.round(g, x, y, w, h, 4, border);
                Glass.round(g, x + 1, y + 1, w - 2, h - 2, 3, on ? 0xff252a31 : hot ? 0xff1f232b : 0xff171a21);
                if (detail.isEmpty()) centered(g, COMPACT, label, x, y, w, h, color);
                else {
                    COMPACT.scroll(g, label, x + 7, y, w - 23, h, hot || on ? text : 0xffa9afba, false);
                    neverIcon(g, on ? "up" : "down", x + w - 9, middle, 10, muted);
                }
            }
            case TOGGLE -> toggle(g, x, y, w, h, animation, accent);
            default -> {
                Glass.round(g, x, y, w, h, 5, on ? 0xff252a31 : hot ? 0xff191e25 : role == Role.TAB ? 0x00101419 : 0xff1b1e26);
                if (role == Role.TAB) {
                    if (symbol(group) == null) neverIcon(g, group.toLowerCase(Locale.ROOT), x + 14, middle, 13, on ? accent : muted);
                    else drawSymbol(g, group, x + 8, y + (h - 12) / 2, 12, on ? accent : muted);
                    SMALL.scroll(g, label, x + 27, y, w - 32, h, on ? 0xfff0f2f6 : color, false);
                } else if (role == Role.TOOL && !detail.isEmpty()) {
                    neverIcon(g, detail, x + 13, middle, 13, color);
                    SMALL.scroll(g, label, x + 25, y, w - 43, h, color, false);
                    neverIcon(g, "right", x + w - 11, middle, 11, muted);
                } else centered(g, COMPACT, label, x, y, w, h, color);
            }
        }
    }

    @Override public void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float progress, int tint) {
        w = Math.max(w, h + 2);
        Glass.round(g, x, y, w, h, h / 2, mix(0xff1c2028, tint, progress));
        int size = h - 4;
        Glass.round(g, x + 2 + Math.round((w - h) * progress), y + 2, size, size, size / 2, mix(0xff7d8792, 0xffffffff, progress));
    }

    @Override public boolean gauge(GuiGraphicsExtractor g, ClickGui.Gauge gauge, int lower, int upper, int accent) {
        int x = gauge.left(), y = gauge.y();
        Glass.round(g, x, y - 1, gauge.right() - x, 3, 1, 0xff23272f);
        if (upper > lower) Glass.round(g, x + lower, y - 1, upper - lower, 3, 1, accent);
        LegacyMenuPaint.espBox(g, x + upper - 4, y - 3.5f, 8, 8, 4, 0, 0, 0xffffffff);
        if (gauge.option().ranged()) LegacyMenuPaint.espBox(g, x + lower - 4, y - 3.5f, 8, 8, 4, 0, 0, 0xffffffff);
        int pill = gauge.right() + 9, pillW = gauge.valueWidth() - 9, top = gauge.rowY() + (gauge.rowHeight() - 16) / 2;
        Glass.round(g, pill, top, pillW, 16, 4, 0xff1a1d25);
        COMPACT.centered(g, gauge.option().display(), pill, top, pillW, 16, 0xffa9afba);
        return true;
    }
}
