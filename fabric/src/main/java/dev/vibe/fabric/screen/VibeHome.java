package dev.vibe.fabric.screen;

import com.mojang.realmsclient.RealmsMainScreen;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Vibe's title presentation with the native world, server, and options screens. */
public final class VibeHome extends TitleScreen {
    private static final Identifier GHOST = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final Glass.Theme THEME = Glass.Theme.LAVALAMP;
    private int x, y, w;

    @Override public Component getTitle() { return Component.literal("Vibe"); }

    @Override protected void init() {
        w = Math.min(290, width - 24);
        x = (width - w) / 2;
        y = Math.max(12, (height - 210) / 2);
        add("Singleplayer", x + 12, y + 62, w - 24, true,
                () -> minecraft.gui.setScreen(new SelectWorldScreen(this)));
        var multiplayer = add("Multiplayer", x + 12, y + 91, w - 24, false, () -> {
            Screen target = minecraft.options.skipMultiplayerWarning
                    ? new JoinMultiplayerScreen(this)
                    : new net.minecraft.client.gui.screens.multiplayer.SafetyScreen(this);
            minecraft.gui.setScreen(target);
        });
        multiplayer.active = minecraft.allowsMultiplayer();
        int column = (w - 36) / 3;
        add("Alt Manager", x + 12, y + 122, column, false, () -> minecraft.gui.setScreen(new AccountsScreen(this)));
        add("ClickGUI", x + 18 + column, y + 122, column, false, () -> minecraft.gui.setScreen(new ClickGui(this)));
        var realms = add("Realms", x + 24 + 2 * column, y + 122, column, false,
                () -> minecraft.gui.setScreen(new RealmsMainScreen(this)));
        realms.active = minecraft.allowsMultiplayer();
        int slot = (w - 32) / 3;
        add("Options", x + 12, y + 164, slot, false, () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        add("Language", x + 16 + slot, y + 164, slot, false,
                () -> minecraft.gui.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())));
        add("Quit", x + 20 + 2 * slot, y + 164, slot, false, minecraft::stop);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        extractPanorama(graphics);
        extractBlurredBackground(graphics);
        graphics.fill(0, 0, width, height, 0x6207101a);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, THEME, x, y, w, 202);
        graphics.blit(GuiPipeline.TEXTURED, GHOST, x + 16, y + 16, 0, 0, 29, 29, 29, 29);
        Glass.text(graphics, font, "Vibe 0.0.8", x + 54, y + 17, Glass.TEXT);
        Glass.text(graphics, font, "Fabric edition", x + 54, y + 32, Glass.MUTED);
        String modules = VibeFabric.MODULES.all.size() + " modules";
        graphics.text(font, modules, x + w - font.width(modules) - 13, y + 18, Glass.MUTED, false);
        for (var widget : children()) {
            if (widget instanceof Renderable renderable) renderable.extractRenderState(graphics);
        }
    }

    private Glass.Control add(String label, int x, int y, int w, boolean primary, Runnable action) {
        return addRenderableWidget(new Glass.Control(THEME, x, y, w, 23, label, primary, action));
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }
}
