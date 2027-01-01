package dev.vibe.fabric.screen;

import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A heading that folds the settings below it. */
public final class SettingHeading implements SettingWidget {
    private final String label;
    private final IntSupplier count;
    private boolean open;

    public SettingHeading(String label, boolean open, IntSupplier count) {
        this.label = label;
        this.open = open;
        this.count = count;
    }

    public boolean open() { return open; }
    @Override public int height() { return 18; }

    @Override public void draw(GuiGraphicsExtractor g, Frame f, Look look) {
        boolean hot = f.has(g.mouseX(), g.mouseY());
        float middle = f.y() + f.h() / 2f, unit = Math.min(3, f.h() / 6f), x = f.x() + 5;
        int tint = hot ? look.text() : look.accent();
        if (open) {
            HudPrimitives.line(g, x - unit, middle - unit / 2, x, middle + unit / 2, 1.1f, tint);
            HudPrimitives.line(g, x, middle + unit / 2, x + unit, middle - unit / 2, 1.1f, tint);
        } else {
            HudPrimitives.line(g, x - unit / 2, middle - unit, x + unit / 2, middle, 1.1f, tint);
            HudPrimitives.line(g, x + unit / 2, middle, x - unit / 2, middle + unit, 1.1f, tint);
        }
        String number = Integer.toString(count.getAsInt());
        float numberW = look.face().width(number);
        look.face().aligned(g, look.face().fit(label, (int)(f.w() - 18 - numberW)), f.x() + 12, middle, tint);
        look.face().aligned(g, number, f.x() + f.w() - 3 - numberW, middle, look.muted());
    }

    @Override public Drag press(Frame frame, double x, double y) {
        open = !open;
        return (toX, toY) -> { };
    }
}
