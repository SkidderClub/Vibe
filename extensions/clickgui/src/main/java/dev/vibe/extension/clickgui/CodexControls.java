package dev.vibe.extension.clickgui;

import static dev.vibe.extension.clickgui.CodexClickView.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.Glass;
import java.util.List;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/** Inline controls in the Vibex settings card. Rows share geometry between drawing and input. */
final class CodexControls {
    private CodexControls() { }

    static void toggle(GuiGraphicsExtractor g, int x, int y, boolean on, boolean hot) {
        Glass.round(g, x, y, 19, 10, 5, on ? hot ? 0xffe4eaff : ACCENT : hot ? 0xff636783 : 0xff484b60);
        Glass.round(g, x + (on ? 10 : 1), y + 1, 8, 8, 4, on ? SIDE : 0xfff0f1fc);
    }

    static final class Row {
        final Option option;
        private final int width, controlWidth, valueWidth;
        private final boolean segments;

        Row(Option option, int width) {
            this.option = option;
            this.width = width;
            int available = Math.min(154, width / 2);
            boolean toggle = ClickGui.isSwitch(option) && !option.multi();
            controlWidth = toggle ? 19 : available;
            valueWidth = option.numeric() ? Math.min(available - 24,
                    Math.max(option.ranged() ? 47 : 26, (int)Math.ceil(COPY.width(option.display())) + 9)) : 0;
            List<String> choices = option.choices();
            segments = !toggle && !option.multi() && !option.color() && choices.size() >= 2 && choices.size() <= 3
                    && choices.stream().allMatch(s -> COPY.width(s) + 10 <= available / choices.size());
        }

        int labelWidth() { return Math.max(1, width - controlWidth - 24); }
        Box control(int x, int top, int height) {
            return new Box(x + width - 8 - controlWidth, top + (height - 14) / 2, controlWidth, 14);
        }
        int trackEnd(Box box) { return box.right() - valueWidth - 9; }
        boolean segmented() { return segments; }

        String segmentAt(Box box, double x) {
            var choices = option.choices();
            int index = (int)((x - box.x()) * choices.size() / box.w());
            return choices.get(Math.clamp(index, 0, choices.size() - 1));
        }

        void draw(GuiGraphicsExtractor g, Box box, boolean hot) {
            int x = box.x(), y = box.y(), w = box.w(), h = box.h();
            if (ClickGui.isSwitch(option) && !option.multi()) {
                toggle(g, x, y + 2, option.on(), hot);
            } else if (option.numeric()) {
                int end = trackEnd(box);
                int low = option.ranged() ? thumb(x, end, option.lower()) : x;
                int high = thumb(x, end, option.upper());
                Glass.round(g, x, y + 6, end - x, 2, 1, 0xff484a60);
                if (high > low) Glass.round(g, low, y + 6, high - low, 2, 1, ACCENT);
                if (option.ranged()) Glass.round(g, low - 3, y + 4, 6, 6, 3, 0xfff2f4ff);
                Glass.round(g, high - 3, y + 4, 6, 6, 3, 0xfff2f4ff);
                Glass.round(g, box.right() - valueWidth, y, valueWidth, h, 4, hot ? EDGE : INPUT);
                COPY.centered(g, COPY.fit(option.display(), valueWidth - 3), box.right() - valueWidth, y, valueWidth, h, TEXT);
            } else if (segments) {
                Glass.round(g, x, y, w, h, 4, SIDE);
                List<String> choices = option.choices();
                String hover = hot && box.has(g.mouseX(), g.mouseY()) ? segmentAt(box, g.mouseX()) : null;
                for (int i = 0; i < choices.size(); i++) {
                    int left = x + w * i / choices.size(), right = x + w * (i + 1) / choices.size();
                    String value = choices.get(i);
                    boolean selected = option.selected(value);
                    if (selected || value.equals(hover))
                        Glass.round(g, left, y, right - left, h, 4, selected ? 0xff484d67 : SELECTED);
                    COPY.centered(g, value, left, y, right - left, h, selected ? 0xfff5f6ff : MUTED);
                }
            } else {
                Glass.round(g, x, y, w, h, 4, hot ? EDGE : INPUT);
                String value = option.display();
                if (value.length() > 160) value = value.substring(0, 157) + "…";
                boolean color = option.color();
                if (color) Glass.round(g, x + 3, y + 3, 8, 8, 3, option.argb() | 0xff000000);
                if (option.multi()) {
                    String labels = option.value().replace(",", ", ");
                    if (labels.isEmpty()) value = "None selected";
                    else if (COPY.width(labels) <= w - 21) value = labels;
                }
                boolean menu = !color && !option.choices().isEmpty();
                int inset = color ? 15 : 6;
                ClickThemeDesign.left(g, COPY, value.isBlank() ? "Empty" : value, x + inset, y, w - inset - 15, h, TEXT);
                icon(g, menu ? "collapse" : "edit", box.right() - 13, y + 2, 9, MUTED);
            }
        }

        private int thumb(int left, int right, double value) {
            double span = option.maximum() - option.minimum();
            return span <= 0 ? left : left + (int)Math.round((right - left) * Math.clamp((value - option.minimum()) / span, 0, 1));
        }
    }

    static final class Slider {
        private final int left, span;
        private final DoubleConsumer drag;

        Slider(Row row, Box box, double x) {
            left = box.x();
            span = Math.max(1, row.trackEnd(box) - left);
            drag = row.option.beginSlide(ratio(x));
        }

        private double ratio(double x) { return Math.clamp((x - left) / span, 0, 1); }
        void move(double x) { drag.accept(ratio(x)); }
    }

    static final class ChoiceMenu {
        private static final int STEP = 16, PAD = 3;
        final Option option;
        private final List<String> choices;
        private final Box bounds;
        private final int rows;
        private int first, cursor;

        ChoiceMenu(Option option, Box control, Box frame) {
            this.option = option;
            choices = List.copyOf(option.choices());
            int longest = (int)Math.ceil(choices.stream().mapToDouble(COPY::width).max().orElse(0));
            int width = Math.min(frame.w() - 10, Math.max(control.w(), longest + 33));
            rows = Math.min(choices.size(), Math.clamp((frame.h() - 18) / STEP, 1, 9));
            int height = rows * STEP + 2 * PAD;
            int y = control.bottom() + 2;
            if (y + height > frame.bottom() - 5) y = control.y() - height - 2;
            bounds = new Box(Math.max(frame.x() + 5, control.right() - width),
                    Math.clamp(y, frame.y() + 5, frame.bottom() - height - 5), width, height);
            for (int i = 0; i < choices.size(); i++) {
                if (option.selected(choices.get(i))) {
                    cursor = i;
                    break;
                }
            }
            first = Math.clamp(cursor - rows / 2, 0, choices.size() - rows);
        }

        String current() { return choices.get(cursor); }

        String choiceAt(double x, double y) {
            if (!bounds.has(x, y) || y < bounds.y() + PAD || y >= bounds.bottom() - PAD) return null;
            return choices.get(first + (int)(y - bounds.y() - PAD) / STEP);
        }

        void scroll(double delta) {
            first = Math.clamp(first - (int)Math.signum(delta) * 3, 0, choices.size() - rows);
            cursor = Math.clamp(cursor, first, first + rows - 1);
        }

        boolean key(KeyEvent event) {
            switch (event.key()) {
                case InputConstants.KEY_UP -> cursor = Math.floorMod(cursor - 1, choices.size());
                case InputConstants.KEY_DOWN -> cursor = (cursor + 1) % choices.size();
                default -> { return false; }
            }
            first = Math.clamp(first, Math.max(0, cursor + 1 - rows), Math.min(cursor, choices.size() - rows));
            return true;
        }

        void draw(GuiGraphicsExtractor g) {
            int x = bounds.x(), y = bounds.y(), w = bounds.w(), h = bounds.h();
            Glass.round(g, x - 1, y + 2, w + 2, h + 1, 6, 0x660d0e18);
            Glass.round(g, x, y, w, h, 5, 0xff282939);
            Glass.roundOutline(g, x, y, w, h, 5, .5f, 0xff50536b);
            String hover = choiceAt(g.mouseX(), g.mouseY());
            for (int i = 0; i < rows; i++) {
                String choice = choices.get(first + i);
                int top = y + PAD + i * STEP;
                boolean selected = option.selected(choice);
                if (hover == null ? first + i == cursor : choice.equals(hover))
                    Glass.round(g, x + PAD, top, w - 2 * PAD, STEP, 4, SELECTED);
                if (option.multi()) Glass.round(g, x + 7, top + 3, 10, 10, 3, selected ? ACCENT : EDGE);
                if (selected) icon(g, "check", x + 7, top + 3, 10, option.multi() ? SIDE : ACCENT);
                ClickThemeDesign.left(g, COPY, ClickGui.keyed(COPY, choice, option, choice, w - 29), x + 21, top, w - 29, STEP, selected ? TEXT : MUTED);
            }
            scrollbar(g, new Box(bounds.right() - 3, y + PAD, 2, rows * STEP), first * STEP, (choices.size() - rows) * STEP);
        }
    }
}
