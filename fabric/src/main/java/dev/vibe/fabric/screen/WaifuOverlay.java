package dev.vibe.fabric.screen;

import com.luciad.imageio.webp.WebPImageReaderSpi;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLMouse;

/** Legacy image placement and gravity on the modern GUI texture path. */
public final class WaifuOverlay {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vibe", "gui/waifu");
    private static Path selected;
    private static long modified, nextCheck, lastFrame;
    private static boolean ready, dragging, held;
    private static int imageWidth, imageHeight;
    private static float offsetX, offsetY, vx, vy, grabX, grabY;
    private static CompletableFuture<BufferedImage> loading;

    private WaifuOverlay() { }

    public static void extract(Screen screen, GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        var settings = VibeFabric.MODULES.waifu;
        if (!settings.module.active()) {
            release(client);
            return;
        }
        Path wanted = settings.selectedFile();
        if (wanted == null) {
            release(client);
            return;
        }
        if (!GuiParticleOverlay.selected(screen, settings.targets)) return;
        long now = System.currentTimeMillis();
        refresh(client, wanted, now);
        if (!ready) return;
        int width = Math.max(1, (int)Math.round(imageWidth * settings.scale.decimal()));
        int height = Math.max(1, (int)Math.round(imageHeight * settings.scale.decimal()));
        int baseX = screen.width - width - 8, baseY = screen.height - height - 8;
        if (settings.gravity.on()) {
            float delta = lastFrame == 0 ? 1 : Math.clamp((now - lastFrame) / 16.67f, 0, 3);
            step(screen, graphics.mouseX(), graphics.mouseY(), baseX, baseY, width, height, now, delta);
        } else {
            offsetX = offsetY = vx = vy = 0;
            dragging = held = false;
        }
        lastFrame = now;
        graphics.nextStratum();
        graphics.blit(GuiPipeline.TEXTURED, TEXTURE, Math.round(baseX + offsetX), Math.round(baseY + offsetY),
                0, 0, width, height, imageWidth, imageHeight, imageWidth, imageHeight);
    }

    private static void refresh(Minecraft client, Path wanted, long now) {
        if (!wanted.equals(selected) || now >= nextCheck) {
            nextCheck = now + 750;
            long stamp;
            try { stamp = Files.getLastModifiedTime(wanted).toMillis(); }
            catch (IOException ignored) { stamp = -1; }
            if (!wanted.equals(selected) || stamp != modified) {
                release(client);
                selected = wanted;
                modified = stamp;
                if (stamp >= 0) loading = CompletableFuture.supplyAsync(() -> read(wanted));
            }
        }
        if (loading == null || !loading.isDone()) return;
        var image = loading.getNow(null);
        loading = null;
        if (image == null) return;
        imageWidth = image.getWidth();
        imageHeight = image.getHeight();
        try (var pixels = new NativeImage(imageWidth, imageHeight, false)) {
            for (int y = 0; y < imageHeight; y++)
                for (int x = 0; x < imageWidth; x++) pixels.setPixel(x, y, image.getRGB(x, y));
            var texture = TextureResources.from2dImage(TEXTURE::toString, pixels,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            client.getTextureManager().registerProvider(TEXTURE, new ExternalTextureProvider(texture));
            ready = true;
        } catch (RuntimeException error) {
            VibeFabric.LOGGER.debug("Could not display the selected Waifu image", error);
        }
    }

    private static BufferedImage read(Path path) {
        try {
            if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".webp")) return ImageIO.read(path.toFile());
            try (var input = ImageIO.createImageInputStream(path.toFile())) {
                if (input == null) return null;
                var reader = new WebPImageReaderSpi().createReaderInstance();
                try {
                    reader.setInput(input, true, true);
                    return reader.read(0);
                } finally { reader.dispose(); }
            }
        } catch (IOException | RuntimeException | LinkageError error) {
            VibeFabric.LOGGER.debug("Could not load the selected Waifu image", error);
            return null;
        }
    }

    private static void step(Screen screen, int mx, int my, int left, int top, int width, int height, long now, float delta) {
        boolean down = (SDLMouse.SDL_GetMouseState(null, null) & SDLMouse.SDL_BUTTON_LMASK) != 0;
        if (down && !held && mx >= left + offsetX && mx < left + offsetX + width
                && my >= top + offsetY && my < top + offsetY + height) {
            dragging = true;
            grabX = mx - left - offsetX;
            grabY = my - top - offsetY;
            vx = vy = 0;
        }
        held = down;
        if (dragging && held) {
            vx = Math.clamp(vx + (mx - grabX - left - offsetX) * .18f * delta, -24, 24);
            vy = Math.clamp(vy + (my - grabY - top - offsetY) * .18f * delta, -24, 24);
        } else {
            dragging = false;
            vy += .52f * delta;
            vx += (float)Math.sin(now / 640.0) * .018f * delta;
        }
        offsetX += vx * delta;
        offsetY += vy * delta;
        if (!dragging) vx *= .998f;
        float minX = Math.min(8, width + 8f - screen.width), minY = Math.min(8, height + 8f - screen.height);
        if (offsetX < minX || offsetX > 8) { offsetX = Math.clamp(offsetX, minX, 8); vx *= -.68f; }
        if (offsetY < minY || offsetY > 8) { offsetY = Math.clamp(offsetY, minY, 8); vy *= -.52f; }
    }

    public static void release(Minecraft client) {
        if (ready) client.getTextureManager().release(TEXTURE);
        if (loading != null) loading.cancel(false);
        loading = null;
        selected = null;
        ready = false;
        dragging = held = false;
        lastFrame = 0;
    }
}
