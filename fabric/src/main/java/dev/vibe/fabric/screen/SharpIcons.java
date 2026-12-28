package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.ui.clickgui.SvgIconArt;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Sheet icons drawn once for every size on screen, so thin lines at small sizes stay whole. */
public final class SharpIcons {
    private static final Map<Identifier, Identifier> TEXTURES = new HashMap<>();

    private SharpIcons() { }

    public static void centered(GuiGraphicsExtractor g, String sheet, String name, float cx, float cy, int size, int tint) {
        int scale = Math.max(1, (int)Minecraft.getInstance().getWindow().getGuiScale()), pixels = size * scale;
        if (pixels <= 0) return;
        var id = Identifier.fromNamespaceAndPath("vibe", sheet + "/sharp/" + name + "/" + pixels);
        var texture = TEXTURES.computeIfAbsent(id, key -> upload(key, SvgIconArt.rasterize(sheet, name, pixels)));
        g.pose().pushMatrix().translate(Math.round((cx - size / 2f) * scale) / (float)scale, Math.round((cy - size / 2f) * scale) / (float)scale);
        g.blit(GuiPipeline.TEXTURED, texture, 0, 0, 0, 0, size, size, pixels, pixels, pixels, pixels, tint);
        g.pose().popMatrix();
    }

    public static Identifier upload(Identifier id, java.awt.image.BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (NativeImage pixels = new NativeImage(w, h, false)) {
            int[] row = new int[w];
            for (int y = 0; y < h; y++) {
                image.getRGB(0, y, w, 1, row, 0, w);
                for (int x = 0; x < w; x++) pixels.setPixel(x, y, row[x]);
            }
            var resource = TextureResources.from2dImage(id::toString, pixels, sampler);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resource));
        }
        return id;
    }
}
