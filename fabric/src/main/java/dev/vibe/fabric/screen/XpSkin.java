package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/**
 * Luna bitmaps, drawn at the exact size they have on screen. Painters work in Windows XP pixels: two for each GUI unit.
 * Only the caps keep their width. The column between them is stretched, so one bitmap serves every width.
 */
final class XpSkin {
    interface Painter { void paint(Graphics2D g, int w, int h); }
    private record Key(String name, int w, int h, int scale) { }
    private static final Map<Key, Identifier> TEXTURES = new HashMap<>();

    private XpSkin() { }

    static void draw(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int cap, int tint, Painter painter) {
        if (w <= 0 || h <= 0) return;
        float projected = (float)Math.hypot(g.pose().m00(), g.pose().m01());
        int scale = Math.clamp(Math.round((float)Minecraft.getInstance().getWindow().getGuiScale() * Math.max(1f, projected)), 1, 12);
        boolean stretch = w > 2 * cap + 1;
        int source = stretch ? 2 * cap + 1 : w;
        var texture = TEXTURES.computeIfAbsent(new Key(name, source, h, scale), key -> raster(key, painter));
        int tw = source * scale, th = h * scale;
        if (!stretch) {
            part(g, texture, x, y, 0, w, h, tw, tw, th, tint);
            return;
        }
        part(g, texture, x, y, 0, cap, h, cap * scale, tw, th, tint);
        part(g, texture, x + cap, y, cap * scale, w - 2 * cap, h, scale, tw, th, tint);
        part(g, texture, x + w - cap, y, (cap + 1) * scale, cap, h, cap * scale, tw, th, tint);
    }

    private static void part(GuiGraphicsExtractor g, Identifier texture, int x, int y, int u, int w, int h,
                             int region, int tw, int th, int tint) {
        g.blit(GuiPipeline.TEXTURED, texture, x, y, u, 0, w, h, region, th, tw, th, tint);
    }

    private static Identifier raster(Key key, Painter painter) {
        var image = new BufferedImage(key.w * key.scale, key.h * key.scale, BufferedImage.TYPE_INT_ARGB);
        var pen = image.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        pen.scale(key.scale / 2d, key.scale / 2d);
        painter.paint(pen, key.w * 2, key.h * 2);
        pen.dispose();
        return upload(key.name + "_" + key.w + "_" + key.h + "_" + key.scale, image);
    }

    static Identifier upload(String name, BufferedImage image) {
        var id = Identifier.fromNamespaceAndPath("vibe", "xp/" + name);
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (NativeImage pixels = new NativeImage(image.getWidth(), image.getHeight(), false)) {
            for (int y = 0; y < image.getHeight(); y++)
                for (int x = 0; x < image.getWidth(); x++) pixels.setPixel(x, y, image.getRGB(x, y));
            var resource = TextureResources.from2dImage(id::toString, pixels, sampler);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resource));
        }
        return id;
    }

    /** Vertical gradient from pairs of a position in percent and a color. */
    static LinearGradientPaint vertical(float top, float bottom, int... stops) {
        return gradient(0, top, 0, bottom, stops);
    }

    static LinearGradientPaint gradient(float x, float y, float toX, float toY, int... stops) {
        var at = new float[stops.length / 2];
        var colors = new Color[at.length];
        for (int i = 0; i < at.length; i++) {
            at[i] = stops[2 * i] / 100f;
            colors[i] = new Color(stops[2 * i + 1]);
        }
        return new LinearGradientPaint(x, y, toX, toY, at, colors);
    }
}
