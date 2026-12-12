package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.language.LanguageManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Legacy's first-run Vibe identity screen. The gamertag is separate from the Minecraft account. */
public final class GamertagSetup extends Screen {
    private final Glass.Theme theme = Glass.Theme.LAVALAMP;
    private static final String DESCRIPTION = "Choose the local gamertag Vibe will display.";
    private EditBox gamertag;
    private int x, y, w, h, fieldY, fieldHeight, languageY, labelY, descriptionY;
    private String error = "";

    GamertagSetup() { super(Component.literal("Welcome to Vibe")); }

    @Override protected void init() {
        String previous = gamertag == null ? VibeFabric.IDENTITY.getGamertag() : gamertag.getValue();
        boolean compact = height < 280;
        w = Math.min(360, width - 24);
        x = (width - w) / 2;
        int inner = w - 32;
        descriptionY = compact ? 32 : 41;
        labelY = descriptionY + 11 + (compact ? 4 : 7);
        fieldY = labelY + (compact ? 14 : 19);
        fieldHeight = compact ? 25 : 29;
        int actionsY = fieldY + fieldHeight + (compact ? 18 : 22);
        int buttonHeight = compact ? 24 : 28;
        languageY = actionsY + buttonHeight + (compact ? 10 : 16);
        h = languageY + 14 + 28 + (compact ? 12 : 16);
        y = (height - h) / 2;
        int textInset = 12;
        gamertag = addRenderableWidget(new EditBox(font, x + 16 + textInset, y + fieldY + (fieldHeight - font.lineHeight) / 2,
                inner - 2 * textInset, font.lineHeight, Component.literal("Gamertag")));
        gamertag.setMaxLength(16);
        gamertag.setBordered(false);
        gamertag.setValue(previous);
        setInitialFocus(gamertag);
        int half = (inner - 8) / 2;
        addRenderableWidget(new Glass.Control(theme, x + 16, y + actionsY, half, buttonHeight,
                "Themes", false, () -> minecraft.gui.setScreen(new MenuThemeScreen(this))));
        addRenderableWidget(new Glass.Control(theme, x + 24 + half, y + actionsY, inner - half - 8, buttonHeight,
                "Continue", true, this::save));
        addRenderableWidget(new Glass.Control(theme, x + 16, y + languageY + 14, inner, 28, "Language", false,
                () -> minecraft.gui.setScreen(new VibeLanguages(this)))
                .title(LanguageManager.displayName(LanguageManager.selectedLanguage())));
    }

    private void save() {
        if (!VibeFabric.IDENTITY.setGamertag(gamertag.getValue())) {
            error = "Use 3-16 letters, numbers, or underscores.";
            return;
        }
        minecraft.updateTitle();
        minecraft.gui.setScreen(new VibeHome());
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics) { MenuBackdrops.draw(graphics); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, theme, x, y, w, h);
        title(graphics, getTitle().getString(), y + 12, Glass.TEXT, LegacyMenuFont.TITLE);
        title(graphics, DESCRIPTION, y + descriptionY, Glass.MUTED, LegacyMenuFont.SMALL);
        title(graphics, "Gamertag", y + labelY, Glass.TEXT, LegacyMenuFont.SMALL);
        title(graphics, "Language", y + languageY, Glass.MUTED, LegacyMenuFont.SMALL);
        if (!error.isEmpty()) title(graphics, error, y + fieldY + fieldHeight + 5, 0xffff969f, LegacyMenuFont.SMALL);
        Glass.field(graphics, theme, x + 16, y + fieldY, w - 32, fieldHeight, gamertag.isFocused());
        super.extractRenderState(graphics);
        LanguageFlagTextures.draw(graphics, LanguageManager.selectedLanguage(), x + 25, y + languageY + 20);
    }

    private void title(GuiGraphicsExtractor graphics, String label, int top, int color, LegacyMenuFont face) {
        face.draw(graphics, face.fit(LanguageManager.translate(label), w - 32), x + 16, top, color);
    }
}
