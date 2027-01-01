package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Something between the settings of a module that draws itself and takes the mouse: a heading or a graph. */
public interface SettingWidget {
    record Frame(int x, int y, int w, int h) {
        public boolean has(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
    }

    /** Colours and font of the open menu.
     *  @param field behind a graph
     *  @param line  grid and other quiet lines */
    record Look(LegacyMenuFont face, int text, int muted, int accent, int field, int line) {
        public static Look of(LegacyMenuFont face, int text, int muted, int accent) {
            boolean light = (text >> 8 & 255) < 128;
            return new Look(face, text, muted, accent | 0xff000000, light ? 0x14000000 : 0x38000000, ClickThemeDesign.alpha(text, light ? 52 : 34));
        }
    }

    interface Drag { void move(double x, double y); }

    /** Pixels for a menu of the usual size. */
    int height();
    void draw(GuiGraphicsExtractor g, Frame frame, Look look);
    /** What the pressed mouse moves from now on, or null when nothing is there. */
    Drag press(Frame frame, double x, double y);
}
