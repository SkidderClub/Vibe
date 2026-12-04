package dev.vibe.ui.render.esp;

import dev.vibe.module.impl.visual.EspModule;
import dev.vibe.module.impl.visual.EspModule.FireSettings;
import dev.vibe.ui.effect.EffectProgram;
import dev.vibe.ui.effect.EffectState;
import dev.vibe.ui.effect.SceneTexture;
import java.io.IOException;
import java.nio.IntBuffer;
import net.minecraft.client.renderer.OpenGlHelper;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;

/** Batches the posed, skin-cutout silhouettes by appearance before compositing the flames. */
public final class ShaderFireRenderer {
    private static final Mask[] MASKS = {new Mask(), new Mask(), new Mask()};
    private static final IntBuffer VIEWPORT = BufferUtils.createIntBuffer(16);
    private static final long START = System.nanoTime();
    private static EffectProgram geometryProgram, fireProgram;
    private static boolean unavailable;
    private static FireSettings preview;
    private static int previewColor;

    private ShaderFireRenderer() { }

    static boolean supported() {
        return OpenGlHelper.framebufferSupported && OpenGlHelper.shadersSupported && !unavailable;
    }

    public static void beginPreview(EspModule esp, int profile, int team, boolean hurt, boolean occluded) {
        preview = null;
        if (!supported() || !esp.getModes().isSelected(EspModule.SHADER_FIRE)) return;
        FireSettings settings = esp.getShaderFire(profile);
        if (occluded && !settings.throughWalls.isEnabled()) return;
        preview = settings;
        previewColor = color(esp, settings, profile, team, hurt, 1);
    }

    public static boolean previewing() { return preview != null; }

    public static void capturePreview(Runnable model) {
        if (preview != null) capture(0, preview, previewColor, false, model);
    }

    public static void endPreview() {
        preview = null;
        finish();
    }

    static int color(EspModule esp, FireSettings settings, int profile, int team, boolean hurt, float opacity) {
        int color = settings.resolveColor(team, hurt, seconds());
        int override = esp.inheritedColorOverride(profile, team, hurt);
        int rgb = (override == 0 ? color : override) & 0xFFFFFF;
        return Math.round((color >>> 24) * opacity) << 24 | rgb;
    }

    static void capture(int profile, FireSettings settings, int color, boolean world, Runnable model) {
        int alpha = color >>> 24;
        if (alpha == 0 || !supported() || !preparePrograms()) return;
        try (EffectState state = new EffectState()) {
            VIEWPORT.clear();
            GL11.glGetInteger(GL11.GL_VIEWPORT, VIEWPORT);
            int x = VIEWPORT.get(0), y = VIEWPORT.get(1), width = VIEWPORT.get(2), height = VIEWPORT.get(3);
            if (width <= 0 || height <= 0) return;
            int skin = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            Mask mask = MASKS[profile];
            if (mask.settings != null && !mask.matches(state.destination(), x, y, width, height)) composite(mask);
            if (!mask.bind(width, height)) {
                unavailable = true;
                for (Mask entry : MASKS) entry.release();
                LogManager.getLogger("Vibe").warn("ShaderFire framebuffer is incomplete");
                return;
            }
            GL11.glViewport(0, 0, width, height);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            if (mask.settings == null) {
                GL11.glClearColor(0, 0, 0, 0);
                GL11.glClearDepth(1);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            }

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, skin);
            geometryProgram.bind();
            geometryProgram.integer("Skin", 0);
            geometryProgram.vec4("Color", (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                    (color & 255) / 255F, alpha / 255F);
            boolean clip = ChamsSceneDepth.bind(geometryProgram, world && !settings.throughWalls.isEnabled());
            geometryProgram.integer("SceneSide", clip ? 1 : -1);
            if (clip) ChamsSceneDepth.origin(geometryProgram, true);
            model.run();
            mask.settings = settings;
            mask.clipScene = clip;
            mask.destination = state.destination();
            mask.x = x;
            mask.y = y;
        }
    }

    static void finish() {
        for (Mask mask : MASKS) {
            if (mask.settings != null) composite(mask);
        }
    }

    private static void composite(Mask mask) {
        boolean scissored = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        FireSettings settings = mask.settings;
        mask.settings = null;
        try (EffectState ignored = new EffectState()) {
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, mask.destination);
            GL11.glViewport(mask.x, mask.y, mask.width, mask.height);
            if (scissored) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, mask.texture);
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, mask.depth);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            fireProgram.bind();
            fireProgram.integer("Mask", 0);
            fireProgram.integer("MaskDepth", 1);
            fireProgram.integer("ClipScene", ChamsSceneDepth.bind(fireProgram, mask.clipScene) ? 1 : 0);
            fireProgram.vec2("Size", mask.width, mask.height);
            // Screen-relative dimensions keep the flames readable without growing at a higher GUI scale.
            float scale = Math.max(.65F, mask.height / 720F);
            fireProgram.scalar("Width", settings.outlineWidth.getFloat() * scale);
            fireProgram.scalar("Height", settings.height.getFloat() * scale);
            fireProgram.scalar("Time", (float) (seconds() * settings.speed.getDouble()));
            fireProgram.scalar("Glow", settings.glow.getFloat());
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2f(-1, -1);
            GL11.glVertex2f(1, -1);
            GL11.glVertex2f(1, 1);
            GL11.glVertex2f(-1, 1);
            GL11.glEnd();
        }
    }

    private static boolean preparePrograms() {
        if (geometryProgram != null) return true;
        try {
            geometryProgram = new EffectProgram("ShaderFireMask.vert", "ShaderFireMask.frag");
            fireProgram = new EffectProgram("ChamsHalo.vert", "ShaderFire.frag");
            return true;
        } catch (IOException failure) {
            if (geometryProgram != null) geometryProgram.close();
            geometryProgram = null;
            unavailable = true;
            LogManager.getLogger("Vibe").warn("ShaderFire shader is unavailable", failure);
            return false;
        }
    }

    private static double seconds() { return (System.nanoTime() - START) * 1.0e-9; }

    private static final class Mask {
        int framebuffer, texture, depth, width, height, destination, x, y;
        FireSettings settings;
        boolean clipScene;

        boolean matches(int destination, int x, int y, int width, int height) {
            return this.destination == destination && this.x == x && this.y == y && this.width == width && this.height == height;
        }

        boolean bind(int w, int h) {
            if (framebuffer != 0 && width == w && height == h) {
                OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
                return true;
            }
            release();
            width = w;
            height = h;
            texture = SceneTexture.allocate(w, h, false);
            depth = SceneTexture.allocate(w, h, true);
            framebuffer = OpenGlHelper.glGenFramebuffers();
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
            return OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER) == OpenGlHelper.GL_FRAMEBUFFER_COMPLETE;
        }

        void release() {
            if (framebuffer != 0) OpenGlHelper.glDeleteFramebuffers(framebuffer);
            if (texture != 0) GL11.glDeleteTextures(texture);
            if (depth != 0) GL11.glDeleteTextures(depth);
            framebuffer = texture = depth = 0;
            settings = null;
        }
    }
}
