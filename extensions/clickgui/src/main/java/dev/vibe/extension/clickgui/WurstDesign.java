package dev.vibe.extension.clickgui;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudPrimitives;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class WurstDesign extends PanelDesign {
    WurstDesign() { super(Glass.Theme.WURST, 0x80404040, 0x80101010, 0xfff0f0f0, 0xff00d900); }

    @Override public int columnWidth(int viewport, int categories) {
        return Math.clamp((viewport - 24 - 12 * (categories - 1)) / categories, 104, 126);
    }
    @Override public int headerHeight() { return 13; }
    @Override public int rowHeight() { return 13; }
    @Override public int columnRadius() { return 0; }
    @Override public boolean settingsWindows() { return true; }
    @Override public boolean plainPopups() { return true; }
    @Override public boolean square() { return true; }
    @Override public int settingHeight(Option option, int fallback) { return option.numeric() || option.editableText() ? 25 : 13; }
    @Override public int choiceHeight(Option option, int fallback) { return 13; }

    @Override public void column(GuiGraphicsExtractor g, int x, int y, int w, int h, String category) {
        // A settings window can lie over other panels, so it hides what is below it.
        if (category.startsWith("Settings:")) fill(g, x, y, w, h, 0xf4353535);
        else fill(g, x, y + headerHeight(), w, h - headerHeight(), surface);
        outline(g, x - 1, y - 1, w + 2, h + 2, border);
    }

    /** The clear, half see-through boxes of Wurst's own ClickGUI. */
    @Override public void button(GuiGraphicsExtractor g, Role role, String label, String detail, int x, int y, int w, int h,
                                 boolean on, boolean hot, float animation, String group) {
        switch (role) {
            case HEADER -> {
                fill(g, x, y, w, h, 0x80101010);
                plainText(g, label, x + 2, y, w - 16, h, text);
                int size = 9, bx = x + w - size - 2, by = y + 2;
                hot = hot && g.mouseX() >= bx - 2;
                box(g, bx, by, size, size, hot);
                if (detail.equals("x")) {
                    int red = hot ? 0xffff0000 : 0xffd90000;
                    HudPrimitives.line(g, bx + 2, by + 2, bx + size - 2, by + size - 2, 1.4f, red);
                    HudPrimitives.line(g, bx + 2, by + size - 2, bx + size - 2, by + 2, 1.4f, red);
                } else triangle(g, bx + size / 2f, by + size / 2f, !detail.equals("+"), hot);
            }
            case MODULE -> {
                int top = y + 2, size = h - 2;
                fill(g, x + 1, top, w - 2, size, on ? hot ? 0xc000ff00 : 0x8000ff00 : hot ? 0xc0404040 : 0x80404040);
                outline(g, x + 1, top, w - 2, size, border);
                var font = Minecraft.getInstance().font;
                int room = w - 4 - (detail.isEmpty() ? 0 : 11), textW = Math.min(room, font.width(label));
                plainText(g, label, x + 2 + (room - textW) / 2, top, room, size, text);
            }
            case ARROW -> {
                if (hot) fill(g, x, y + 2, w - 1, h - 2, 0x60404040);
                fill(g, x, y + 2, 1, h - 2, border);
                triangle(g, x + w / 2f, y + 2 + (h - 2) / 2f, on, hot);
            }
            case TOGGLE, CHOICE -> {
                int size = Math.min(h, 11);
                box(g, x, y, size, size, hot);
                if (on) {
                    int green = hot ? 0xff00ff00 : 0xff00d900;
                    HudPrimitives.line(g, x + 2.5f, y + 5.5f, x + 4.7f, y + 8, 1.6f, green);
                    HudPrimitives.line(g, x + 4.7f, y + 8, x + 8.7f, y + 2.5f, 1.6f, green);
                }
                if (role == Role.CHOICE) plainText(g, label, x + size + 2, y, w - size - 2, size, text);
            }
            case VALUE -> {
                box(g, x, y, w, h, hot);
                int arrow = detail.isEmpty() ? 0 : 11;
                plainText(g, label, x + 3, y, w - 5 - arrow, h, text);
                if (arrow > 0) {
                    fill(g, x + w - arrow, y, 1, h, border);
                    triangle(g, x + w - arrow / 2f, y + h / 2f, on, hot);
                }
            }
            default -> {
                box(g, x, y, w, h, hot || on);
                var font = Minecraft.getInstance().font;
                int textW = Math.min(w - 4, font.width(label));
                plainText(g, label, x + (w - textW) / 2, y, w - 4, h, text);
            }
        }
    }

    private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hot) {
        fill(g, x, y, w, h, hot ? 0xc0404040 : 0x80404040);
        outline(g, x, y, w, h, 0x80101010);
    }

    /** Green and down opens, red and up closes. */
    private static void triangle(GuiGraphicsExtractor g, float cx, float cy, boolean up, boolean hot) {
        int color = up ? hot ? 0xffff0000 : 0xffd90000 : hot ? 0xff00ff00 : 0xff00d900;
        g.pose().pushMatrix().translate(cx, cy).scale(.5f);
        for (int row = 0; row < 6; row++) {
            int inset = up ? 5 - row : row;
            g.fill(-6 + inset, -3 + row, 6 - inset, -2 + row, color);
        }
        g.pose().popMatrix();
    }

    /** Rows of a settings window: a box, a slider under its name, or a name with a list beside it. */
    @Override public boolean setting(ClickGui gui, Option option, int x, int y, int w, int h, String group) {
        var font = Minecraft.getInstance().font;
        y += 2;
        if (option.numeric()) {
            gui.gauge(new ClickGui.Gauge(option, x + 4, x + w - 4, y + 16, 6, y, h - 2, 0, group, true, false));
        } else if (option.editableText()) {
            gui.label(null, option.label(), x, y, w, 10, text);
            gui.edit(option, x + 1, y + 10, w - 2, 12);
        } else if (ClickGui.isSwitch(option)) {
            var toggle = gui.control(Role.TOGGLE, "", "", x, y, 11, 11, option.on(), option.on(), group, () -> { option.adjust(1); gui.saved(); });
            toggle.hitbox = new ClickGui.Area(x, y, w, 11, "Boolean");
            gui.label(null, ClickGui.keyed(null, option.label(), option, null, w - 13), x + 13, y, w - 13, 11, text);
        } else if (option.color()) {
            gui.label(null, option.label(), x, y, w - 30, 11, text);
            int bottom = y + 11;
            var swatch = gui.control(Role.SWATCH, option.label(), "", x + w - 26, y, 26, 11, false, false, "", () -> gui.openColorPicker(option, x + w, bottom));
            swatch.swatch = option;
        } else {
            int boxW = option.choices().stream().mapToInt(font::width).max().orElse(option.action() ? font.width(option.display()) : 0) + 18;
            boxW = Math.clamp(Math.min(boxW, w - font.width(option.label()) - 5), Math.min(44, w / 2), w * 2 / 3);
            int boxX = x + w - boxW, bottom = y + 11, wide = boxW;
            gui.label(null, ClickGui.keyed(null, option.label(), option, null, w - boxW - 3), x, y, w - boxW - 3, 11, text);
            gui.control(Role.VALUE, option.display(), "⌄", boxX, y, boxW, 11, gui.choicesOpen(option), false, group, () -> {
                if (gui.opensElsewhere(option)) return;
                if (!option.multi()) gui.openModePopup(option, boxX, bottom, wide);
                else gui.toggleChoices(option);
            });
        }
        return true;
    }

    @Override public boolean scrollThumb(GuiGraphicsExtractor g, int right, int y, int h) {
        fill(g, right - 1, y, 2, h, 0xc0101010);
        return true;
    }

    @Override public boolean gauge(GuiGraphicsExtractor g, ClickGui.Gauge gauge, int lower, int upper, int accent) {
        String value = gauge.option().display();
        int left = gauge.left() - 4, right = gauge.right() + 4, valueW = Minecraft.getInstance().font.width(value), y = gauge.y();
        plainText(g, gauge.option().label(), left, gauge.rowY(), right - left - valueW - 4, 11, text);
        plainText(g, value, right - valueW, gauge.rowY(), valueW + 1, 11, text);
        fill(g, left, y - 1, right - left, 3, 0x80404040);
        fill(g, gauge.left() + lower, y - 1, upper - lower, 3, 0x80101010);
        outline(g, left - 1, y - 2, right - left + 2, 5, 0x80101010);
        boolean hot = g.mouseX() >= left && g.mouseX() < right && Math.abs(g.mouseY() - y) <= 5;
        float width = gauge.right() - gauge.left();
        if (gauge.option().ranged()) knob(g, gauge.left() + lower, y, lower / width, hot);
        knob(g, gauge.left() + upper, y, upper / width, hot);
        return true;
    }

    /** The knob runs from green to red with its value. */
    private static void knob(GuiGraphicsExtractor g, int x, int y, float amount, boolean hot) {
        int red = Math.round(255 * Math.min(1, amount * 2)), green = Math.round(255 * Math.min(1, 2 - amount * 2));
        fill(g, x - 4, y - 3, 8, 8, (hot ? 0xff : 0xc0) << 24 | red << 16 | green << 8);
        outline(g, x - 5, y - 4, 10, 10, 0x80101010);
    }
}
