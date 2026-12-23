package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Legacy's Vibe-language grid shared by the welcome screen and title menu. */
final class VibeLanguages extends Screen {
    private final Screen parent;
    private static final int TILE_HEIGHT = 27, GAP = 7, STEP = 32;
    private int x, y, w, h, tileWidth, columns, gridTop, gridBottom, first;

    VibeLanguages(Screen parent) {
        super(Component.literal("Language selector"));
        this.parent = parent;
    }

    @Override protected void init() {
        w = Math.min(610, width - 24);
        h = Math.min(390, height - 24);
        x = (width - w) / 2;
        y = (height - h) / 2;
        columns = w >= 490 ? 3 : 2;
        tileWidth = (w - 32 - (columns - 1) * GAP) / columns;
        gridTop = y + 54;
        gridBottom = y + h - 15;
        first = Math.clamp(first, 0, maxScroll());
        var theme = MenuBackdrops.screenTheme();
        addRenderableWidget(new Glass.Control(theme, x + w - 64, y + 12, 48, 22, "Esc", false, this::onClose));
        var languages = LanguageManager.languages();
        for (int i = first * columns; i < languages.size(); i++) {
            int yy = tileY(i);
            if (yy + TILE_HEIGHT > gridBottom) break;
            String name = languages.get(i);
            int xx = tileX(i);
            addRenderableWidget(new Glass.Control(theme, xx, yy, tileWidth, TILE_HEIGHT, name,
                    name.equals(LanguageManager.selectedLanguage()), () -> choose(name))
                    .title(""));
        }
    }

    private void choose(String language) {
        VibeFabric.MODULES.interfaceLanguage.set(language);
        VibeFabric.saveSettings();
        onClose();
    }

    private int tileX(int index) { return x + 16 + index % columns * (tileWidth + GAP); }
    private int tileY(int index) { return gridTop + (index / columns - first) * STEP; }
    private int maxScroll() {
        int rows = (LanguageManager.languages().size() + columns - 1) / columns;
        return Math.max(0, rows - Math.max(1, (gridBottom - gridTop + 5) / STEP));
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (mx < x || mx >= x + w || my < gridTop || my >= gridBottom || vertical == 0)
            return super.mouseScrolled(mx, my, horizontal, vertical);
        first = Math.clamp(first - (int)Math.signum(vertical), 0, maxScroll());
        rebuildWidgets();
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, MenuBackdrops.screenTheme(), x, y, w, h);
        var title = LegacyMenuFont.TITLE;
        title.draw(graphics, title.fit(LanguageManager.translate(getTitle().getString()), w - 98), x + 16, y + 15, Glass.TEXT);
        LegacyMenuFont.SMALL.draw(graphics, LanguageManager.translate("Choose language"), x + 16, y + 35, Glass.MUTED);
        super.extractRenderState(graphics);
        var languages = LanguageManager.languages();
        for (int i = first * columns; i < languages.size(); i++) {
            int yy = tileY(i);
            if (yy + TILE_HEIGHT > gridBottom) break;
            String name = languages.get(i);
            LanguageFlagTextures.draw(graphics, name, tileX(i) + 7, yy + 5);
            ClickThemeDesign.left(graphics, LegacyMenuFont.SMALL, LanguageManager.displayName(name),
                    tileX(i) + 37, yy, tileWidth - 44, TILE_HEIGHT, Glass.TEXT);
        }
        int limit = maxScroll();
        if (limit > 0) {
            int track = gridBottom - gridTop, thumb = Math.max(22, track * track / (track + limit * STEP));
            int yy = gridTop + first * (track - thumb) / limit;
            int accent = MenuBackdrops.accent();
            graphics.fill(x + w - 12, gridTop, x + w - 10, gridBottom, 0x4c263849);
            graphics.fill(x + w - 12, yy, x + w - 10, yy + thumb, accent);
        }
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
