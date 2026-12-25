package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * A button in the top right corner of one of the game's screens. It is laid out and drawn at the scale of
 * Vibe's own menus, so neither the GUI scale option nor an enlarged inventory changes its size.
 */
final class CornerButton extends Glass.Control {
    static final int HEIGHT = 20, STEP = 24, MARGIN = 8;
    private final int preferredWidth;
    private int left, top = MARGIN, span;

    CornerButton(int width, String label, Runnable action) {
        super(MenuBackdrops.screenTheme(), 0, MARGIN, width, HEIGHT, label, false, action);
        preferredWidth = width;
    }

    /** Moves the button to a height given in menu units, and its clickable area to match. */
    void place(Screen screen, int y) {
        top = y;
        span = Math.min(preferredWidth, Math.max(1, MenuScale.menuWidth() - MARGIN * 2));
        left = MenuScale.menuWidth() - span - MARGIN;
        float unit = MenuScale.menuRatio() / ContainerScale.current(screen);
        int x = Math.round(left * unit), row = Math.round(top * unit);
        setRectangle(Math.round((left + span) * unit) - x, Math.round((top + HEIGHT) * unit) - row, x, row);
    }

    void backdrop(GuiGraphicsExtractor graphics) {
        if (visible) ContainerScale.extract(graphics, MenuScale.menuRatio(),
                () -> Glass.round(graphics, left, top, span, HEIGHT, HEIGHT / 2, 0xE6141C2B));
    }

    @Override protected void extractContents(GuiGraphicsExtractor graphics) {
        ContainerScale.extract(graphics, MenuScale.menuRatio(), () -> paint(graphics, left, top, span, HEIGHT));
    }
}
