package dev.vibe.fabric.screen;

import static com.mojang.blaze3d.platform.InputConstants.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.SettingKeys;
import dev.vibe.language.LanguageManager;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** The Legacy keyboard and module list with 26.4's physical key mappings. */
public final class KeybindScreen extends Screen {
    private static final int[][] ROWS = {
        {KEY_ESCAPE, KEY_F1, KEY_F2, KEY_F3, KEY_F4, KEY_F5, KEY_F6, KEY_F7, KEY_F8, KEY_F9, KEY_F10, KEY_F11, KEY_F12},
        {KEY_GRAVE, KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9, KEY_0, KEY_MINUS, KEY_EQUALS, KEY_BACKSPACE},
        {KEY_TAB, KEY_Q, KEY_W, KEY_E, KEY_R, KEY_T, KEY_Y, KEY_U, KEY_I, KEY_O, KEY_P, KEY_LBRACKET, KEY_RBRACKET, KEY_BACKSLASH},
        {KEY_CAPSLOCK, KEY_A, KEY_S, KEY_D, KEY_F, KEY_G, KEY_H, KEY_J, KEY_K, KEY_L, KEY_SEMICOLON, KEY_APOSTROPHE, KEY_RETURN},
        {KEY_LSHIFT, KEY_Z, KEY_X, KEY_C, KEY_V, KEY_B, KEY_N, KEY_M, KEY_COMMA, KEY_PERIOD, KEY_SLASH, KEY_RSHIFT},
        {KEY_LCONTROL, KEY_LALT, KEY_SPACE, KEY_RALT, KEY_RCONTROL}
    };

    private final Screen parent;
    private InputConstants.Key selected;
    private List<Entry> entries;
    private int x, y, w, h, sidebar, listScroll, visibleRows, keyLeft, keyWidth;

    public KeybindScreen(Screen parent) {
        super(Component.literal("Keybind editor"));
        this.parent = parent;
    }

    @Override protected void init() {
        w = Math.min(820, width - 16);
        h = Math.min(390, height - 28);
        x = (width - w) / 2;
        y = Math.max(14, (height - h) / 2);
        sidebar = Math.min(206, w / 3);
        keyLeft = x + sidebar + 26;
        keyWidth = x + w - 14 - keyLeft;
        entries = entries();
        if (selected == null) selected = entries.stream().map(Entry::key)
                .filter(key -> !key.equals(UNKNOWN)).findFirst().orElse(UNKNOWN);
        int bottom = y + h - 13;
        int first = y + 66;
        visibleRows = Math.max(0, (bottom - first + 2) / 20);
        listScroll = Math.clamp(listScroll, 0, Math.max(0, entries.size() - visibleRows));
        for (int slot = 0; slot < visibleRows && listScroll + slot < entries.size(); slot++) {
            Entry entry = entries.get(listScroll + slot);
            InputConstants.Key key = entry.key;
            boolean checked = !selected.equals(UNKNOWN) && key.equals(selected);
            String status = checked ? "[x]" : key.equals(UNKNOWN) ? "[ ]" : "[" + label(key) + "]";
            var row = addRenderableWidget(new Cell(x + 15, first + slot * 20, sidebar - 8, 18, entry.name,
                    status, checked, !key.equals(UNKNOWN), false, () -> {
                        if (selected.equals(UNKNOWN)) return;
                        entry.set.accept(checked ? UNKNOWN : selected);
                        rebuildWidgets();
                    }));
            row.setTooltip(Tooltip.create(Component.literal(entry.name)));
        }

        int top = y + 93;
        int step = Math.clamp((bottom - 26 - top) / ROWS.length, 13, 34);
        int capHeight = Math.min(25, step - 3);
        for (int[] row : ROWS) {
            int total = 0;
            for (int code : row) total += desiredWidth(Type.KEYBOARD.getOrCreate(code)) + 3;
            double scale = Math.min(1, (keyWidth + 3) / (double)total);
            int start = keyLeft + Math.max(0, (keyWidth - (int)Math.round((total - 3) * scale)) / 2), offset = 0;
            for (int code : row) {
                var key = Type.KEYBOARD.getOrCreate(code);
                int desired = desiredWidth(key);
                int left = start + (int)Math.round(offset * scale);
                int right = start + (int)Math.round((offset + desired) * scale);
                List<String> assigned = boundNames(key);
                var cell = addRenderableWidget(new Cell(left, top, Math.max(1, right - left), capHeight,
                        label(key), "", key.equals(selected), !assigned.isEmpty(), true, () -> {
                            selected = key;
                            rebuildWidgets();
                        }));
                if (!assigned.isEmpty()) cell.setTooltip(Tooltip.create(Component.literal(String.join(", ", assigned))));
                offset += desired + 3;
            }
            top += step;
        }
        if (!selected.equals(UNKNOWN)) {
            String label = LanguageManager.translate("Unbind all");
            addRenderableWidget(new Cell(keyLeft, Math.min(bottom - 18, top + 5), font.width(label) + 16, 18,
                    label, "", false, false, true, () -> { VibeFabric.clearModuleKey(selected); rebuildWidgets(); }));
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, 0xd90a0a0d);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        SkeetToolPaint.window(graphics, font, x, y, w, h, "Keybind editor", "select a key | click modules to add or remove");
        SkeetToolPaint.panel(graphics, font, x + 12, y + 43, sidebar, h - 56, "Modules");
        SkeetToolPaint.panel(graphics, font, keyLeft - 3, y + 42, keyWidth + 6, h - 55, "Keyboard");
        var bound = selected.equals(UNKNOWN) ? List.<String>of() : boundNames(selected);
        String summary = selected.equals(UNKNOWN) ? LanguageManager.translate("Choose a key")
                : label(selected) + "  |  " + bound.size() + " module(s)";
        graphics.text(font, summary, keyLeft, y + 63, selected.equals(UNKNOWN) ? SkeetToolPaint.MUTED : SkeetToolPaint.accent(.1F), true);
        if (!selected.equals(UNKNOWN)) {
            String text = bound.isEmpty() ? LanguageManager.translate("No modules bound") : String.join(", ", bound);
            graphics.text(font, font.plainSubstrByWidth(text, keyWidth), keyLeft, y + 75, SkeetToolPaint.MUTED, true);
        }
        if (visibleRows > 0 && entries.size() > visibleRows) {
            int track = h - 82, thumb = Math.max(12, track * visibleRows / entries.size());
            int top = y + 67 + (track - thumb) * listScroll / (entries.size() - visibleRows);
            graphics.fill(x + sidebar + 7, top, x + sidebar + 9, top + thumb, SkeetToolPaint.accent(.2F));
        }
        super.extractRenderState(graphics);
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (mx < x + 12 || mx >= x + 12 + sidebar || my < y + 43 || my >= y + h - 13)
            return super.mouseScrolled(mx, my, horizontal, vertical);
        listScroll -= 2 * (int)Math.signum(vertical);
        rebuildWidgets();
        return true;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private List<String> boundNames(InputConstants.Key key) {
        return entries.stream().filter(entry -> entry.key.equals(key)).map(Entry::name).toList();
    }

    private record Entry(String name, InputConstants.Key key, Consumer<InputConstants.Key> set) { }

    /** The modules, then the single settings that have a key. */
    private static List<Entry> entries() {
        var result = new ArrayList<Entry>();
        for (Module module : VibeFabric.bindableModules())
            result.add(new Entry(module.name(), VibeFabric.moduleKey(module), key -> VibeFabric.setModuleKey(module, key)));
        for (var bound : SettingKeys.bound(VibeFabric.MODULES)) result.add(new Entry(bound.name(), bound.key(), key -> {
            SettingKeys.set(bound.target(), key);
            VibeFabric.saveSettings();
        }));
        return result;
    }

    private int desiredWidth(InputConstants.Key key) {
        return key.getValue() == KEY_SPACE ? 118 : Math.clamp(font.width(label(key)) + 10, 27, 48);
    }

    private static String label(InputConstants.Key key) {
        return switch (key.getValue()) {
            case KEY_ESCAPE -> "Esc";
            case KEY_BACKSPACE -> "Bksp";
            case KEY_CAPSLOCK -> "Caps";
            case KEY_LSHIFT, KEY_RSHIFT -> "Shift";
            case KEY_LCONTROL, KEY_RCONTROL -> "Ctrl";
            case KEY_LALT, KEY_RALT -> "Alt";
            default -> key.getDisplayName().getString();
        };
    }

    private final class Cell extends AbstractButton {
        private final Runnable click;
        private final String detail;
        private final boolean checked, occupied, centered;

        Cell(int x, int y, int w, int h, String label, String detail, boolean checked, boolean occupied, boolean centered, Runnable click) {
            super(x, y, w, h, Component.literal(label));
            this.detail = detail;
            this.checked = checked;
            this.occupied = occupied;
            this.centered = centered;
            this.click = click;
        }

        @Override public void onPress(InputWithModifiers input) { click.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput narration) { defaultButtonNarrationText(narration); }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            int x = getX(), y = getY();
            int color = checked ? SkeetToolPaint.accent(.1F) : SkeetToolPaint.TEXT;
            SkeetToolPaint.row(graphics, x, y, width, height, checked, isHovered() || isFocused() || occupied && !centered);
            if (centered && occupied && !checked) SkeetToolPaint.border(graphics, x, y, width, height, SkeetToolPaint.accent(.4F));
            int reserved = detail.isEmpty() ? 0 : font.width(detail) + 6;
            String label = font.plainSubstrByWidth(getMessage().getString(), Math.max(0, width - reserved - (centered ? 2 : 12)));
            int top = y + Glass.capTop(height);
            int left = centered ? x + (width - font.width(label)) / 2 : x + 6;
            graphics.text(font, label, left, top, color, true);
            if (!detail.isEmpty())
                graphics.text(font, detail, x + width - 6 - font.width(detail), top,
                        checked ? color : SkeetToolPaint.MUTED, true);
        }
    }
}
