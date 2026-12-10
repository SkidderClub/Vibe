package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.language.LanguageManager;
import dev.vibe.ui.menu.LanguageFlagArt;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

final class LanguageFlagTextures {
    private static final Map<String, Identifier> IMAGES = new HashMap<>();
    private static final int WIDTH = 120, HEIGHT = 80;

    private LanguageFlagTextures() { }

    static void draw(GuiGraphicsExtractor graphics, String language, int x, int y) {
        String name = LanguageManager.normalizeLanguage(language);
        var icon = IMAGES.computeIfAbsent(name, LanguageFlagTextures::upload);
        int height = "English".equals(name) ? 12 : 16;
        graphics.blit(GuiPipeline.TEXTURED, icon, x, y + (16 - height) / 2, 0, 0,
                24, height, WIDTH, HEIGHT, WIDTH, HEIGHT);
    }

    private static Identifier upload(String language) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.scale(4, 4);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            new LanguageFlagArt() {
                @Override protected void rect(int left, int top, int right, int bottom, int color) {
                    g.setColor(new Color(color, true));
                    g.fillRect(left, top, right - left, bottom - top);
                }
                @Override protected void polygon(int color, float... points) {
                    var path = new Path2D.Float();
                    path.moveTo(points[0], points[1]);
                    for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
                    path.closePath();
                    g.setColor(new Color(color, true));
                    g.fill(path);
                }
            }.draw(language);
        } finally { g.dispose(); }
        var id = Identifier.fromNamespaceAndPath("vibe", "flags/" + LanguageManager.languages().indexOf(language));
        try (NativeImage pixels = new NativeImage(WIDTH, HEIGHT, false)) {
            for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) pixels.setPixel(x, y, image.getRGB(x, y));
            var texture = TextureResources.from2dImage(id::toString, pixels,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
        return id;
    }
}
