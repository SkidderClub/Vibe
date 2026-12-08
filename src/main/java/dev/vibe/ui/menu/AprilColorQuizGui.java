package dev.vibe.ui.menu;

import dev.vibe.language.LanguageManager;
import dev.vibe.ui.GuiRenderState;
import dev.vibe.ui.MenuRoundedRenderer;
import java.util.Locale;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/** The April Fools startup detour accepts any answer and returns to the original menu. */
public final class AprilColorQuizGui extends GuiScreen {
    private final GuiScreen destination;
    private final MainMenuShaderManager shaders;
    private int question;
    private int left, top, panelWidth, panelHeight, plateSize;
    private DynamicTexture plateTexture;

    public AprilColorQuizGui(GuiScreen destination, MainMenuShaderManager shaders) {
        this.destination = destination;
        this.shaders = shaders;
    }

    @Override public void initGui() {
        panelWidth = Math.min(352, width - 18);
        plateSize = Math.max(12, Math.min(208, Math.min(panelWidth - 28, height - 122)));
        panelHeight = plateSize + 108;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        buttonList.clear();
        if (question >= AprilColorPlates.count()) return;
        String[] choices = AprilColorPlates.get(question).choices;
        int innerWidth = panelWidth - 28, gap = 6;
        int answersWidth = innerWidth - gap * (choices.length - 1);
        for (int i = 0; i < choices.length; i++) {
            int x = left + 14 + i * gap + i * answersWidth / choices.length;
            int buttonWidth = (i + 1) * answersWidth / choices.length - i * answersWidth / choices.length;
            buttonList.add(new AccountScreenStyle.Button(i, x, top + panelHeight - 38,
                    buttonWidth, 25, choices[i], "", false, false));
        }
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (question >= AprilColorPlates.count()) return;
        shaders.draw(width, height);
        GuiRenderState.prepare(false);
        MenuGlass.beginLavalamp(this, shaders, width, height);
        try {
            AccountScreenStyle.window(left, top, panelWidth, panelHeight);
            String title = LanguageManager.translate("What number do you see?");
            MenuFont.TITLE.centered(MenuFont.TITLE.fit(title, panelWidth - 22), left, top + 12,
                    panelWidth, 19, AccountScreenStyle.TEXT);
            String counter = String.format(Locale.ROOT, LanguageManager.translate("Question %d of %d"),
                    question + 1, AprilColorPlates.count());
            MenuFont.SMALL.centered(counter, left, top + 33, panelWidth, 12, AccountScreenStyle.TEXT);
            drawPlate();
            super.drawScreen(mouseX, mouseY, partialTicks);
        } finally {
            MenuGlass.end();
        }
    }

    private void drawPlate() {
        if (plateTexture == null) {
            plateTexture = new DynamicTexture(AprilColorPlates.render(question));
            plateTexture.setBlurMipmap(true, false);
        }
        int x = (width - plateSize) / 2, y = top + 49;
        MenuRoundedRenderer.rect(x + 3, y + 3, plateSize - 6, plateSize - 6, plateSize / 2, 0x8009090C);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableAlpha();
        GlStateManager.bindTexture(plateTexture.getGlTextureId());
        GlStateManager.color(1, 1, 1, 1);
        drawModalRectWithCustomSizedTexture(x, y, 0, 0, plateSize, plateSize, plateSize, plateSize);
        GlStateManager.enableAlpha();
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (!button.enabled || !buttonList.contains(button) || question >= AprilColorPlates.count()) return;
        releasePlate();
        if (++question == AprilColorPlates.count()) {
            mc.displayGuiScreen(destination);
        } else {
            String[] choices = AprilColorPlates.get(question).choices;
            for (GuiButton answer : buttonList) answer.displayString = choices[answer.id];
        }
    }

    @Override protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode >= Keyboard.KEY_1 && keyCode <= Keyboard.KEY_4) {
            int choice = keyCode - Keyboard.KEY_1;
            if (choice < buttonList.size()) actionPerformed(buttonList.get(choice));
        }
    }

    @Override public void onGuiClosed() { releasePlate(); }

    private void releasePlate() {
        if (plateTexture != null) {
            plateTexture.deleteGlTexture();
            plateTexture = null;
        }
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
