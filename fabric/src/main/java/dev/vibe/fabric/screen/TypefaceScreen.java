package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Picks the typeface of Vibe's smooth text. A click applies it. */
final class TypefaceScreen extends Screen {
    private static final Map<String, LegacyMenuFont> SAMPLES = new LinkedHashMap<>();
    private final Screen parent;
    private int x, y, w, h;

    TypefaceScreen(Screen parent) {
        super(Component.literal("Font"));
        this.parent = parent;
    }

    @Override protected void init() {
        var area = VibeHome.area(width, height);
        x = area.x();
        y = area.y();
        w = area.width();
        h = area.height();
        var theme = MenuBackdrops.theme();
        addRenderableWidget(new Glass.Control(theme, x + w - 68, y + 13, 52, 22, "Back", false, this::onClose));
        var names = Typefaces.names();
        int top = y + 52, step = Math.min(52, (h - 64) / names.size());
        for (int i = 0; i < names.size(); i++) addRenderableWidget(new Row(theme, x + 16, top + i * step, w - 32, step - 6, names.get(i)));
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, MenuBackdrops.theme(), x, y, w, h);
        LegacyMenuFont.TITLE.draw(graphics, "Font", x + 16, y + 17, Glass.TEXT);
        super.extractRenderState(graphics);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    private static final class Row extends Glass.Control {
        private final String name;

        Row(Glass.Theme theme, int x, int y, int width, int height, String name) {
            super(theme, x, y, width, height, name, false, () -> {
                VibeFabric.MODULES.menuTypeface.set(name);
                VibeFabric.saveSettings();
            });
            this.name = name;
            title("");
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            super.extractContents(graphics);
            boolean selected = Typefaces.selected().equals(name);
            float middle = getY() + height / 2f;
            // The page never waits for a face that is still loading.
            var sample = Typefaces.ready(name) ? SAMPLES.computeIfAbsent(name, LegacyMenuFont::sample) : LegacyMenuFont.BODY;
            sample.aligned(graphics, name, getX() + 12, middle, Glass.TEXT);
            String text = "The quick brown fox 123";
            sample.aligned(graphics, text, getX() + width - 34 - sample.width(text), middle, Glass.MUTED);
            if (selected) Glass.round(graphics, getX() + width - 20, Math.round(middle) - 4, 8, 8, 4, MenuBackdrops.accent());
        }
    }
}
