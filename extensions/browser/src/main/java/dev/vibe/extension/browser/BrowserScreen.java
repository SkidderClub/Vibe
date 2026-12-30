package dev.vibe.extension.browser;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.fabric.screen.MenuBackdrops;
import dev.vibe.language.LanguageManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Tabs and an address bar in Vibe's look around the page that Firefox draws. */
public final class BrowserScreen extends Screen {
    private static final int HEADER = 44, TAB = 18, TOOL = 18, ROW = 14;
    private static final Map<Integer, String> KEYS = Map.ofEntries(
            Map.entry(InputConstants.KEY_RETURN, "Enter"), Map.entry(InputConstants.KEY_NUMPADENTER, "Enter"),
            Map.entry(InputConstants.KEY_BACKSPACE, "Backspace"), Map.entry(InputConstants.KEY_DELETE, "Delete"),
            Map.entry(InputConstants.KEY_TAB, "Tab"), Map.entry(InputConstants.KEY_ESCAPE, "Escape"),
            Map.entry(InputConstants.KEY_UP, "ArrowUp"), Map.entry(InputConstants.KEY_DOWN, "ArrowDown"),
            Map.entry(InputConstants.KEY_LEFT, "ArrowLeft"), Map.entry(InputConstants.KEY_RIGHT, "ArrowRight"),
            Map.entry(InputConstants.KEY_HOME, "Home"), Map.entry(InputConstants.KEY_END, "End"),
            Map.entry(InputConstants.KEY_PAGEUP, "PageUp"), Map.entry(InputConstants.KEY_PAGEDOWN, "PageDown"),
            Map.entry(InputConstants.KEY_F1 + 2, "F3"));
    /** Shortcuts of Firefox that work without its own windows. */
    private static final String SHORTCUTS = "acxzyfgv0+-=";

    private static final java.net.URI TERMS = java.net.URI.create("https://www.mozilla.org/about/legal/terms/firefox/");

    private record Spot(int x, int y, int w, int h, Runnable action, Runnable middle, String hint) {
        boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
    }
    private enum Icon { BACK, FORWARD, RELOAD, STOP, HOME, SHIELD, HUD, SOUND, MUTED, CLOSE, PLUS }

    private final Screen parent;
    private final BrowserExtension browser;
    private final Firefox firefox;
    private final List<Spot> spots = new ArrayList<>();
    private EditBox address;
    private int left, top, panelWidth, panelHeight;
    /** Where the picture was drawn, for the mouse. */
    private float pageX, pageY, pageW = 1, pageH = 1;
    private double mouseX = -1, mouseY = -1, sentX = -1, sentY = -1;
    private int held, clicks, lastButton = -1, menuScroll;
    private long lastClick;
    private double clickX, clickY;
    private Firefox.Menu shownMenu;
    private String shownAddress = "";

    BrowserScreen(Screen parent, BrowserExtension browser) {
        super(Component.literal("Vibe Browser"));
        this.parent = parent;
        this.browser = browser;
        firefox = browser.firefox();
    }

    @Override protected void init() {
        int margin = width > 480 && height > 300 ? 10 : 3;
        left = top = margin;
        panelWidth = width - 2 * margin;
        panelHeight = height - 2 * margin;
        String typed = address == null ? shownAddress : address.getValue();
        boolean focused = address != null && address.isFocused();
        address = new EditBox(font, 0, 0, 100, 12, Component.literal("Address"));
        address.setBordered(false);
        address.setMaxLength(4096);
        address.setHint(Glass.label(LanguageManager.translate("Search or enter an address")));
        address.setValue(typed);
        address.moveCursorToStart(false);
        addRenderableWidget(address);
        if (focused) setFocused(address);
        if (firefox.phase() == Firefox.Phase.STOPPED || firefox.phase() == Firefox.Phase.MISSING) firefox.start(false);
    }

    private boolean fullscreen() { return firefox.state().fullscreen(); }
    private int viewX() { return fullscreen() ? 0 : left + 4; }
    private int viewY() { return fullscreen() ? 0 : top + HEADER; }
    private int viewWidth() { return fullscreen() ? width : panelWidth - 8; }
    private int viewHeight() { return fullscreen() ? height : panelHeight - HEADER - 4; }

    /** The page gets as many pixels as the screen has there, up to full HD. */
    private double scale() {
        double pixels = minecraft.getWindow().getGuiScale();
        return pixels * Math.min(1, Math.min(1920 / (viewWidth() * pixels), 1080 / (viewHeight() * pixels)));
    }
    int pageWidth() { return Math.max(1, (int)Math.round(viewWidth() * scale())); }
    int pageHeight() { return Math.max(1, (int)Math.round(viewHeight() * scale())); }

    @Override public void tick() {
        super.tick();
        // Letters only arrive while Minecraft expects text.
        if (pageFocused()) minecraft.textInputManager().startTextInput(this);
    }

    private boolean pageFocused() { return !address.isFocused() && firefox.running(); }

    @Override public void removed() {
        minecraft.textInputManager().stopTextInput(this);
        release();
        if (firefox.running()) firefox.send("choose", "index", -1);
        browser.menu = null;
    }

    private void release() {
        for (int button = 0; button < 3; button++) if ((held & bit(button)) != 0) mouse("mouseup", button);
        held = 0;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (minecraft.level == null) MenuBackdrops.draw(graphics);
        else graphics.fill(0, 0, width, height, 0x4c0a111b);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        spots.clear();
        var state = firefox.state();
        if (fullscreen()) address.setRectangle(1, 1, -20, -20);
        else {
            // The HUD stays on behind the browser and must not shine through its bar.
            if (minecraft.level != null) graphics.fill(left + 2, top + 2, left + panelWidth - 2, top + HEADER, 0xd0101722);
            Glass.panel(graphics, MenuBackdrops.screenTheme(), left, top, panelWidth, panelHeight);
            tabs(graphics, state);
            tools(graphics, state);
            super.extractRenderState(graphics);
        }
        page(graphics, state);
        menu(graphics);
        for (var spot : spots) if (spot.hint != null && browser.menu == null && spot.contains(graphics.mouseX(), graphics.mouseY()))
            graphics.setComponentTooltipForNextFrame(font, List.of(Component.literal(LanguageManager.translate(spot.hint))), graphics.mouseX(), graphics.mouseY());
        if (firefox.running() && held == 0 && (mouseX != sentX || mouseY != sentY) && inPage(mouseX, mouseY) || held != 0 && (mouseX != sentX || mouseY != sentY))
            mouse("mousemove", 0);
    }

    private void tabs(GuiGraphicsExtractor graphics, Firefox.State state) {
        int x = left + 6, y = top + 4, right = left + panelWidth - 26, count = Math.max(1, state.tabs().size());
        int wide = Math.clamp((right - x - 20) / count, 24, 130);
        int fit = Math.max(1, (right - x - 20) / wide), first = Math.clamp(state.selected() - fit + 1, 0, Math.max(0, count - fit));
        for (int i = first; i < Math.min(state.tabs().size(), first + fit); i++) {
            var tab = state.tabs().get(i);
            boolean selected = i == state.selected(), hover = over(graphics, x, y, wide - 2, TAB);
            Glass.surface(graphics, x, y, wide - 2, TAB, Glass.activeAccent(MenuBackdrops.screenTheme()), selected, hover ? .6f : 0);
            String title = tab.loading() ? "… " + tab.title() : tab.title();
            int close = wide > 44 ? 14 : 0, sound = tab.sound() && wide > 60 ? 12 : 0;
            LegacyMenuFont.SMALL.aligned(graphics, LegacyMenuFont.SMALL.fit(title, wide - 12 - close - sound), x + 5, y + TAB / 2f, selected ? Glass.TEXT : Glass.MUTED);
            if (sound > 0) icon(graphics, tab.muted() ? Icon.MUTED : Icon.SOUND, x + wide - close - sound - 1, y + TAB / 2f, Glass.MUTED);
            int index = i;
            Runnable end = () -> firefox.send("close", "index", index);
            if (close > 0) {
                boolean hot = over(graphics, x + wide - 16, y + 2, 13, 14);
                icon(graphics, Icon.CLOSE, x + wide - 10, y + TAB / 2f, hot ? Glass.TEXT : Glass.MUTED);
                spots.add(new Spot(x + wide - 16, y + 2, 13, 14, end, end, null));
            }
            spots.add(new Spot(x, y, wide - 2, TAB, () -> firefox.send("select", "index", index), end, wide < 90 ? tab.title() : null));
            x += wide;
        }
        if (firefox.running()) button(graphics, Icon.PLUS, x + 1, y, 16, true, "New tab", browser::newTab);
        button(graphics, Icon.CLOSE, left + panelWidth - 22, y, 16, true, "Close", this::onClose);
    }

    private void tools(GuiGraphicsExtractor graphics, Firefox.State state) {
        int x = left + 6, y = top + 24, right = left + panelWidth - 6;
        boolean on = firefox.running();
        var tab = state.tab();
        button(graphics, Icon.BACK, x, y, TOOL, on && state.back(), "Back", () -> firefox.send("back"));
        button(graphics, Icon.FORWARD, x + 20, y, TOOL, on && state.forward(), "Forward", () -> firefox.send("forward"));
        if (tab != null && tab.loading()) button(graphics, Icon.STOP, x + 40, y, TOOL, on, "Stop", () -> firefox.send("stop"));
        else button(graphics, Icon.RELOAD, x + 40, y, TOOL, on, "Reload", () -> firefox.send("reload"));
        button(graphics, Icon.HOME, x + 60, y, TOOL, on, "Home page", browser::goHome);
        button(graphics, browser.muted() ? Icon.MUTED : Icon.SOUND, right - 58, y, TOOL, on, browser.muted() ? "Sound on" : "Mute", browser::mute);
        button(graphics, Icon.HUD, right - 38, y, TOOL, true, browser.hud.element.enabled() ? "Hide in the HUD" : "Show in the HUD", browser::toggleHud);
        if (browser.hud.element.enabled()) graphics.fill(right - 34, y + TOOL - 3, right - 24, y + TOOL - 2, Glass.activeAccent(MenuBackdrops.screenTheme()));
        button(graphics, Icon.SHIELD, right - 18, y, TOOL, on, state.ublock().isEmpty() ? "uBlock Origin is off" : "uBlock Origin", () -> firefox.send("ublock"));
        int fieldX = x + 82, fieldW = right - 62 - fieldX;
        Glass.field(graphics, MenuBackdrops.screenTheme(), fieldX, y, fieldW, TOOL, address.isFocused());
        address.setRectangle(Math.max(1, fieldW - 12), 12, fieldX + 6, y + Glass.capTop(TOOL));
        String current = tab == null ? "" : tab.url();
        if (!address.isFocused() && !current.equals(shownAddress)) {
            shownAddress = current;
            address.setValue(current);
            address.moveCursorToStart(false);
        }
    }

    private void page(GuiGraphicsExtractor graphics, Firefox.State state) {
        int x = viewX(), y = viewY(), w = viewWidth(), h = viewHeight();
        var picture = firefox.picture;
        if (firefox.running() && state.ready() && picture.width() > 0 && !picture.video()) {
            graphics.fill(x, y, x + w, y + h, 0xff10131a);
            // Until Firefox follows a new size, the old picture keeps its shape.
            float fit = Math.min((float)w / picture.width(), (float)h / picture.height());
            pageW = Math.min(w, Math.round(picture.width() * fit));
            pageH = Math.min(h, Math.round(picture.height() * fit));
            if (w - pageW < 3) pageW = w;
            if (h - pageH < 3) pageH = h;
            pageX = x + (int)(w - pageW) / 2;
            pageY = y + (int)(h - pageH) / 2;
            picture.draw(graphics, (int)pageX, (int)pageY, (int)pageW, (int)pageH);
            return;
        }
        graphics.fill(x, y, x + w, y + h, 0x90080b12);
        int middle = x + w / 2, center = y + h / 2;
        switch (firefox.phase()) {
            case MISSING -> {
                lines(graphics, middle, center - 34, "Vibe Browser uses its own copy of Firefox", "It is downloaded from Mozilla once: about 100 MB, 400 MB unpacked.");
                wide(graphics, middle, center + 6, "Download Firefox", () -> firefox.start(true));
                small(graphics, middle, center + 34, "By downloading you accept the Firefox Terms of Use and Privacy Notice.");
                wide(graphics, middle, center + 50, "Read them", () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, TERMS));
            }
            case FAILED -> {
                lines(graphics, middle, center - 34, "The browser stopped", firefox.error());
                wide(graphics, middle, center + 6, "Try again", () -> firefox.start(true));
            }
            case INSTALLING -> {
                float part = Math.clamp(firefox.progress(), 0, 1);
                lines(graphics, middle, center - 24, firefox.step(), Math.round(part * 100) + " %");
                int bar = Math.min(240, w - 30);
                Glass.round(graphics, middle - bar / 2, center + 12, bar, 6, 3, 0x40ffffff);
                Glass.round(graphics, middle - bar / 2, center + 12, Math.max(6, Math.round(bar * part)), 6, 3, Glass.activeAccent(MenuBackdrops.screenTheme()));
            }
            default -> lines(graphics, middle, center - 14, "Starting Firefox", firefox.running() ? "Getting uBlock Origin ready" : "");
        }
    }

    private void lines(GuiGraphicsExtractor graphics, int middle, int y, String title, String detail) {
        int room = viewWidth() - 16;
        LegacyMenuFont.BOLD.centered(graphics, LegacyMenuFont.BOLD.fit(LanguageManager.translate(title), room), middle - room / 2f, y, room, 16, 0xfff2f3f5);
        LegacyMenuFont.SMALL.centered(graphics, LegacyMenuFont.SMALL.fit(LanguageManager.translate(detail), room), middle - room / 2f, y + 17, room, 14, 0xffa7bdc8);
    }

    private void small(GuiGraphicsExtractor graphics, int middle, int y, String text) {
        int room = viewWidth() - 16;
        LegacyMenuFont.SMALL.centered(graphics, LegacyMenuFont.SMALL.fit(LanguageManager.translate(text), room), middle - room / 2f, y, room, 14, 0xffa7bdc8);
    }

    private void wide(GuiGraphicsExtractor graphics, int middle, int y, String label, Runnable action) {
        Glass.buttonFace(graphics, font, MenuBackdrops.screenTheme(), middle - 70, y, 140, 22, LanguageManager.translate(label), "", 0,
                over(graphics, middle - 70, y, 140, 22) ? 1 : 0, true, true);
        spots.add(new Spot(middle - 70, y, 140, 22, action, null, null));
    }

    private void button(GuiGraphicsExtractor graphics, Icon icon, int x, int y, int size, boolean active, String hint, Runnable action) {
        boolean hover = active && over(graphics, x, y, size, TOOL);
        Glass.surface(graphics, x, y, size, TOOL, Glass.activeAccent(MenuBackdrops.screenTheme()), false, hover ? 1 : 0);
        icon(graphics, icon, x + size / 2f, y + TOOL / 2f, active ? Glass.TEXT : Glass.alpha(Glass.MUTED, 90));
        if (active) spots.add(new Spot(x, y, size, TOOL, action, null, hint));
    }

    private static boolean over(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        return graphics.mouseX() >= x && graphics.mouseX() < x + w && graphics.mouseY() >= y && graphics.mouseY() < y + h;
    }

    private static void icon(GuiGraphicsExtractor g, Icon icon, float x, float y, int color) {
        switch (icon) {
            case BACK -> path(g, x, y, color, 1.5f, -3.5f, -2, 0, 1.5f, 3.5f);
            case FORWARD -> path(g, x, y, color, -1.5f, -3.5f, 2, 0, -1.5f, 3.5f);
            case RELOAD -> {
                for (int i = 0; i < 9; i++) {
                    double a = Math.toRadians(-30 + i * 33), b = Math.toRadians(-30 + (i + 1) * 33);
                    path(g, x, y, color, (float)Math.cos(a) * 3.8f, (float)Math.sin(a) * 3.8f, (float)Math.cos(b) * 3.8f, (float)Math.sin(b) * 3.8f);
                }
                path(g, x, y, color, 4, -4.5f, 4, -1.6f, 1.1f, -1.6f);
            }
            case STOP, CLOSE -> {
                path(g, x, y, color, -2.7f, -2.7f, 2.7f, 2.7f);
                path(g, x, y, color, 2.7f, -2.7f, -2.7f, 2.7f);
            }
            case PLUS -> {
                path(g, x, y, color, -3.5f, 0, 3.5f, 0);
                path(g, x, y, color, 0, -3.5f, 0, 3.5f);
            }
            case HOME -> {
                path(g, x, y, color, -4.5f, 0, 0, -4, 4.5f, 0);
                path(g, x, y, color, -3, -.8f, -3, 4, 3, 4, 3, -.8f);
            }
            case SHIELD -> path(g, x, y, color, 0, -4.5f, 4, -3, 3.6f, 1, 0, 4.7f, -3.6f, 1, -4, -3, 0, -4.5f);
            case HUD -> {
                path(g, x, y, color, -5, -3.5f, 5, -3.5f, 5, 3.5f, -5, 3.5f, -5, -3.5f);
                g.fill(Math.round(x), Math.round(y), Math.round(x) + 3, Math.round(y) + 2, color);
            }
            case SOUND, MUTED -> {
                path(g, x - 1.5f, y, color, -3, -1.3f, -1, -1.3f, 1.4f, -3.6f, 1.4f, 3.6f, -1, 1.3f, -3, 1.3f, -3, -1.3f);
                if (icon == Icon.SOUND) path(g, x, y, color, 2.4f, -2.2f, 3.4f, 0, 2.4f, 2.2f);
                else {
                    path(g, x, y, color, 1.8f, -1.8f, 5, 1.8f);
                    path(g, x, y, color, 5, -1.8f, 1.8f, 1.8f);
                }
            }
        }
    }

    private static void path(GuiGraphicsExtractor graphics, float x, float y, int color, float... points) {
        for (int i = 0; i + 3 < points.length; i += 2)
            HudPrimitives.line(graphics, x + points[i], y + points[i + 1], x + points[i + 2], y + points[i + 3], 1f, color);
    }

    // The menus of a page: right click, and lists to choose from

    private int menuWidth(Firefox.Menu menu) {
        float longest = 60;
        for (var item : menu.items()) longest = Math.max(longest, LegacyMenuFont.SMALL.width(item.label()));
        return (int)Math.min(longest + 16, 220);
    }
    private int menuRows(Firefox.Menu menu) { return Math.min(menu.items().size(), Math.max(1, (height - 12) / ROW)); }
    private int menuX(Firefox.Menu menu) { return Math.clamp(Math.round(pageX + menu.x() * pageW), 2, Math.max(2, width - menuWidth(menu) - 2)); }
    private int menuY(Firefox.Menu menu) { return Math.clamp(Math.round(pageY + menu.y() * pageH) + 2, 4, Math.max(4, height - menuRows(menu) * ROW - 8)); }

    private void menu(GuiGraphicsExtractor graphics) {
        var menu = browser.menu;
        if (menu != shownMenu) {
            shownMenu = menu;
            menuScroll = 0;
            if (menu != null) for (int i = 0; i < menu.items().size(); i++)
                if (menu.items().get(i).selected()) menuScroll = Math.clamp(i - 3, 0, menu.items().size() - menuRows(menu));
        }
        if (menu == null) return;
        int x = menuX(menu), y = menuY(menu), w = menuWidth(menu), rows = menuRows(menu);
        graphics.nextStratum();
        graphics.fill(x, y - 3, x + w, y + rows * ROW + 3, 0xfa171b25);
        Glass.roundOutline(graphics, x, y - 3, w, rows * ROW + 6, 2, 1, Glass.alpha(Glass.activeAccent(MenuBackdrops.screenTheme()), 150));
        for (int i = 0; i < rows; i++) {
            var item = menu.items().get(i + menuScroll);
            int rowY = y + i * ROW;
            if (item.enabled() && over(graphics, x, rowY, w, ROW)) graphics.fill(x + 2, rowY, x + w - 2, rowY + ROW, 0x40ffffff);
            else if (item.selected()) graphics.fill(x + 2, rowY, x + w - 2, rowY + ROW, 0x24ffffff);
            LegacyMenuFont.SMALL.aligned(graphics, LegacyMenuFont.SMALL.fit(LanguageManager.translate(item.label()), w - 14), x + 7, rowY + ROW / 2f,
                    item.enabled() ? 0xfff2f3f5 : 0xff7d8896);
        }
    }

    private void choose(double px, double py) {
        var menu = browser.menu;
        int x = menuX(menu), y = menuY(menu), row = (int)Math.floor((py - y) / ROW);
        boolean inside = px >= x && px < x + menuWidth(menu) && row >= 0 && row < menuRows(menu);
        if (inside && !menu.items().get(row + menuScroll).enabled()) return;
        browser.menu = null;
        firefox.send("choose", "index", inside ? row + menuScroll : -1);
    }

    // Input

    private boolean inPage(double x, double y) {
        return firefox.running() && firefox.state().ready() && x >= pageX && y >= pageY && x < pageX + pageW && y < pageY + pageH;
    }

    private static int bit(int button) { return switch (button) { case 0 -> 1; case 2 -> 2; default -> 4; }; }

    private static int index(MouseButtonEvent event) { return event.isLeftMouse() ? 0 : event.isMiddleMouse() ? 1 : event.isRightMouse() ? 2 : -1; }

    private static int modifiers(net.minecraft.client.input.InputWithModifiers input) {
        return (input.hasShiftDown() ? 1 : 0) | (input.hasControlDown() ? 2 : 0) | (input.hasAltDown() ? 4 : 0);
    }

    private void mouse(String action, int button) {
        sentX = mouseX;
        sentY = mouseY;
        firefox.send("mouse", "action", action, "button", button, "buttons", held, "clicks", action.equals("mousemove") ? 0 : clicks,
                "x", Math.clamp((mouseX - pageX) / pageW, 0, 1), "y", Math.clamp((mouseY - pageY) / pageH, 0, 1));
    }

    @Override public void mouseMoved(double x, double y) {
        mouseX = x;
        mouseY = y;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        mouseMoved(event.x(), event.y());
        if (browser.menu != null) {
            choose(event.x(), event.y());
            return true;
        }
        if (event.isMouse4() || event.isMouse5()) {
            firefox.send(event.isMouse4() ? "back" : "forward");
            return true;
        }
        int button = index(event);
        if (button < 0) return false;
        for (var spot : List.copyOf(spots)) if (spot.contains(event.x(), event.y())) {
            Runnable action = button == 0 ? spot.action : button == 1 ? spot.middle : null;
            if (action != null) action.run();
            return true;
        }
        if (inPage(event.x(), event.y())) {
            setFocused(null);
            address.setFocused(false);
            long now = System.currentTimeMillis();
            clicks = button == lastButton && now - lastClick < 400 && Math.hypot(event.x() - clickX, event.y() - clickY) < 3 ? clicks % 3 + 1 : 1;
            lastButton = button;
            lastClick = now;
            clickX = event.x();
            clickY = event.y();
            mouse("mousemove", 0);
            held |= bit(button);
            mouse("mousedown", button);
            return true;
        }
        boolean before = address.isFocused(), used = super.mouseClicked(event, twice);
        if (!before && address.isFocused()) selectAddress();
        else if (!used) setFocused(null);
        return used;
    }

    private void selectAddress() {
        setFocused(address);
        address.moveCursorToEnd(false);
        address.setHighlightPos(0);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        int button = index(event);
        if (button >= 0 && (held & bit(button)) != 0) {
            mouseMoved(event.x(), event.y());
            held &= ~bit(button);
            mouse("mouseup", button);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        var menu = browser.menu;
        if (menu != null) {
            menuScroll = Math.clamp(menuScroll - (int)Math.signum(vertical) * 3, 0, menu.items().size() - menuRows(menu));
            return true;
        }
        if (!inPage(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        mouseMoved(x, y);
        firefox.send("wheel", "x", (x - pageX) / pageW, "y", (y - pageY) / pageH, "dx", -horizontal * 3, "dy", -vertical * 3,
                "modifiers", minecraft.hasControlDown() ? 2 : 0);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        boolean control = event.hasControlDownWithQuirk(), alt = event.hasAltDown();
        char letter = event.keycode() > 32 && event.keycode() < 127 ? Character.toLowerCase((char)event.keycode()) : 0;
        if (event.isEscape()) {
            if (browser.menu != null) {
                browser.menu = null;
                firefox.send("choose", "index", -1);
            } else if (address.isFocused()) {
                address.setValue(shownAddress);
                address.setFocused(false);
                setFocused(null);
            } else if (fullscreen()) firefox.send("window");
            else onClose();
            return true;
        }
        if (firefox.running()) {
            var state = firefox.state();
            if (control && !alt) switch (letter) {
                case 't' -> { browser.newTab(); return true; }
                case 'w' -> { firefox.send("close", "index", state.selected()); return true; }
                case 'l' -> { selectAddress(); return true; }
                case 'r' -> { firefox.send("reload"); return true; }
                default -> { }
            }
            if (control && key == InputConstants.KEY_TAB && !state.tabs().isEmpty()) {
                firefox.send("select", "index", Math.floorMod(state.selected() + (event.hasShiftDown() ? -1 : 1), state.tabs().size()));
                return true;
            }
            if (key == InputConstants.KEY_F5) {
                firefox.send("reload");
                return true;
            }
            if (alt && !control && (event.isLeft() || event.isRight())) {
                firefox.send(event.isLeft() ? "back" : "forward");
                return true;
            }
        }
        if (address.isFocused()) {
            if (event.isConfirmation() && letter == 0 && key != InputConstants.KEY_SPACE) {
                if (!address.getValue().isBlank()) firefox.send("open", "url", browser.address(address.getValue()), "tab", false);
                address.setFocused(false);
                setFocused(null);
                shownAddress = "";
                return true;
            }
            address.keyPressed(event);
            return true;
        }
        if (!firefox.running()) return super.keyPressed(event);
        String name = KEYS.get(key);
        if (name != null) firefox.send("key", "key", name, "action", "keydown", "modifiers", modifiers(event), "repeat", event.repeat());
        // The right Alt key writes letters on many keyboards and also counts as Ctrl.
        else if (control && !alt && letter != 0 && SHORTCUTS.indexOf(letter) >= 0) {
            if (letter == 'v') firefox.send("key", "key", "v", "action", "keydown", "modifiers", modifiers(event), "paste", minecraft.keyboardHandler.getClipboard());
            else firefox.send("key", "key", String.valueOf(letter), "action", "keydown", "modifiers", modifiers(event));
        }
        return true;
    }

    @Override public boolean keyReleased(KeyEvent event) {
        String name = KEYS.get(event.key());
        if (name != null && pageFocused() && !event.isEscape()) firefox.send("key", "key", name, "action", "keyup", "modifiers", modifiers(event));
        return super.keyReleased(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        if (address.isFocused()) return address.charTyped(event);
        if (!pageFocused() || !event.isAllowedChatCharacter() && event.codepoint() != '§') return false;
        firefox.send("text", "text", event.codepointAsString());
        return true;
    }

    @Override public void onClose() {
        browser.browserClosed(this);
        minecraft.gui.setScreen(parent);
    }
    @Override public boolean isPauseScreen() { return false; }
}
