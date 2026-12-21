package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

public final class VibeWorlds extends SelectWorldScreen {
    VibeWorlds(Screen parent) { super(parent); }

    public void openPractice() { minecraft.gui.setScreen(new PracticeScreen(this)); }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        MenuBackdrops.pane(graphics, width, height);
        super.extractRenderState(graphics);
    }
}
