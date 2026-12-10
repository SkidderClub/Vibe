package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Legacy MenuFont's shaped Segoe UI lines and ink bounds, uploaded through RenderPearl. */
final class LegacyMenuFont {
    static final LegacyMenuFont BODY = new LegacyMenuFont(Font.PLAIN, 12);
    static final LegacyMenuFont SMALL = new LegacyMenuFont(Font.PLAIN, 10);
    static final LegacyMenuFont TITLE = new LegacyMenuFont(Font.BOLD, 18);
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private final Font font;
    private final int size;
    private final LinkedHashMap<String, Label> labels = new LinkedHashMap<>(64, .75f, true);
    private static long nextTexture;

    private LegacyMenuFont(int style, int size) {
        this.font = new Font("Segoe UI", style, size);
        this.size = size;
    }

    private static int scale() { return Math.max(1, (int)Minecraft.getInstance().getWindow().getGuiScale()); }
    private static String clean(String value) { return value.indexOf('§') < 0 ? value : value.replaceAll("§.", ""); }

    float width(String value) {
        return value.isEmpty() ? 0 : label(value, scale()).advance;
    }

    String fit(String value, int width) {
        if (width <= 0) return "";
        if (width(value) <= width) return value;
        if (width("…") > width) return "";
        int[] points = clean(value).codePoints().toArray();
        int low = 0, high = points.length;
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (width(new String(points, 0, middle) + "…") <= width) low = middle;
            else high = middle - 1;
        }
        return new String(points, 0, low) + "…";
    }

    float height(String value) { return label(value, scale()).height; }

    void centered(GuiGraphicsExtractor graphics, String value, float x, float y, int width, float height, int color) {
        Label label = label(value, scale());
        draw(graphics, value, x + (width - label.inkWidth) / 2 - label.bearing,
                y + (height - label.height) / 2, color);
    }

    void draw(GuiGraphicsExtractor graphics, String value, float x, float y, int color) {
        if (value.isBlank()) return;
        int scale = scale();
        Label label = label(value, scale);
        if (label.texture == null) label.upload();
        var pose = graphics.pose().pushMatrix();
        pose.translate((Math.round((x + label.bearing) * scale) - 2f) / scale,
                (Math.round(y * scale) - 2f) / scale).scale(1f / scale);
        graphics.blit(GuiPipeline.TEXTURED, label.texture, 0, 0, 0, 0, label.pixelWidth, label.pixelHeight,
                label.pixelWidth, label.pixelHeight, color);
        pose.popMatrix();
    }

    private Label label(String text, int scale) {
        String clean = clean(text);
        String key = scale + ":" + clean;
        Label label = labels.get(key);
        if (label == null) {
            Font derived = font.deriveFont((float)size * scale);
            if (derived.canDisplayUpTo(clean) >= 0) derived = new Font(Font.DIALOG, font.getStyle(), size * scale);
            label = new Label(clean, derived, scale);
            labels.put(key, label);
        }
        long now = System.nanoTime();
        label.lastUsed = now;
        if (labels.size() > 384) {
            var iterator = labels.values().iterator();
            while (labels.size() > 384 && iterator.hasNext()) {
                Label oldest = iterator.next();
                if (oldest == label) break;
                if (oldest.texture != null && now - oldest.lastUsed < 1_000_000_000L) continue;
                if (oldest.texture != null) Minecraft.getInstance().getTextureManager().release(oldest.texture);
                iterator.remove();
            }
        }
        return label;
    }

    private static final class Label {
        final TextLayout layout;
        final Rectangle ink;
        final float advance, bearing, inkWidth, height;
        final int pixelWidth, pixelHeight;
        Identifier texture;
        long lastUsed;

        Label(String value, Font font, int scale) {
            layout = new TextLayout(value.isEmpty() ? " " : value, font, CONTEXT);
            ink = layout.getPixelBounds(CONTEXT, 0, 0);
            advance = value.isEmpty() ? 0 : layout.getAdvance() / scale;
            bearing = ink.x / (float)scale;
            inkWidth = ink.width / (float)scale;
            height = ink.height / (float)scale;
            pixelWidth = Math.max(1, ink.width + 4);
            pixelHeight = Math.max(1, ink.height + 4);
        }

        void upload() {
            BufferedImage image = new BufferedImage(pixelWidth, pixelHeight, BufferedImage.TYPE_INT_ARGB);
            var graphics = image.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            graphics.setColor(Color.WHITE);
            layout.draw(graphics, 2 - ink.x, 2 - ink.y);
            graphics.dispose();
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            texture = Identifier.fromNamespaceAndPath("vibe", "menu_font/" + nextTexture++);
            try (NativeImage pixels = new NativeImage(pixelWidth, pixelHeight, false)) {
                for (int y = 0; y < pixelHeight; y++) for (int x = 0; x < pixelWidth; x++) {
                    pixels.setPixel(x, y, image.getRGB(x, y) | 0x00ffffff);
                }
                var resource = TextureResources.from2dImage(() -> texture.toString(), pixels, sampler);
                Minecraft.getInstance().getTextureManager().registerProvider(texture, new ExternalTextureProvider(resource));
            }
        }
    }
}
