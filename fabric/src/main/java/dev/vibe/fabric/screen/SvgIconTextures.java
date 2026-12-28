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

public final class SvgIconTextures {
    static final int RASTER_SIZE = 96;
    private static final Map<Identifier, Identifier> TEXTURES = new HashMap<>();

    private SvgIconTextures() { }

    public static void draw(GuiGraphicsExtractor graphics, String sheet, String name, int x, int y, int size, int tint) {
        Identifier id = Identifier.fromNamespaceAndPath("vibe", sheet + "/symbol/" + name);
        Identifier texture = TEXTURES.computeIfAbsent(id, key -> register(key, sheet, name));
        graphics.blit(GuiPipeline.TEXTURED, texture, x, y, 0, 0, size, size,
                RASTER_SIZE, RASTER_SIZE, RASTER_SIZE, RASTER_SIZE, tint);
    }

    public static void centered(GuiGraphicsExtractor graphics, String sheet, String name, float centerX, float centerY, int size, int tint) {
        graphics.pose().pushMatrix().translate(centerX - size / 2f, centerY - size / 2f);
        draw(graphics, sheet, name, 0, 0, size, tint);
        graphics.pose().popMatrix();
    }

    private static Identifier register(Identifier texture, String sheet, String name) {
        return upload(texture, SvgIconArt.rasterize(sheet, name, RASTER_SIZE));
    }

    static Identifier upload(Identifier texture, java.awt.image.BufferedImage image) {
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (NativeImage pixels = new NativeImage(RASTER_SIZE, RASTER_SIZE, false)) {
            for (int y = 0; y < RASTER_SIZE; y++)
                for (int x = 0; x < RASTER_SIZE; x++) pixels.setPixel(x, y, image.getRGB(x, y));
            var resource = TextureResources.from2dImage(texture::toString, pixels, sampler);
            Minecraft.getInstance().getTextureManager().registerProvider(texture, new ExternalTextureProvider(resource));
        }
        return texture;
    }
}
