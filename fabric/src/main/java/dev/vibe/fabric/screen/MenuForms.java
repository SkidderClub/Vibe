package dev.vibe.fabric.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;

/** The menu theme for Minecraft's own screens outside a world. */
public final class MenuForms {
    private static final int TITLE = 36, LABEL = 14, GAP = 6, SIDE = 18;

    private MenuForms() { }

    /** Whether the backdrop and the controls of this screen follow the theme. */
    public static boolean themed(Screen screen) {
        return screen != null && dev.vibe.fabric.VibeFabric.MODULES != null && MenuBackdrops.outside() && screen.getClass().getName().startsWith("net.minecraft.");
    }

    /** Small forms and questions stand on a panel. */
    static boolean form(Screen screen) {
        return entry(screen) || screen instanceof ConfirmScreen || screen instanceof AlertScreen || LoadingView.covers(screen);
    }

    private static boolean entry(Screen screen) { return screen instanceof DirectJoinServerScreen || screen instanceof ManageServerScreen; }

    private static List<AbstractWidget> widgets(Screen screen) {
        var result = new ArrayList<AbstractWidget>();
        // Buttons that other mods put into the corners stay where they are.
        for (var child : screen.children())
            if (child instanceof AbstractWidget widget && widget.isVisible()
                    && (!entry(screen) || Math.abs(widget.getX() + widget.getWidth() / 2 - screen.width / 2) <= 110)) result.add(widget);
        return result;
    }

    /** Moves the fields and buttons of a server form into one centred card. */
    public static void layout(Screen screen) {
        if (!themed(screen)) return;
        var widgets = widgets(screen);
        int fields = (int)widgets.stream().filter(EditBox.class::isInstance).count(), others = widgets.size() - fields;
        // The last two buttons share a row.
        int rows = others - (others > 1 ? 1 : 0);
        int width = Math.min(240, screen.width - 24 - 2 * SIDE), left = (screen.width - width) / 2;
        int height = TITLE + fields * (LABEL + 20 + GAP) + rows * (20 + GAP) + 10;
        int y = Math.max(TITLE, (screen.height - height) / 2 + TITLE), half = (width - GAP) / 2, at = 0;
        for (var widget : widgets) if (widget instanceof EditBox) {
            widget.setRectangle(width, 20, left, y + LABEL);
            y += LABEL + 20 + GAP;
        }
        y += 4;
        for (var widget : widgets) if (!(widget instanceof EditBox)) {
            int remaining = others - at++;
            boolean pair = others > 1 && remaining <= 2;
            widget.setRectangle(pair ? half : width, 20, pair && remaining == 1 ? left + width - half : left, y);
            if (!pair || remaining == 1) y += 20 + GAP;
        }
    }

    /** False leaves the panorama to Minecraft. */
    public static boolean backdrop(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) return false;
        MenuBackdrops.draw(graphics);
        return true;
    }

    public static void snow(GuiGraphicsExtractor graphics) { MenuSnow.draw(graphics); }

    /** Long lists print light text, so they get a darker background. */
    public static boolean shade(GuiGraphicsExtractor graphics, Screen screen) {
        if (!themed(screen)) return false;
        if (!form(screen)) graphics.fill(0, 0, screen.width, screen.height, 0x70060a12);
        return true;
    }

    /** "Saving world" and the like, which only consist of one line. */
    public static boolean message(GuiGraphicsExtractor graphics, Screen screen) {
        if (!(screen instanceof net.minecraft.client.gui.screens.GenericMessageScreen) || !themed(screen)) return false;
        LoadingView.draw(graphics, screen.width, screen.height, screen.getTitle().getString(), "", -1, false);
        return true;
    }

    public static void panel(GuiGraphicsExtractor graphics, Screen screen) {
        if (!themed(screen) || !form(screen) || LoadingView.covers(screen)) return;
        var widgets = widgets(screen);
        if (widgets.isEmpty()) return;
        int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = 0, bottom = 0;
        for (var widget : widgets) {
            left = Math.min(left, widget.getX());
            top = Math.min(top, widget.getY());
            right = Math.max(right, widget.getX() + widget.getWidth());
            bottom = Math.max(bottom, widget.getY() + widget.getHeight());
        }
        top -= entry(screen) ? TITLE + LABEL : 14;
        left = Math.max(4, left - SIDE);
        right = Math.min(screen.width - 4, right + SIDE);
        top = Math.max(2, top);
        bottom = Math.min(screen.height - 2, bottom + 14);
        Glass.panel(graphics, MenuBackdrops.screenTheme(), left, top, right - left, bottom - top);
    }

    /** The heading of a server form. */
    public static void title(GuiGraphicsExtractor graphics, Screen screen, String title) {
        var fields = widgets(screen).stream().filter(EditBox.class::isInstance).toList();
        int top = fields.isEmpty() ? TITLE : fields.getFirst().getY() - LABEL - TITLE;
        var face = MenuBackdrops.screenTheme() == Glass.Theme.WIIMENU ? Wii.TITLE : LegacyMenuFont.LARGE_BOLD;
        face.centered(graphics, face.fit(title, 240), 0, top + 4, screen.width, TITLE - 6, Glass.TEXT);
    }

    /** The label above the field with the given number. */
    public static void label(GuiGraphicsExtractor graphics, Screen screen, String label, int index) {
        var fields = widgets(screen).stream().filter(EditBox.class::isInstance).toList();
        if (index >= fields.size()) return;
        var field = fields.get(index);
        LegacyMenuFont.SMALL.aligned(graphics, label, field.getX() + 1, field.getY() - LABEL / 2f, Glass.MUTED);
    }

    /** Whether controls on the current screen are drawn in the theme. */
    public static boolean active() { return themed(Minecraft.getInstance().gui.screen()); }

    public static void face(GuiGraphicsExtractor graphics, AbstractWidget button) {
        Glass.buttonFace(graphics, Minecraft.getInstance().font, MenuBackdrops.screenTheme(), button.getX(), button.getY(), button.getWidth(),
                button.getHeight(), button.getMessage().getString(), "", 0, button.isHovered() || button.isFocused() ? 1 : 0, false, button.active);
    }

    public static void field(GuiGraphicsExtractor graphics, AbstractWidget field) {
        Glass.field(graphics, MenuBackdrops.screenTheme(), field.getX(), field.getY(), field.getWidth(), field.getHeight(), field.isFocused());
    }

    public static void slider(GuiGraphicsExtractor graphics, AbstractWidget slider, double value) {
        var theme = MenuBackdrops.screenTheme();
        int x = slider.getX(), y = slider.getY(), w = slider.getWidth(), h = slider.getHeight();
        Glass.field(graphics, theme, x, y, w, h, slider.isHovered() || slider.isFocused());
        int knob = x + (int)(value * (w - 8)), accent = Glass.activeAccent(theme);
        if (knob > x + 2) Glass.round(graphics, x + 1, y + 1, knob + 3 - x, h - 2, Math.min(theme.radius, 6), Glass.alpha(accent, 70));
        Glass.round(graphics, knob + 1, y + 2, 6, h - 4, Math.min(theme.radius, 3), accent);
        boolean wii = theme == Glass.Theme.WIIMENU;
        var face = wii ? Wii.BODY : LegacyMenuFont.SMALL;
        face.centered(graphics, face.fit(slider.getMessage().getString(), w - 8), x, y, w, h, wii ? Wii.INK : slider.active ? Glass.TEXT : Glass.MUTED);
    }
}
