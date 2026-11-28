package dev.vibe.easter;

import com.luciad.imageio.webp.WebPImageReaderSpi;
import dev.vibe.ui.effect.EffectState;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/** Streams the bundled alpha frames into a single texture without blocking the render thread on decoding. */
final class PirateTokenOverlay {
    private static final String FRAMES = "/assets/vibe/easter/pirat_token.zip";
    private static final ResourceLocation SOUND = new ResourceLocation("vibe", "easter.pirat_token");
    private static final int FPS = 30;
    private static final int DURATION_MS = 9000;
    private static final int FRAME_COUNT = FPS * DURATION_MS / 1000;

    private final ExecutorService decoder = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Vibe PirateToken frames");
        thread.setDaemon(true);
        return thread;
    });
    private Playback playback;
    private ISound sound;
    private int texture, textureWidth, textureHeight;
    private IntBuffer pixels;

    void play(Minecraft mc, boolean restart) {
        if (mc.theWorld == null || mc.thePlayer == null || (playback != null && !restart)) return;
        stop(mc);
        Playback next = new Playback(mc.theWorld);
        playback = next;
        next.reader = decoder.submit(() -> decode(next));
    }

    boolean active() { return playback != null; }

    void worldChanged(Minecraft mc) {
        if (playback != null && playback.world != mc.theWorld) stop(mc);
    }

    void render(Minecraft mc, int width, int height, long now) {
        Playback current = playback;
        if (current == null) return;
        if (current.world != mc.theWorld) {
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
            if (mc.getSoundHandler() != null) {
                sound = PositionedSoundRecord.create(SOUND, 1.0F);
                mc.getSoundHandler().playSound(sound);
            }
        }
        long elapsed = now - current.start;
        if (elapsed >= DURATION_MS) {
            stop(mc);
            return;
        }
        long wanted = elapsed * FPS / 1000;
        Frame next = null, head;
        while ((head = current.frames.peek()) != null && head.index <= wanted) {
            next = current.frames.poll();
        }
        if (next == null && texture == 0) return;
        try (EffectState ignored = new EffectState()) {
            HolidayRenderer.prepare();
            if (next != null) upload(next);
            float scale = Math.min(width / (float) textureWidth, height / (float) textureHeight);
            float w = textureWidth * scale, h = textureHeight * scale;
            HolidayRenderer.image(texture, (width - w) * .5F, (height - h) * .5F, w, h, 0, 0, 1, 1, 1);
        }
    }

    void stop(Minecraft mc) {
        if (playback != null) {
            playback.reader.cancel(true);
            playback = null;
        }
        if (sound != null && mc.getSoundHandler() != null) mc.getSoundHandler().stopSound(sound);
        sound = null;
        if (texture != 0) GL11.glDeleteTextures(texture);
        texture = 0;
    }

    private void upload(Frame frame) {
        if (pixels == null || pixels.capacity() < frame.argb.length) pixels = BufferUtils.createIntBuffer(frame.argb.length);
        pixels.clear();
        pixels.put(frame.argb);
        pixels.flip();
        if (texture == 0) {
            texture = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            textureWidth = textureHeight = 0;
        } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        }
        if (textureWidth != frame.width || textureHeight != frame.height) {
            textureWidth = frame.width;
            textureHeight = frame.height;
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, textureWidth, textureHeight, 0,
                    GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        } else {
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, textureWidth, textureHeight,
                    GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        }
    }

    private static void decode(Playback playback) {
        try (InputStream raw = PirateTokenOverlay.class.getResourceAsStream(FRAMES)) {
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
            LogManager.getLogger("Vibe").warn("Could not read the PirateToken overlay", error);
        } finally {
            playback.finished = true;
        }
    }

    private static final class Playback {
        final WorldClient world;
        final ArrayBlockingQueue<Frame> frames = new ArrayBlockingQueue<>(6);
        Future<?> reader;
        volatile boolean finished;
        boolean started;
        long start;

        Playback(WorldClient world) { this.world = world; }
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
