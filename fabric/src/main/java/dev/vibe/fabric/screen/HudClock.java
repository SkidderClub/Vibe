package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.ClockFace;
import dev.vibe.hud.ClockSettings;
import java.time.ZonedDateTime;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class HudClock {
    private final ClockSettings settings = new ClockSettings(setting -> setting);
    final List<Option> options = settings.all.stream().map(Option::legacy).toList();
    final HudLayout.Element element = new HudLayout.Element("Clock", 9, 70, 68, 24, false,
            "Vibe", "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii", "Transparent");

    void updateBounds() {
        var client = Minecraft.getInstance();
        if (client == null || client.font == null) return;
        Font font = client.font;
        ZonedDateTime now = ZonedDateTime.now();
        int time = font.width(ClockFace.time(settings, now));
        int date = settings.date.isEnabled() ? font.width(ClockFace.date(now)) : 0;
        if (settings.display.is("Analog")) {
            int width = Math.max(settings.diameter.getInt(), Math.max(settings.digital.isEnabled() ? time : 0, date));
            element.setSize(width, ClockFace.height(settings));
        } else {
            element.setSize(Math.max(time, date) + 20, settings.date.isEnabled() ? 39 : 24);
        }
    }

    void draw(GuiGraphicsExtractor graphics, Font font) {
        ZonedDateTime now = ZonedDateTime.now();
        String theme = element.theme();
        int width = element.baseWidth(), height = element.baseHeight();
        boolean transparent = theme.equals("Transparent");
        if (settings.display.is("Digital")) {
            if (element.xp()) {
                XpTheme.BOLD.centered(graphics, ClockFace.time(settings, now), 0, 0, width, 24, XpTheme.INK);
                if (settings.date.isEnabled()) XpTheme.TEXT.centered(graphics, ClockFace.date(now), 0, 21, width, 14, XpTheme.INK);
                return;
            }
            if (Wii.on(element)) {
                Wii.paper(graphics, 0, 0, width, height, 1);
                Wii.lcd(graphics, ClockFace.time(settings, now), width / 2f, settings.date.isEnabled() ? 12 : height / 2f, 10, Wii.SOFT);
                if (settings.date.isEnabled()) Wii.TINY.centered(graphics, ClockFace.date(now), 0, 21, width, 12, Wii.SOFT);
                return;
            }
            if (!transparent) HudPrimitives.surface(graphics, element, 0, 0, width, height);
            boolean shadow = !Metro.flat(element);
            HudPrimitives.centered(graphics, font, ClockFace.time(settings, now), width / 2f, settings.date.isEnabled() ? 11.5f : height / 2f, settings.text.getArgb(), shadow);
            if (settings.date.isEnabled())
                HudPrimitives.centered(graphics, font, ClockFace.date(now), width / 2f, 27.5f, settings.dateText.getArgb(), shadow);
            return;
        }
        boolean lava = theme.equals("Lavalamp") || Metro.on(element);
        if (lava || theme.equals("LiquidGlass")) HudPrimitives.surface(graphics, element, 0, 0, width, height);
        ClockFace.draw(settings, new ClockFace.Painter() {
            @Override public void circle(float x, float y, float diameter, int color) {
                LegacyMenuPaint.espBox(graphics, x, y, diameter, diameter, diameter / 2, 0, 0, color);
            }

            @Override public void line(float x, float y, float toX, float toY, float width, int color) {
                HudPrimitives.line(graphics, x, y, toX, toY, width, color);
            }

            @Override public void text(String text, float centerX, float top, int color, boolean shadow) {
                center(graphics, font, text, centerX, top, color, shadow);
            }

            @Override public int textHeight() { return 7; }
        }, (width - settings.diameter.getInt()) / 2, 0, now, lava || transparent);
    }

    private static void center(GuiGraphicsExtractor graphics, Font font, String text, float x, float y, int color, boolean shadow) {
        graphics.text(font, text, Math.round(x - font.width(text) / 2f), Math.round(y), color, shadow);
    }
}
