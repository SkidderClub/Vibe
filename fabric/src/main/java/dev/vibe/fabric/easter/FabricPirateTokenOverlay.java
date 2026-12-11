package dev.vibe.fabric.easter;

import com.luciad.imageio.webp.WebPImageReaderSpi;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Streams bundled WebP alpha frames for the PirateToken overlay into a single reusable GPU texture. */
final class FabricPirateTokenOverlay {
    private static final String FRAMES = "/assets/vibe/easter/pirat_token.zip";
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vibe", "easter/pirat_token");
    private static final Identifier SOUND = Identifier.fromNamespaceAndPath("vibe", "easter.pirat_token");
    private static final int FPS = 30;
    private static final int DURATION_MS = 9000;
    private static final int FRAME_COUNT = FPS * DURATION_MS / 1000;

    private final ExecutorService decoder = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Vibe PirateToken frames");
        thread.setDaemon(true);
        return thread;
    });
    private Playback playback;
    private SoundInstance sound;
    private TextureResources gpuTexture;
    private NativeImage staging;
    private int texW, texH;

    void play(Minecraft mc, boolean restart) {
        if (mc == null || mc.level == null || mc.player == null || (playback != null && !restart)) return;
        stop(mc);
        Playback next = new Playback(mc.level);
        playback = next;
        next.reader = decoder.submit(() -> decode(next));
    }

    boolean active() { return playback != null; }

    void worldChanged(Minecraft mc) {
        if (playback != null && playback.world != mc.level) stop(mc);
    }

    void render(Minecraft mc, GuiGraphicsExtractor graphics, long now) {
        Playback current = playback;
        if (current == null) return;
        if (current.world != mc.level) {
            stop(mc);
            return;
        }
        if (!current.started) {
            if (current.frames.isEmpty()) {
                if (current.finished) stop(mc);
                return;
            }
            current.started = true;
            current.start = now;
            if (mc.getSoundManager() != null) {
                sound = new SimpleSoundInstance(SOUND, SoundSource.MASTER, 1.0f, 1.0f, RandomSource.create(),
                        false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
                mc.getSoundManager().play(sound);
            }
        }
        long elapsed = now - current.start;
        if (elapsed >= DURATION_MS) {
            stop(mc);
            return;
        }
        long wanted = elapsed * FPS / 1000L;
        Frame next = null, head;
        while ((head = current.frames.peek()) != null && head.index <= wanted) {
            next = current.frames.poll();
        }
        if (next != null) upload(mc, next);
        if (gpuTexture == null || texW <= 0 || texH <= 0) return;

        int width = graphics.guiWidth(), height = graphics.guiHeight();
        float scale = Math.min(width / (float) texW, height / (float) texH);
        int w = Math.max(1, Math.round(texW * scale));
        int h = Math.max(1, Math.round(texH * scale));
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        graphics.blit(GuiPipeline.TEXTURED, TEXTURE, x, y, 0f, 0f, w, h, texW, texH, texW, texH);
    }

    void stop(Minecraft mc) {
        if (playback != null) {
            if (playback.reader != null) playback.reader.cancel(true);
            playback = null;
        }
        if (sound != null && mc != null && mc.getSoundManager() != null) mc.getSoundManager().stop(sound);
        sound = null;
        if (gpuTexture != null && mc != null && mc.getTextureManager() != null) {
            mc.getTextureManager().release(TEXTURE);
            gpuTexture = null;
        }
        if (staging != null) {
            staging.close();
            staging = null;
        }
        texW = texH = 0;
    }

    private void upload(Minecraft mc, Frame frame) {
        boolean recreated = gpuTexture == null || texW != frame.width || texH != frame.height;
        if (recreated) {
            if (staging != null) staging.close();
            staging = new NativeImage(frame.width, frame.height, false);
            texW = frame.width;
            texH = frame.height;
        }
        int i = 0;
        for (int y = 0; y < frame.height; y++) {
            for (int x = 0; x < frame.width; x++) {
                staging.setPixel(x, y, frame.argb[i++]);
            }
        }
        if (recreated) {
            if (gpuTexture != null) mc.getTextureManager().release(TEXTURE);
            gpuTexture = TextureResources.from2dImage(TEXTURE::toString, staging,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            mc.getTextureManager().registerProvider(TEXTURE, new ExternalTextureProvider(gpuTexture));
        } else {
            staging.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpuTexture.texture());
        }
    }

    private static void decode(Playback playback) {
        try (InputStream raw = FabricPirateTokenOverlay.class.getResourceAsStream(FRAMES)) {
            if (raw == null) throw new IOException("Missing PirateToken clip");
            try (ZipInputStream zip = new ZipInputStream(raw)) {
                ImageReader reader = new WebPImageReaderSpi().createReaderInstance();
                try {
                    for (int index = 0; index < FRAME_COUNT; index++) {
                        if (Thread.currentThread().isInterrupted()) return;
                        if (zip.getNextEntry() == null) throw new IOException("PirateToken clip ended at frame " + index);
                        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(zip)) {
                            reader.setInput(input);
                            BufferedImage image = reader.read(0);
                            playback.frames.put(new Frame(index, image));
                        }
                        zip.closeEntry();
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (InterruptedException canceled) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not read the PirateToken overlay", error);
        } finally {
            playback.finished = true;
        }
    }

    private static final class Playback {
        final ClientLevel world;
        final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(6);
        Future<?> reader;
        volatile boolean finished;
        boolean started;
        long start;

        Playback(ClientLevel world) { this.world = world; }
    }

    private static final class Frame {
        final int index, width, height;
        final int[] argb;

        Frame(int index, BufferedImage image) {
            this.index = index;
            width = image.getWidth();
            height = image.getHeight();
            argb = image.getRGB(0, 0, width, height, null, 0, width);
        }
    }
}
