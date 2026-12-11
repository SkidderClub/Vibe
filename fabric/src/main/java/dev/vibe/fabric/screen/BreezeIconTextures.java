package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.ui.clickgui.BreezeIconArt;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

final class BreezeIconTextures {
    private static final int RASTER_SIZE = 96;
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();

    private BreezeIconTextures() { }

    static void draw(GuiGraphicsExtractor graphics, String name, int x, int y, int size, int tint) {
        Identifier texture = TEXTURES.computeIfAbsent(name, BreezeIconTextures::register);
        graphics.blit(GuiPipeline.TEXTURED, texture, x, y, 0, 0, size, size,
                RASTER_SIZE, RASTER_SIZE, RASTER_SIZE, RASTER_SIZE, tint);
    }

    private static Identifier register(String name) {
        var image = BreezeIconArt.rasterize(name, RASTER_SIZE);
        Identifier texture = Identifier.fromNamespaceAndPath("vibe", "breeze/symbol/" + name);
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
