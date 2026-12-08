package dev.vibe.ui.menu;

import dev.vibe.Vibe;
import dev.vibe.identity.ClientIdentity;
import dev.vibe.language.LanguageManager;
import dev.vibe.ui.GuiRenderState;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

/** First-run identity screen, intentionally shown before Vibe exposes the main menu. */
public final class GamertagSetupGui extends GuiScreen {

    private final MainMenuShaderManager shaders;
    private final ClientIdentity identity;
    private GuiTextField gamertag;
    private List<String> description;
    private int left, top, panelWidth, panelHeight, descriptionTop, labelTop, fieldTop, fieldHeight, languageTop;
    private String error = "";

    public GamertagSetupGui(MainMenuShaderManager shaders, ClientIdentity identity) {
        this.shaders = shaders;
        this.identity = identity;
    }

    @Override
    public void initGui() {
        String value = gamertag == null ? identity.getGamertag() : gamertag.getText();
        Keyboard.enableRepeatEvents(true);
        boolean compact = height < 280;
        panelWidth = Math.min(360, width - 24);
        left = (width - panelWidth) / 2;
        int innerWidth = panelWidth - 32;
        description = MenuFont.SMALL.wrap(
                LanguageManager.translate("Choose the local gamertag Vibe will display."), innerWidth);
        descriptionTop = compact ? 32 : 41;
        labelTop = descriptionTop + description.size() * 11 + (compact ? 4 : 7);
        fieldTop = labelTop + (compact ? 14 : 19);
        fieldHeight = compact ? 25 : 29;
        int actionsTop = fieldTop + fieldHeight + (compact ? 18 : 22);
        int buttonHeight = compact ? 24 : 28;
        languageTop = actionsTop + buttonHeight + (compact ? 10 : 16);
        int flagsTop = languageTop + 14;
        panelHeight = flagsTop + 28 + (compact ? 12 : 16);
        top = (height - panelHeight) / 2;
        buttonList.clear();
        gamertag = new GuiTextField(0, fontRendererObj, left + 27, top + fieldTop + (fieldHeight - fontRendererObj.FONT_HEIGHT) / 2,
                innerWidth - 22, fontRendererObj.FONT_HEIGHT);
        gamertag.setEnableBackgroundDrawing(false);
        gamertag.setTextColor(AccountScreenStyle.TEXT);
        gamertag.setMaxStringLength(16);
        gamertag.setFocused(true);
        gamertag.setText(value);
        int buttonWidth = (innerWidth - 8) / 2;
        buttonList.add(new AccountScreenStyle.Button(1, left + 16, top + actionsTop, buttonWidth, buttonHeight, "Continue", "", true, false));
        buttonList.add(new AccountScreenStyle.Button(2, left + 24 + buttonWidth, top + actionsTop, innerWidth - buttonWidth - 8, buttonHeight, "Themes", "", false, false));
        buttonList.add(new LanguageFlagButton(10, left + 16, top + flagsTop, innerWidth, 28));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == 1) {
            saveAndContinue();
        } else if (button.id == 2) {
            mc.displayGuiScreen(new ShaderMenuGui(this, shaders));
        } else if (button.id == 10) {
            mc.displayGuiScreen(new LanguagePickerGui(this, shaders));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            saveAndContinue();
            return;
        }
        gamertag.textboxKeyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        gamertag.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        shaders.draw(width, height);
        GuiRenderState.prepare(false);
        MenuGlass.beginLavalamp(this, shaders, width, height);
        try {
            AccountScreenStyle.window(left, top, panelWidth, panelHeight);
            String title = MenuFont.TITLE.fit(LanguageManager.translate("Welcome to Vibe"), panelWidth - 32);
            AccountScreenStyle.depthTitle(title, left + 16, top + (height < 280 ? 12 : 17));
            for (int index = 0; index < description.size(); index++) {
                drawCaption(description.get(index), top + descriptionTop + index * 11);
            }
            drawCaption(LanguageManager.translate("Gamertag"), top + labelTop);
            AccountScreenStyle.panel(left + 16, top + fieldTop, panelWidth - 32, fieldHeight, AccountScreenStyle.SURFACE,
                    gamertag.isFocused() ? AccountScreenStyle.ACCENT : AccountScreenStyle.BORDER);
            gamertag.drawTextBox();
            drawCaption(LanguageManager.translate("Language"), top + languageTop);
            if (!error.isEmpty()) {
                MenuFont.SMALL.draw(MenuFont.SMALL.fit(LanguageManager.translate(error), panelWidth - 32),
                        left + 16, top + fieldTop + fieldHeight + 5, AccountScreenStyle.ERROR);
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
        } finally {
            MenuGlass.end();
        }
    }

    private void drawCaption(String text, int y) {
        MenuFont.SMALL.draw(text, left + 16, y + 1, 0xB0000000);
        MenuFont.SMALL.draw(text, left + 16, y, AccountScreenStyle.TEXT);
    }

    @Override
    public void updateScreen() {
        gamertag.updateCursorCounter();
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private void saveAndContinue() {
        if (!identity.setGamertag(gamertag.getText())) {
            error = "Use 3-16 letters, numbers, or underscores.";
            return;
        }
        persistLanguage();
        Vibe.getInstance().updateWindowTitle();
        mc.displayGuiScreen(new net.minecraft.client.gui.GuiMainMenu());
    }

    private void persistLanguage() {
        LanguageSelector.select(LanguageManager.selectedLanguage());
    }

    private static final class LanguageFlagButton extends GuiButton {
        private float hover;
        private long updatedAt = System.nanoTime();

        private LanguageFlagButton(int id, int x, int y, int width, int height) {
            super(id, x, y, width, height, "");
        }

        @Override public void drawButton(net.minecraft.client.Minecraft minecraft, int mouseX, int mouseY) {
            if (!visible) return;
            hovered = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
            long now = System.nanoTime();
            float delta = Math.min(.05F, (now - updatedAt) / 1e9F);
            updatedAt = now;
            hover += ((hovered ? 1 : 0) - hover) * (1 - (float)Math.exp(-20 * delta));
            String language = LanguageManager.selectedLanguage();
            AccountScreenStyle.buttonPanel(xPosition, yPosition, width, height,
                    hovered ? AccountScreenStyle.HOVER : AccountScreenStyle.TINT,
                    hovered ? AccountScreenStyle.ACCENT : AccountScreenStyle.BORDER, hover, mouseX, mouseY);
            LanguageFlags.draw(language, xPosition + 9, yPosition + 6);
            String label = AccountScreenStyle.fitRaw(LanguageManager.displayName(language), width - 58);
            MenuFont.BODY.middle(label, xPosition + 40, yPosition, height, AccountScreenStyle.TEXT);
            MenuFont.BODY.middle("›", xPosition + width - 15, yPosition, height, AccountScreenStyle.MUTED);
        }
    }
}
