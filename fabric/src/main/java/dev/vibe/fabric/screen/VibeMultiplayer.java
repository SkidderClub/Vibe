package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

public final class VibeMultiplayer extends JoinMultiplayerScreen {
    public VibeMultiplayer(Screen parent) { super(parent); }

    @Override protected void init() {
        super.init();
        addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), width - 87, 6, 79, 20,
                "Alt Manager", false, () -> minecraft.gui.setScreen(new AccountsScreen(this))));
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) extractPanorama(graphics); else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        MenuBackdrops.pane(graphics, width, height);
        super.extractRenderState(graphics);
    }
}
