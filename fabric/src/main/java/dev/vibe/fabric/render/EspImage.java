package dev.vibe.fabric.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.EspProfile.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Legacy Image ESP. Keep one upload slot per profile and decode the image off the render thread. */
public final class EspImage {
    private static final Identifier GHOST = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final EspImage[] CACHE = {new EspImage(0), new EspImage(1), new EspImage(2)};
    private final Identifier texture;
    private String name = "";
    private long retryAt;
    private CompletableFuture<BufferedImage> pending;
    private float aspect;
    private boolean ready;

    private EspImage(int index) {
        texture = Identifier.fromNamespaceAndPath("vibe", "esp/image_" + index);
    }

    public static void draw(GuiGraphicsExtractor graphics, Image settings, float x, float y, float scale) {
        draw(graphics, settings, x, y, scale, 1f);
    }

    static void draw(GuiGraphicsExtractor graphics, Image settings, float x, float y, float scale, float visibility) {
        var sprite = CACHE[settings.profile];
        sprite.update(settings.file.value().trim());
        float ratio = sprite.ready ? sprite.aspect : 1;
        float size = scale * (float)settings.size.decimal();
        float width = size * Math.min(1, ratio), height = size / Math.max(1, ratio);
        int color = 0xffffff | Math.round(255 * visibility * settings.opacity.number() / 100f) << 24;
        graphics.pose().pushMatrix().translate(x - width / 2, y - height - scale * (float)settings.offset.decimal())
                .scale(width, height);
        graphics.blit(GuiPipeline.TEXTURED, sprite.ready ? sprite.texture : GHOST, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, color);
        graphics.pose().popMatrix();
    }

    private void update(String requested) {
        long now = System.nanoTime();
        if (!requested.equals(name)) {
            ready = false;
            name = requested;
            retryAt = now + 180_000_000L;
            pending = null;
        }
        if (ready || requested.isEmpty() || now < retryAt) return;
        if (pending == null) {
            pending = CompletableFuture.supplyAsync(() -> readLocal(VibeFabric.DIRECTORY.resolve("esp-images"), requested));
            return;
        }
        if (!pending.isDone()) return;
        BufferedImage decoded = pending.getNow(null);
        pending = null;
        if (decoded == null) {
            retryAt = now + 2_000_000_000L;
            return;
        }
        int w = decoded.getWidth(), h = decoded.getHeight();
        try (NativeImage image = new NativeImage(w, h, false)) {
            int[] pixels = decoded.getRGB(0, 0, w, h, null, 0, w);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) image.setPixel(x, y, pixels[y * w + x]);
            var gpu = TextureResources.from2dImage(texture::toString, image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            Minecraft.getInstance().getTextureManager().registerProvider(texture, new ExternalTextureProvider(gpu));
        }
        aspect = (float)w / h;
        ready = true;
    }

    static BufferedImage readLocal(Path root, String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.contains("/") || lower.contains("\\") || lower.contains(":")
                || !(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) return null;
        try {
            var path = root.resolve(filename);
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > 8 * 1024 * 1024) return null;
            try (var stream = new FileImageInputStream(path.toFile())) {
                var readers = ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) return null;
                var reader = readers.next();
                try {
                    reader.setInput(stream, true, true);
                    if (reader.getWidth(0) > 1024 || reader.getHeight(0) > 1024) return null;
                    return reader.read(0);
                } finally { reader.dispose(); }
            }
        } catch (IOException | RuntimeException unavailable) {
            return null;
        }
    }
}
