package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

public final class VibeWorlds extends SelectWorldScreen {
    private Glass.Control practice;

    VibeWorlds(Screen parent) { super(parent); }

    @Override protected void init() {
        super.init();
        practice = new Glass.Control(Glass.Theme.LAVALAMP, width - 107, 6, 99, 20, "Practice World", false,
                () -> minecraft.gui.setScreen(new PracticeScreen(this)));
        addRenderableWidget(practice.font(LegacyMenuFont.SMALL));
    }

    @Override protected void repositionElements() {
        super.repositionElements();
        if (practice != null) practice.setX(width - 107);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        MenuBackdrops.pane(graphics, width, height);
        super.extractRenderState(graphics);
    }
}
