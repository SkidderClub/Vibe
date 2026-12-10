package dev.vibe.fabric.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;

final class VibeLanguages extends LanguageSelectScreen {
    VibeLanguages(Screen parent, Minecraft client) {
        super(parent, client.options, client.getLanguageManager());
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), 8, 6, 49, 20, "Esc", false, this::onClose));
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        MenuBackdrops.pane(graphics, width, height);
        super.extractRenderState(graphics);
    }
}
