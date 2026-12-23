package dev.vibe.fabric.screen;

import dev.vibe.ui.menu.FabricMenuThemes;
import dev.vibe.ui.menu.MenuTheme;
import java.awt.Color;
import java.io.IOException;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Legacy's custom theme editor keeps the working draft behind the controls as a live preview. */
final class MenuThemeEditor extends Screen {
    private final Screen parent;
    private final MenuTheme draft;
    private final boolean existing;
    private int x, y, w, h, step, controlsX, controlsW;
    private EditBox name;
    private boolean confirmDelete;
    private String status = "";

    MenuThemeEditor(Screen parent, MenuTheme draft, boolean existing) {
        super(Component.literal(existing ? "Edit theme" : "New theme"));
        this.parent = parent;
        this.draft = draft;
        this.existing = existing;
    }

    @Override protected void init() {
        w = Math.min(480, width - 24);
        h = Math.min(300, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        step = Math.max(20, (h - 120) / 4);
        controlsX = x + 84;
        controlsW = w - 98;
        name = new EditBox(font, controlsX + 8, row(0) + Glass.capTop(22), controlsW - 16, font.lineHeight,
                Component.literal("Name"));
        name.setBordered(false);
        name.setMaxLength(40);
        name.setValue(draft.name);
        name.setResponder(value -> draft.name = value);
        addRenderableWidget(name);
        button(controlsX, row(1), controlsW - 56, draft.shader.replaceFirst("\\.frag$", ""), false, () ->
                minecraft.gui.setScreen(new MenuThemeScreen(this, draft, shader -> {
                    draft.shader = shader;
                    draft.background = true;
                })));
        button(x + w - 62, row(1), 48, draft.background ? "On" : "Off", draft.background, () -> {
            draft.background = !draft.background;
            rebuildWidgets();
        });
        String[] modes = {"Solid", "Rainbow", "Fade"};
        for (int i = 0; i < modes.length; i++) {
            String mode = modes[i];
            int left = controlsX + controlsW * i / modes.length, right = controlsX + controlsW * (i + 1) / modes.length;
            button(left, row(2), right - left - 4, mode, draft.colorMode.equals(mode), () -> {
                draft.colorMode = mode;
                rebuildWidgets();
            });
        }
        int half = (controlsW - 8) / 2;
        button(controlsX, row(3), half, "Accent colour", false, () -> color(true));
        button(controlsX + half + 8, row(3), half, "Fade colour", false, () -> color(false)).active = draft.colorMode.equals("Fade");
        addRenderableWidget(new Speed(controlsX, row(4), controlsW - 50));
        int footer = y + h - 36;
        int count = existing ? 3 : 2;
        int buttonWidth = (w - 28 - 8 * (count - 1)) / count;
        int left = x + 14;
        if (existing) {
            button(left, footer, buttonWidth, confirmDelete ? "Confirm delete" : "Delete", false, this::delete);
            left += buttonWidth + 8;
        }
        button(left, footer, buttonWidth, "Cancel", false, this::onClose);
        button(left + buttonWidth + 8, footer, buttonWidth, existing ? "Save" : "Save theme", true, this::save);
    }

    private int row(int index) { return y + 40 + step * index; }

    private Glass.Control button(int x, int y, int w, String label, boolean primary, Runnable press) {
        return addRenderableWidget(new Glass.Control(Glass.Theme.LAVALAMP, x, y, w, 23, label, primary, press));
    }

    private void color(boolean primary) {
        minecraft.gui.setScreen(new ColorScreen(draft, primary));
    }

    private void save() {
        try {
            FabricMenuThemes.save(draft);
            onClose();
        } catch (IllegalArgumentException error) { status = error.getMessage(); }
        catch (IOException error) { status = "Could not save the theme."; }
    }

    private void delete() {
        if (!confirmDelete) {
            confirmDelete = true;
            rebuildWidgets();
            return;
        }
        try {
            FabricMenuThemes.delete(draft);
            onClose();
        } catch (IOException error) { status = "Could not delete the theme."; }
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) { MenuBackdrops.draw(graphics, draft); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, Glass.Theme.LAVALAMP, x, y, w, h);
        LegacyMenuFont.TITLE.draw(graphics, getTitle().getString(), x + 14, y + 13, Glass.TEXT);
        LegacyMenuFont.SMALL.draw(graphics, "Live preview", x + w - 79, y + 16, MenuBackdrops.accent());
        String[] labels = {"Name", "Shader", "Colours", "Palette", "Speed"};
        for (int i = 0; i < labels.length; i++) {
            LegacyMenuFont.SMALL.draw(graphics, labels[i], x + 14, row(i) + 6, Glass.MUTED);
        }
        Glass.field(graphics, Glass.Theme.LAVALAMP, controlsX, row(0), controlsW, 22, name.isFocused());
        LegacyMenuFont.SMALL.draw(graphics, String.format(Locale.ROOT, "%.1f×", draft.speed), x + w - 55, row(4) + 6, Glass.TEXT);
        String message = status.isEmpty() && draft.background && MenuBackdrops.unavailable(draft.shader)
                ? "This shader is unavailable. Choose another shader." : status;
        LegacyMenuFont.SMALL.draw(graphics, LegacyMenuFont.SMALL.fit(message, w - 28), x + 14, y + h - 49, 0xffff969f);
        super.extractRenderState(graphics);
        int half = (controlsW - 8) / 2;
        Glass.round(graphics, controlsX + 6, row(3) + 19, half - 12, 2, 1, MenuBackdrops.accent());
        if (draft.colorMode.equals("Fade"))
            Glass.round(graphics, controlsX + half + 14, row(3) + 19, half - 12, 2, 1, draft.second);
    }

    @Override public void removed() { MenuBackdrops.clearPreview(); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    private final class Speed extends AbstractSliderButton {
        Speed(int x, int y, int w) {
            super(x, y, w, 20, Component.literal("Colour speed"), (draft.speed - .1) / 2.9);
            updateMessage();
        }

        @Override protected void updateMessage() { setMessage(Component.literal(String.format(Locale.ROOT, "Speed %.1f×", draft.speed))); }
        @Override protected void applyValue() { draft.speed = Math.round((.1 + 2.9 * value) * 10) / 10.0; }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            int left = getX(), top = getY() + 8, progress = Math.round((float)value * (width - 6));
            int accent = MenuBackdrops.accent();
            Glass.round(graphics, left, top, width, 4, 2, 0xff44515e);
            Glass.round(graphics, left, top, progress + 3, 4, 2, accent);
            Glass.round(graphics, left + progress, top - 3, 6, 10, 3, Glass.TEXT);
        }
    }

    final class ColorScreen extends Screen {
        private final MenuTheme theme;
        private final boolean primary;
        private final int original;
        private final float[] hsv;
        private int x, y, w, h, size, drag = -1;
        private EditBox hex;
        private String status = "";

        ColorScreen(MenuTheme theme, boolean primary) {
            super(Component.literal(primary ? "Accent colour" : "Fade colour"));
            this.theme = theme;
            this.primary = primary;
            original = primary ? theme.first : theme.second;
            hsv = Color.RGBtoHSB(original >>> 16 & 255, original >>> 8 & 255, original & 255, null);
        }

        @Override protected void init() {
            w = Math.min(330, width - 24);
            h = Math.min(286, height - 20);
            x = (width - w) / 2;
            y = (height - h) / 2;
            size = Math.min(w - 103, h - 118);
            hex = new EditBox(font, x + 22, y + h - 65 + Glass.capTop(22), w - 44, font.lineHeight, Component.literal("Colour code"));
            hex.setBordered(false);
            hex.setMaxLength(7);
            hex.setValue(String.format("#%06X", color() & 0xFFFFFF));
            hex.setResponder(value -> {
                if (!value.matches("#?[0-9a-fA-F]{6}")) return;
                int color = Integer.parseInt(value.replace("#", ""), 16) | 0xff000000;
                Color.RGBtoHSB(color >>> 16 & 255, color >>> 8 & 255, color & 255, hsv);
                apply(color);
            });
            addRenderableWidget(hex);
            int bw = (w - 36) / 2;
            addRenderableWidget(new Glass.Control(Glass.Theme.LAVALAMP, x + 14, y + h - 33, bw, 23, "Cancel", false, this::onClose));
            addRenderableWidget(new Glass.Control(Glass.Theme.LAVALAMP, x + 22 + bw, y + h - 33, bw, 23, "Apply", true, () -> {
                if (!hex.getValue().matches("#?[0-9a-fA-F]{6}")) {
                    status = "Use six hexadecimal digits.";
                    return;
                }
                minecraft.gui.setScreen(MenuThemeEditor.this);
            }));
        }

        private int color() { return Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]); }
        private void apply(int color) {
            if (primary) theme.first = color;
            else theme.second = color;
        }

        @Override public void extractBackground(GuiGraphicsExtractor graphics) { MenuBackdrops.draw(graphics, theme); }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            Glass.panel(graphics, Glass.Theme.LAVALAMP, x, y, w, h);
            LegacyMenuFont.TITLE.draw(graphics, getTitle().getString(), x + 14, y + 14, Glass.TEXT);
            int left = x + 14, top = y + 43, hueX = left + size + 12;
            for (int i = 0; i < 32; i++) {
                graphics.fillGradient(left + size * i / 32, top, left + size * (i + 1) / 32, top + size,
                        Color.HSBtoRGB(hsv[0], i / 31f, 1), 0xff000000);
            }
            for (int i = 0; i < 6; i++) graphics.fillGradient(hueX, top + size * i / 6, hueX + 16, top + size * (i + 1) / 6,
                    Color.HSBtoRGB(i / 6f, 1, 1), Color.HSBtoRGB((i + 1) / 6f, 1, 1));
            int mx = left + Math.round(hsv[1] * size), my = top + Math.round((1 - hsv[2]) * size);
            Glass.round(graphics, mx - 4, my - 4, 8, 8, 4, 0xffffffff);
            Glass.round(graphics, mx - 2, my - 2, 4, 4, 2, color());
            int hueY = top + Math.round(hsv[0] * size);
            graphics.fill(hueX - 2, hueY - 1, hueX + 18, hueY + 2, 0xffffffff);
            Glass.round(graphics, hueX + 29, top, w - size - 70, Math.min(54, size), 6, color());
            Glass.field(graphics, Glass.Theme.LAVALAMP, x + 14, y + h - 65, w - 28, 22, hex.isFocused());
            LegacyMenuFont.SMALL.draw(graphics, status, x + 14, y + h - 79, 0xffff969f);
            super.extractRenderState(graphics);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            int left = x + 14, top = y + 43;
            if (event.buttonInfo().isLeftMouse() && event.y() >= top && event.y() <= top + size) {
                if (event.x() >= left && event.x() <= left + size) drag = 0;
                else if (event.x() >= left + size + 10 && event.x() <= left + size + 30) drag = 1;
                if (drag >= 0) { sample(event); return true; }
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            if (drag >= 0) { sample(event); return true; }
            return super.mouseDragged(event, dx, dy);
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            drag = -1;
            return super.mouseReleased(event);
        }

        private void sample(MouseButtonEvent event) {
            float vertical = (float)Math.clamp((event.y() - y - 43) / size, 0, 1);
            if (drag == 1) hsv[0] = Math.min(.99999f, vertical);
            else {
                hsv[1] = (float)Math.clamp((event.x() - x - 14) / size, 0, 1);
                hsv[2] = 1 - vertical;
            }
            hex.setValue(String.format("#%06X", color() & 0xffffff));
        }

        @Override public void removed() { MenuBackdrops.clearPreview(); }
        @Override public void onClose() {
            apply(original);
            minecraft.gui.setScreen(MenuThemeEditor.this);
        }
    }
}
