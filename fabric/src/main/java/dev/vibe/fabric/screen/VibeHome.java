package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import java.net.URI;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ResolvableProfile;

/** Vibe's Legacy title layout over native 26.4 world and server selection. */
public final class VibeHome extends TitleScreen {
    private static final net.minecraft.resources.Identifier LANGUAGE_ICON =
            net.minecraft.resources.Identifier.withDefaultNamespace("icon/language");
    private int x, y, w, h, totalSettings, headX, headY, headSize;

    @Override public Component getTitle() { return Component.literal("Vibe"); }

    @Override protected void init() {
        w = Math.min(360, width - 24);
        h = Math.min(height >= 300 ? 300 : 252, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        int left = x + 16, innerWidth = w - 32;
        boolean large = h >= 280;
        int gap = large ? 8 : 5, mainHeight = large ? 42 : 24;
        int smallHeight = large ? 30 : 22, accountHeight = large ? 40 : 30;
        int body = y + (large ? 64 : 42);
        int accountY = body + 2 * (mainHeight + gap);
        int footer = accountY + accountHeight + gap;
        int bottom = footer + smallHeight + gap;
        int third = (innerWidth - 2 * gap) / 3, half = (innerWidth - gap) / 2;
        var singleplayer = add("Singleplayer", left, body, innerWidth, mainHeight, true,
                () -> minecraft.gui.setScreen(new VibeWorlds(this)));
        var multiplayer = add("Multiplayer", left, body + mainHeight + gap, innerWidth, mainHeight, true, () ->
                minecraft.gui.setScreen(minecraft.options.skipMultiplayerWarning
                        ? new VibeMultiplayer(this) : new SafetyScreen(this)));
        multiplayer.active = minecraft.allowsMultiplayer();
        if (large) {
            singleplayer.detail("Your worlds, ready to explore", 0);
            multiplayer.detail("Find your next server", 0);
        }
        headSize = large ? 30 : 24;
        headX = left + 7;
        headY = accountY + (accountHeight - headSize) / 2;
        add("Alt Manager", left, accountY, innerWidth, accountHeight, false,
                () -> minecraft.gui.setScreen(new AccountsScreen(this)))
                .detail(minecraft.getUser().getName(), headSize + 5).title("Playing as");
        add("Discord", left, footer, third, smallHeight, false,
                () -> ConfirmLinkScreen.confirmLinkNow(this, URI.create("https://dsc.gg/vibe-skidder-club")));
        add("Themes", left + third + gap, footer, third, smallHeight, false,
                () -> minecraft.gui.setScreen(new MenuThemeScreen(this)));
        add("Mods", left + 2 * (third + gap), footer, innerWidth - 2 * (third + gap), smallHeight, false,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Mods", null)));
        add("Options", left, bottom, half, smallHeight, false,
                () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        add("Quit", left + half + gap, bottom, innerWidth - half - gap, smallHeight, false, minecraft::stop);
        int headerWidth = Math.min(76, (w - 100) / 2);
        add("Licenses", x + w - 16 - 2 * headerWidth - gap, y + 13, headerWidth, 22, false,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Licences", "THIRD_PARTY_NOTICES.md")));
        add("Changelog", x + w - 16 - headerWidth, y + 13, headerWidth, 22, false,
                () -> minecraft.gui.setScreen(new MenuDocumentScreen(this, "Changelog", "CHANGELOG.md")));
        add("Language", 8, height - 32, 34, 24, false,
                () -> minecraft.gui.setScreen(new VibeLanguages(this, minecraft))).title("").setTooltip(
                        net.minecraft.client.gui.components.Tooltip.create(Component.literal("Language")));
        totalSettings = 0;
        VibeFabric.MODULES.visitSettings(setting -> totalSettings++);
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (MenuBackdrops.panorama()) {
            extractPanorama(graphics);
            extractBlurredBackground(graphics);
        } else MenuBackdrops.draw(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.Theme theme = MenuBackdrops.theme();
        Glass.panel(graphics, theme, x, y, w, h);
        graphics.pose().pushMatrix().translate(x + 16, y + 15).scale(1.7f);
        Glass.text(graphics, font, "Vibe", 1, 1, 0xdd0a121b);
        Glass.text(graphics, font, "Vibe", 0, 0, Glass.TEXT);
        graphics.pose().popMatrix();
        graphics.text(font, "v" + FabricLoader.getInstance().getModContainer("vibe").orElseThrow()
                .getMetadata().getVersion().getFriendlyString(), x + 68, y + 21, Glass.TEXT, true);
        String counts = VibeFabric.MODULES.all.size() + " modules  ·  " + totalSettings + " settings";
        graphics.text(font, counts, width - font.width(counts) - 8, 8, 0xffffffff, true);
        for (var widget : children()) {
            if (widget instanceof Renderable renderable) renderable.extractRenderState(graphics);
        }
        PlayerFaceExtractor.extractRenderState(graphics, ResolvableProfile.createResolved(minecraft.getGameProfile()),
                headX, headY, headSize);
        graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, LANGUAGE_ICON, 17, height - 28, 16, 16);
    }

    private Glass.Control add(String label, int x, int y, int w, int h, boolean primary, Runnable action) {
        return addRenderableWidget(new Glass.Control(MenuBackdrops.theme(), x, y, w, h, label, primary, action));
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RSHIFT) {
            minecraft.gui.setScreen(new ClickGui(this));
            return true;
        }
        if (event.key() == InputConstants.KEY_H) {
            minecraft.gui.setScreen(new HudEditor(this));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }
}
