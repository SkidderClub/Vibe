package dev.vibe.fabric.screen;

import static dev.vibe.fabric.screen.XpTheme.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui.Area;
import dev.vibe.fabric.screen.ClickThemeDesign.Role;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** A local module browser. The address field searches the module catalogue. */
final class XpBrowser {
    static final int TASKBAR = 19;
    private static final LegacyMenuFont BRAND = LegacyMenuFont.desktop("Trebuchet MS", Font.BOLD, 13);
    private static final int ROW = 16;
    private record Page(String category, String query, Module module) { }
    private final ClickGui host;
    private final List<Page> pages = new ArrayList<>();
    private Page page = new Page("Visual", "", null);
    private int index;
    private boolean minimized, maximized, compact;
    private Area frame, address, categories, modules, settings;
    private int banner, count;
    private ClickInput input;
    private AbstractButton searchButton;
    private Minecraft client;

    XpBrowser(ClickGui host) { this.host = host; }
    boolean minimized() { return minimized; }

    void init(Minecraft client, Area window, boolean maximized) {
        this.client = client;
        frame = window;
        this.maximized = maximized;
        compact = frame.h() < 260 || frame.w() < 445;
        int x = frame.x(), y = frame.y(), w = frame.w(), right = frame.right();
        int taskY = host.height - TASKBAR;
        add("Start", 0, taskY, START, TASKBAR, () -> client.gui.setScreen(new ToolScreen.Index(host)),
                (g, a, hot) -> { });
        add("Vibe - Internet Explorer", START + 5, taskY + 2, Math.min(139, host.width - START - TRAY - 10), TASKBAR - 4,
                this::minimize, (g, a, hot) -> {
                    task(g, a.x(), a.y(), a.w(), a.h(), !minimized, hot);
                    XpIcon.BROWSER.draw(g, a.x() + 2, a.y() + 1, 13);
                    left(g, TEXT, "Vibe - Internet Explorer", a.x() + 18, a.y(), a.w() - 21, a.h(), -1);
                });
        if (minimized) return;
        List<Module> results = host.modules(page.category, page.query);
        count = results.size();
        if (page.module == null || !results.contains(page.module)) page = new Page(page.category, page.query, results.isEmpty() ? null : results.getFirst());
        if (pages.isEmpty()) pages.add(page);
        else pages.set(index, page);

        captionButton("Minimize", right - 39, this::minimize);
        captionButton(maximized ? "Restore" : "Maximize", right - 26, host::xpMaximize);
        captionButton("Close", right - 13, host::onClose);
        int mx = x + 4;
        mx = link("All modules", mx, y + 14, () -> browse("All", "", null));
        mx = link("Favorites", mx, y + 14, this::favorites);
        mx = link("HUD Editor", mx, y + 14, () -> client.gui.setScreen(HudEditor.create(host)));
        mx = link("Tools", mx, y + 14, () -> client.gui.setScreen(new ToolScreen.Index(host)));
        link("Themes", mx, y + 14, host::showThemes);

        int ty = y + 27;
        int tx = toolbar("Back", XpIcon.BACK, x + 6, ty, true, () -> travel(-1), index > 0);
        tx = toolbar("Forward", XpIcon.NEXT, tx, ty, false, () -> travel(1), index + 1 < pages.size());
        tx = toolbar("Refresh", XpIcon.REFRESH, tx + 3, ty, false, host::refreshWorkspace, true);
        tx = toolbar("Home", XpIcon.HOME, tx, ty, false, () -> browse("Visual", "", null), true);
        if (compact) {
            address = new Area(tx + 5, ty + 2, right - tx - 42, 14, "Address");
            banner = y + 48;
        } else {
            tx = toolbar("Search", XpIcon.SEARCH, tx + 7, ty, true, this::focusSearch, true);
            tx = toolbar("Favorites", XpIcon.FAVORITES, tx, ty, true, this::favorites, true);
            toolbar("Folders", XpIcon.FOLDER, tx + 3, ty, true, () -> browse("All", "", null), true);
            address = new Area(x + 43, ty + 21, w - 80, 14, "Address");
            banner = y + 65;
        }
        if (input == null || !input.getValue().equals(page.query)) {
            input = new ClickInput(client, "Find a module", "Search modules", TEXT, INK, 0xff666666, INK);
            input.setMaxLength(80);
            input.setValue(page.query);
            input.setResponder(value -> {
                Page next = new Page(value.isBlank() ? "Visual" : "All", value, null);
                if (page.query.isEmpty() && !value.isEmpty()) navigate(next);
                else { page = next; host.xpNavigate(); }
                focusSearch();
            });
        }
        input.setRectangle(address.w() - 20, 12, address.x() + 17, address.y() + 1);
        host.addWorkspaceWidget(input);
        toolbar("Go", XpIcon.NEXT, address.right() + 2, address.y() - 2, true, this::go, true);

        int top = banner + (compact ? 0 : 28), bottom = frame.bottom() - 14;
        int side = Math.clamp(w * 21 / 100, 72, 132), list = Math.clamp(w * 30 / 100, 96, 182);
        int body = top + 16;
        categories = new Area(x + 3, body, side - 4, bottom - body, "XP categories");
        modules = new Area(x + side + 2, body, list - 4, bottom - body, "XP " + page.category + (page.query.isEmpty() ? "" : " search"));
        settings = new Area(x + side + list + 3, body, w - side - list - 7, bottom - body, "Properties");
        int categoryHeight = Math.clamp(categories.h() / Modules.CATEGORIES.size(), 14, ROW);
        int start = categories.y() - host.scroll(categories, Modules.CATEGORIES.size() * categoryHeight);
        for (String category : Modules.CATEGORIES) {
            if (categories.row(start, categoryHeight)) {
                boolean current = page.category.equals(category);
                add(category, categories.x() + 2, start, categories.w() - 8, categoryHeight, () -> browse(category, "", null),
                        (g, a, hot) -> {
                            if (current || hot) fill(g, a, current ? 0xff306bc7 : 0xffedf5ff);
                            (current ? XpIcon.FOLDER_OPEN : XpIcon.FOLDER).draw(g, a.x() + 1, a.y() + (a.h() - 12) / 2, 12);
                            left(g, TEXT, category, a.x() + 15, a.y(), a.w() - 16, a.h(), current ? -1 : LINK);
                        });
            }
            start += categoryHeight;
        }
        int offset = host.scroll(modules, count * ROW);
        int row = modules.y() - offset;
        for (Module module : results) {
            if (modules.row(row, ROW)) moduleRow(module, row);
            row += ROW;
        }
        if (page.module == null) return;
        Module selected = page.module;
        if (selected.enabled() != null && !selected.alwaysEnabled())
            add("Enabled", settings.x() + 2, settings.y(), 61, ROW, () -> host.toggle(selected),
                    (g, a, hot) -> {
                        check(g, a.x() + 1, a.y() + 3, selected.active(), hot);
                        left(g, TEXT, "Enabled", a.x() + 15, a.y(), 44, ROW, INK);
                    });
        add("Favorite", settings.right() - 19, settings.y(), 17, ROW, () -> host.xpFavorite(selected),
                (g, a, hot) -> {
                    XpIcon.FAVORITES.draw(g, a.x() + 2, a.y() + 1, 14, hot || host.xpFavoriteSelected(selected) ? -1 : 0x59ffffff);
                });
        if (host.hasEditor(selected) && selected == VibeFabric.MODULES.espEditor)
            add("Open editor", settings.x() + 62, settings.y(), 51, ROW, () -> host.openModule(selected),
                    (g, a, hot) -> button(g, a.x(), a.y(), a.w(), a.h(), "Open editor", hot, false));
        int help = compact || settings.h() < 110 ? 0 : 16;
        host.xpSettings(selected, settings.inset(3, ROW + help + 1, 1));
    }

    private void moduleRow(Module module, int y) {
        int x = modules.x() + 2;
        boolean selected = page.module == module;
        if (module.enabled() != null && !module.alwaysEnabled())
            add("Toggle " + module.name(), x, y, 14, ROW, () -> host.toggle(module),
                    (g, a, hot) -> check(g, a.x() + 2, a.y() + 3, module.active(), hot));
        else add("Open " + module.name(), x, y, 14, ROW, () -> browse(page.category, page.query, module),
                    (g, a, hot) -> XpIcon.PAGE.draw(g, a.x() + 1, a.y() + 2, 11));
        var button = add(module.name(), x + 14, y, modules.w() - 22, ROW, () -> browse(page.category, page.query, module),
                (g, a, hot) -> {
                    if (selected || hot) fill(g, a, selected ? 0xff316ac5 : 0xffddeafc);
                    left(g, TEXT, module.name(), a.x() + 3, a.y(), a.w() - 5, ROW, selected ? -1 : LINK);
                });
        button.setTooltip(Tooltip.create(Component.literal(module.name() + "  " + module.description())));
    }

    private void minimize() { minimized = !minimized; host.refreshWorkspace(); }
    private void focusSearch() { host.setFocused(input); input.setFocused(true); }
    void afterClick() {
        // Screen.mouseClicked focuses the toolbar button after its onPress callback.
        if (!minimized && !compact && host.getFocused() == searchButton) focusSearch();
    }
    private void favorites() { browse("Favorite", "", null); }
    private void go() {
        var results = host.modules(page.category, page.query);
        if (!results.isEmpty()) browse(page.category, page.query, results.getFirst());
        host.setFocused(null);
    }
    private void browse(String category, String query, Module selected) {
        navigate(new Page(category, query, selected));
    }
    private void navigate(Page next) {
        if (next.equals(page)) return;
        pages.subList(index + 1, pages.size()).clear();
        pages.add(next);
        if (pages.size() > 64) pages.removeFirst();
        index = pages.size() - 1;
        page = next;
        host.xpNavigate();
    }
    private void travel(int delta) {
        index = Math.clamp(index + delta, 0, pages.size() - 1);
        page = pages.get(index);
        host.xpNavigate();
    }
    boolean keyPressed(KeyEvent event) {
        if (minimized) return false;
        if (event.hasControlDownWithQuirk() && (event.key() == InputConstants.KEY_F || event.key() == InputConstants.KEY_L)) {
            focusSearch();
            return true;
        }
        if (input.isFocused() && event.isConfirmation()) { go(); return true; }
        return false;
    }

    void draw(GuiGraphicsExtractor g) {
        taskbar(g, 0, host.height - TASKBAR, host.width, TASKBAR, g.mouseY() >= host.height - TASKBAR && g.mouseX() < START);
        if (minimized) return;
        int x = frame.x(), y = frame.y(), w = frame.w(), r = frame.right(), b = frame.bottom();
        if (maximized) g.fill(x, y + TITLE, r, b, PAPER);
        else {
            border(g, x, y + TITLE, w, b - y - TITLE);
            g.fill(x + 2, y + TITLE, r - 2, b - 2, PAPER);
        }
        String current = page.module == null ? "Vibe" : page.module.name();
        title(g, current + " - Microsoft Internet Explorer", x, y, w, XpIcon.BROWSER, true, maximized);
        g.fill(x + 2, y + 26, r - 2, y + 27, 0xffb7b4a4);
        g.fill(x + 2, y + 27, r - 2, y + 28, -1);
        // The logo sits in its own white box at the end of the menu bar.
        g.fill(r - 24, y + TITLE, r - 2, y + 26, -1);
        g.fill(r - 25, y + TITLE, r - 24, y + 26, 0xffb7b4a4);
        XpIcon.FLAG.draw(g, r - 19, y + TITLE, 12);
        if (!compact) {
            TEXT.aligned(g, "Address", x + 7, address.y() + 7, INK);
            g.fill(x + 2, y + 46, r - 2, y + 47, 0xffc7c4b8);
            ClickThemeDesign.gradient(g, x + 2, banner, w - 4, 28, 0xff497dd4, 0xff85a6e2);
            XpIcon.BROWSER.draw(g, x + 10, banner + 1, 25);
            BRAND.aligned(g, "Internet Explorer", x + 39, banner + 13, -1);
            BOLD.aligned(g, "Vibe", x + 153, banner + 15, 0xffebf4ff);
            String location = page.query.isEmpty() ? "Vibe Home  /  " + page.category + "  /  " + current : "Search results";
            int max = w - 198;
            location = TEXT.fit(location, max);
            TEXT.aligned(g, location, r - 12 - TEXT.width(location), banner + 14, -1);
        }
        fill(g, address, input.isFocused() ? BLUE : 0xff7f9db9);
        g.fill(address.x() + 1, address.y() + 1, address.right() - 1, address.bottom() - 1, -1);
        XpIcon.BROWSER.draw(g, address.x() + 2, address.y() + 1, 12);
        int top = categories.y() - 16;
        g.fill(x + 2, top, r - 2, b - 14, -1);
        g.fillGradient(x + 2, top, categories.right() + 1, b - 14, 0xffe6eefb, 0xffbacdf3);
        g.fill(categories.right() + 1, top, categories.right() + 2, b - 14, 0xff7296d1);
        g.fill(modules.right() + 1, top, modules.right() + 2, b - 14, 0xffa0b7d8);
        section(g, categories, "Categories");
        section(g, modules, "Modules (" + count + ")");
        section(g, settings, page.module == null ? "Properties" : current);
        if (page.module == null) {
            left(g, TEXT, "No modules", modules.x() + 4, modules.y(), modules.w() - 6, 21, INK);
            left(g, TEXT, page.category.equals("Favorite") ? "Use the star to add favorites." : "Try another search.",
                    settings.x() + 4, settings.y(), settings.w() - 8, 21, LINK);
        } else {
            if (page.module.enabled() == null || page.module.alwaysEnabled())
                left(g, TEXT, page.module.alwaysEnabled() ? "Always enabled" : "Properties", settings.x() + 4, settings.y(), settings.w() - 25, ROW, LINK);
            if (!compact && settings.h() >= 110)
                left(g, SMALL, page.module.description(), settings.x() + 4, settings.y() + ROW, settings.w() - 9, 15, 0xff425674);
        }
        bevel(g, x + 3, b - 14, w - 6, 12, true);
        XpIcon.PAGE.draw(g, x + 5, b - 13, 10);
        left(g, SMALL, "Done", x + 17, b - 14, 46, 12, INK);
        XpIcon.INTERNET.draw(g, r - 68, b - 13, 10);
        left(g, SMALL, "Local intranet", r - 56, b - 14, 48, 12, INK);
    }

    private static void section(GuiGraphicsExtractor g, Area a, String name) {
        int y = a.y() - 15;
        ClickThemeDesign.gradient(g, a.x(), y, a.w(), 14, 0xffbed1f3, 0xfff9fbff);
        left(g, BOLD, name, a.x() + 5, y, a.w() - 8, 14, 0xff173e83);
    }

    static void control(GuiGraphicsExtractor g, Role role, String label, int x, int y, int w, int h,
                        boolean selected, boolean hot, Option swatch, String group) {
        switch (role) {
            case TOGGLE -> check(g, x + w - 12, y + (h - 10) / 2, selected, hot);
            case SWATCH -> {
                g.fill(x, y, x + w, y + h, swatch.argb());
                bevel(g, x, y, w, h, true);
            }
            case VALUE -> {
                if (group.isEmpty()) button(g, x, y, w, h, label, hot, selected);
                else {
                    g.fill(x, y, x + w, y + h, hot || selected ? BLUE : 0xff7f9db9);
                    g.fill(x + 1, y + 1, x + w - 1, y + h - 1, -1);
                    left(g, TEXT, label, x + 3, y, w - 19, h, INK);
                    dropButton(g, x + w - h + 1, y + 1, h - 2, h - 2, hot);
                }
            }
            case CHOICE -> {
                if (group.isEmpty()) button(g, x, y, w, h, label, hot, selected);
                else {
                    g.fill(x, y, x + w, y + h, selected ? 0xff316ac5 : hot ? 0xffdbeaff : 0xfff1f5fa);
                    if (selected) check(g, x + 2, y + (h - 10) / 2, true, false);
                    left(g, TEXT, label, x + 15, y, w - 17, h, selected ? -1 : INK);
                }
            }
            case ICON -> {
                if (label.equals("Close")) caption(g, x, y, label, hot);
                else button(g, x, y, w, h, label, hot, selected);
            }
            default -> button(g, x, y, w, h, label, hot, selected);
        }
    }

    static void slider(GuiGraphicsExtractor g, Option option, int x, int y, int w, int low, int high, int valueWidth) {
        g.fill(x, y - 1, x + w, y + 2, 0xffd2d3cb);
        bevel(g, x, y - 1, w, 3, true);
        if (option.ranged()) handle(g, x + low, y);
        handle(g, x + high, y);
        left(g, SMALL, option.display(), x + w + 5, y - 7, valueWidth - 3, 14, INK);
    }

    private static void handle(GuiGraphicsExtractor g, int x, int y) {
        XpSkin.draw(g, "slider", x - 3, y - 5, 6, 11, 6, -1, (pen, w, h) -> {
            // A pointed grip with green ends, 11 pixels wide in a 12 pixel cell.
            var grip = new java.awt.Polygon(new int[]{1, 11, 11, 6, 1}, new int[]{1, 1, 15, 21, 15}, 5);
            pen.setPaint(XpSkin.gradient(0, 0, w, 0, 0, 0xffffff, 55, 0xf3f3ef, 100, 0xcfcfc4));
            pen.fill(grip);
            pen.setClip(grip);
            pen.setColor(new java.awt.Color(0x3cc53a));
            pen.fillRect(0, 0, w, 4);
            pen.setStroke(new java.awt.BasicStroke(4));
            pen.drawPolyline(new int[]{1, 6, 11}, new int[]{15, 21, 15}, 3);
            pen.setClip(null);
            pen.setStroke(new java.awt.BasicStroke(1));
            pen.setColor(new java.awt.Color(0x5b7588));
            pen.draw(grip);
        });
    }

    private void captionButton(String label, int x, Runnable action) {
        add(label, x, frame.y() + 1, 12, 12, action, (g, a, hot) -> caption(g, x, a.y(), label, hot));
    }

    private int link(String label, int x, int y, Runnable action) {
        int w = (int)Math.ceil(TEXT.width(label)) + 11;
        add(label, x, y, w, 12, action, (g, a, hot) -> {
            if (hot) fill(g, a, 0xff316ac5);
            TEXT.centered(g, label, x, y, w, 12, hot ? -1 : INK);
        });
        return x + w;
    }

    private int toolbar(String label, XpIcon icon, int x, int y, boolean text, Runnable action, boolean active) {
        int width = text ? (int)Math.ceil(TEXT.width(label)) + 22 : 18;
        var tool = add(label, x, y, width, 18, action, (g, a, hot) -> {
            if (hot) bevel(g, x, y, width, 18, false);
            icon.draw(g, x + 2, y + 2, 14, active ? -1 : 0x55ffffff);
            if (text) TEXT.aligned(g, label, x + 18, y + 9, active ? INK : 0xff858575);
        });
        tool.active = active;
        if (icon == XpIcon.SEARCH) searchButton = tool;
        if (!text) tool.setTooltip(Tooltip.create(Component.literal(label)));
        return x + width;
    }

    private static void left(GuiGraphicsExtractor g, LegacyMenuFont font, String label, int x, int y, int w, int h, int color) {
        ClickThemeDesign.left(g, font, label, x, y, w, h, color);
    }
    private static void fill(GuiGraphicsExtractor g, Area a, int color) { g.fill(a.x(), a.y(), a.right(), a.bottom(), color); }
    private interface Painter { void draw(GuiGraphicsExtractor g, Area area, boolean hot); }

    private AbstractButton add(String label, int x, int y, int w, int h, Runnable action, Painter painter) {
        var bounds = new Area(x, y, w, h, label);
        var button = new AbstractButton(x, y, w, h, Component.literal(label)) {
            @Override public void onPress(InputWithModifiers input) { action.run(); }
            @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
            @Override protected void extractContents(GuiGraphicsExtractor g) { painter.draw(g, bounds, active && (isHovered() || isFocused())); }
        };
        host.addWorkspaceWidget(button);
        return button;
    }
}
