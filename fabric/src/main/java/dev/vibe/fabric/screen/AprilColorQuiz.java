package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.ui.menu.AprilColorPlates;
import java.time.LocalDate;
import java.time.MonthDay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Once-per-launch April Fools detour with Legacy's original color plates. */
public final class AprilColorQuiz extends Screen {
    private static final Identifier PLATE = Identifier.fromNamespaceAndPath("vibe", "menu/color_plate");
    private static boolean shown;
    private final Screen destination;
    private int question, x, y, w, h, size;
    private boolean uploaded;

    public AprilColorQuiz(Screen destination) {
        super(Component.literal("What number do you see?"));
        this.destination = destination;
    }

    public static Screen title() {
        Screen home = dev.vibe.fabric.VibeFabric.IDENTITY.isConfigured() ? new VibeHome() : new GamertagSetup();
        if (shown || !MonthDay.from(LocalDate.now()).equals(MonthDay.of(4, 1))) return home;
        shown = true;
        return new AprilColorQuiz(home);
    }

    @Override protected void init() {
        w = Math.min(352, width - 18);
        size = Math.max(12, Math.min(208, Math.min(w - 26, height - 90)));
        h = size + 79;
        x = (width - w) / 2;
        y = (height - h) / 2;
        String[] choices = AprilColorPlates.choices(question);
        int span = w - 24 - (choices.length - 1) * 5;
        for (int i = 0; i < choices.length; i++) {
            int offset = i * span / choices.length;
            int buttonWidth = (i + 1) * span / choices.length - offset;
            addRenderableWidget(new Glass.Control(Glass.Theme.LAVALAMP, x + 12 + offset + i * 5, y + h - 29,
                    buttonWidth, 20, choices[i], false, this::advance));
        }
    }

    private void advance() {
        release();
        if (++question == AprilColorPlates.count()) minecraft.gui.setScreen(destination);
        else rebuildWidgets();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if ((key >= InputConstants.KEY_1 && key <= InputConstants.KEY_4)
                || (key >= InputConstants.KEY_NUMPAD1 && key <= InputConstants.KEY_NUMPAD4)) {
            advance();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor graphics) { MenuBackdrops.draw(graphics); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        Glass.panel(graphics, Glass.Theme.LAVALAMP, x, y, w, h);
        LegacyMenuFont.TITLE.centered(graphics, getTitle().getString(), x, y + 8, w, 20, Glass.TEXT);
        graphics.centeredText(font, "Question " + (question + 1) + " of " + AprilColorPlates.count(),
                width / 2, y + 28, Glass.MUTED);
        if (!uploaded) upload();
        var centered = (width - size) / 2;
        graphics.blit(GuiPipeline.TEXTURED, PLATE, centered, y + 40, 0, 0, size, size, size, size, size, size);
        super.extractRenderState(graphics);
    }

    private void upload() {
        var plate = AprilColorPlates.render(question);
        int dimension = plate.getWidth();
        try (NativeImage image = new NativeImage(dimension, dimension, false)) {
            for (int y = 0; y < dimension; y++) for (int x = 0; x < dimension; x++)
                image.setPixel(x, y, plate.getRGB(x, y));
            var texture = TextureResources.from2dImage(PLATE::toString, image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            minecraft.getTextureManager().registerProvider(PLATE, new ExternalTextureProvider(texture));
        }
        uploaded = true;
    }

    private void release() {
        if (uploaded) minecraft.getTextureManager().release(PLATE);
        uploaded = false;
    }

    @Override public void removed() { release(); }
}
