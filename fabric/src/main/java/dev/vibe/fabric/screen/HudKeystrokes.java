package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.OverlaySettings;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Legacy's movement, mouse and jump grid. */
final class HudKeystrokes {
    private final OverlaySettings.Keystrokes settings = new OverlaySettings.Keystrokes(setting -> setting);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Keystrokes", 9, 200, 78, 105, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
    private final float[] pressed = new float[7];
    private long previousFrame;

    void measure() {
        int size = settings.size.getInt(), gap = settings.gap.getInt();
        int rows = 2 + (mouseRow() ? 1 : 0) + (settings.space.isEnabled() ? 1 : 0);
        element.setSize(3 * size + 2 * gap, rows * size + (rows - 1) * gap);
    }

    private boolean mouseRow() { return settings.leftClick.isEnabled() || settings.rightClick.isEnabled(); }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        var keys = client.options;
        var bindings = new KeyMapping[]{keys.keyUp, keys.keyLeft, keys.keyDown, keys.keyRight, keys.keyAttack, keys.keyUse, keys.keyJump};
        long now = System.nanoTime();
        if (!preview) {
            double elapsed = previousFrame == 0 ? 1 : Math.clamp((now - previousFrame) / 1e9, 0, .1);
            previousFrame = now;
            float blend = settings.animation.isEnabled() ? (float)(1 - Math.exp(-elapsed * settings.speed.getDouble())) : 1;
            for (int i = 0; i < bindings.length; i++) {
                boolean down = client.gui.screen() == null && dev.vibe.fabric.module.GuiMove.isPhysicallyDown(bindings[i]);
                pressed[i] += ((down ? 1 : 0) - pressed[i]) * blend;
            }
        }

        int size = settings.size.getInt(), gap = settings.gap.getInt(), step = size + gap, width = element.baseWidth();
        cell(graphics, client, step, 0, size, size, bindings[0], 0, preview);
        for (int i = 1; i <= 3; i++) cell(graphics, client, (i - 1) * step, step, size, size, bindings[i], i, preview);
        int y = step * 2;
        if (mouseRow()) {
            boolean both = settings.leftClick.isEnabled() && settings.rightClick.isEnabled();
            int left = both ? (width - gap) / 2 : width;
            if (settings.leftClick.isEnabled()) cell(graphics, client, 0, y, left, size, bindings[4], 4, preview);
            int rightX = both ? left + gap : 0;
            if (settings.rightClick.isEnabled()) cell(graphics, client, rightX, y, width - rightX, size, bindings[5], 5, preview);
            y += step;
        }
        if (settings.space.isEnabled()) cell(graphics, client, 0, y, width, size, bindings[6], 6, preview);
    }

    private void cell(GuiGraphicsExtractor graphics, Minecraft client, int x, int y, int w, int h,
                      KeyMapping binding, int index, boolean preview) {
        float amount = preview ? index == 0 || index == 4 ? 1 : 0 : pressed[index];
        String label = switch (index) {
            case 4 -> "LMB";
            case 5 -> "RMB";
            default -> binding.getTranslatedKeyMessage().getString();
        };
        if (element.xp()) {
            XpTheme.button(graphics, x + 1, y + 1, w - 2, h - 2, label, amount > .15f, amount > .5f);
            return;
        }
        HudOverlays.panel(graphics, element, settings, x, y, w, h, 1);
        if (amount > .001f)
            Glass.round(graphics, x + 1, y + 1, w - 2, h - 2, Wii.on(element) ? Wii.radius(w, h) : Metro.on(element) ? 0 : Math.min(settings.radius.getInt(), h / 2) - 1,
                    HudPrimitives.alpha(Metro.on(element) ? 0x66ffffff : settings.pressed.getArgb(), amount));
        int textWidth = client.font.width(label);
        float size = Math.min(settings.textScale.getFloat(), (w - 6f) / Math.max(1, textWidth));
        int color = ClickThemeDesign.mix(settings.text.getArgb(), settings.pressedText.getArgb(), amount);
        graphics.pose().pushMatrix().translate(x + w * .5f - textWidth * size * .5f, y + (h - 8 * size) * .5f).scale(size);
        try { graphics.text(client.font, label, 0, 0, color, settings.shadow.isEnabled()); }
        finally { graphics.pose().popMatrix(); }
    }
}
