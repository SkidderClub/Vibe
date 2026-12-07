package dev.vibe.ui.render.esp;

import dev.vibe.module.impl.visual.EspModule;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.module.impl.visual.EspModule.FireSettings;
import dev.vibe.module.impl.visual.EspModule.GlassSettings;
import dev.vibe.module.impl.visual.EspModule.GlowSettings;
import dev.vibe.module.impl.visual.EspModule.ShaderEffect;
import dev.vibe.module.impl.visual.EspModule.ShaderOptions;
import dev.vibe.module.impl.visual.EspModule.ShaderSettings;
import dev.vibe.module.impl.visual.EspModule.WaveSettings;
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

/** Captures posed silhouettes and composites the selected shader effects in screen space. */
public final class ShaderEspRenderer {
    static final int CHESTS = 3, ITEMS = 4;
    private static final Mask[][] MASKS = new Mask[ShaderEffect.DRAW_ORDER.size()][5];
    private static final DistanceField FIELD = new DistanceField();
    private static final SceneTexture GLASS_SCENE = new SceneTexture();
    private static final IntBuffer VIEWPORT = BufferUtils.createIntBuffer(16);
    private static final long START = System.nanoTime();
    private static EffectProgram geometryProgram, fireProgram, distanceProgram, auraProgram, glassProgram;
    private static boolean unavailable, fireUnavailable, fieldUnavailable, glassUnavailable, glassSceneReady;
    private static EspModule preview;
    private static int previewProfile, previewTeam;
    private static boolean previewHurt, previewOccluded;

    static {
        for (Mask[] profiles : MASKS) for (int i = 0; i < profiles.length; i++) profiles[i] = new Mask();
    }

    private ShaderEspRenderer() { }

    static boolean supported() {
        return OpenGlHelper.framebufferSupported && OpenGlHelper.shadersSupported && !unavailable;
    }

    public static void beginPreview(EspModule esp, int profile, int team, boolean hurt, boolean occluded) {
        preview = supported() && esp.hasShaderEffects() ? esp : null;
        if (preview != null && esp.getModes().isSelected(EspModule.SHADER_GLASS)) captureGlassScene();
        previewProfile = profile;
        previewTeam = team;
        previewHurt = hurt;
        previewOccluded = occluded;
    }

    static void captureGlassScene() {
        glassSceneReady = false;
        if (!preparePrograms(ShaderEffect.GLASS)) return;
        try (EffectState state = new EffectState()) {
            VIEWPORT.clear();
            GL11.glGetInteger(GL11.GL_VIEWPORT, VIEWPORT);
            int width = VIEWPORT.get(2), height = VIEWPORT.get(3);
            if (width <= 0 || height <= 0) return;
            GLASS_SCENE.capture(VIEWPORT.get(0), VIEWPORT.get(1), width, height, false);
            glassSceneReady = true;
        }
    }

    public static boolean previewing() { return preview != null; }

    public static void capturePreview(Runnable model) {
        if (preview != null) capturePlayer(preview, previewProfile, previewTeam, previewHurt, 1, 0, false, previewOccluded, model);
    }

    public static void endPreview() {
        preview = null;
        finish();
    }

    static void captureWorld(EspModule esp, int profile, int team, boolean hurt, float opacity, double distanceSq, Runnable model) {
        capturePlayer(esp, profile, team, hurt, opacity, distanceSq, true, false, model);
    }

    public static void previewObject(ShaderOptions options, Esp2DSettings.Gradient colors,
                                     double distance, boolean occluded, Runnable maskModel, Runnable model) {
        if (!supported() || !options.active()) {
            model.run();
            return;
        }
        if (options.selected(ShaderEffect.GLASS)) captureGlassScene();
        try {
            captureEffects(options, colors, CHESTS, 0, false, 0, 1, distance * distance, false, occluded, maskModel);
            model.run();
        } finally {
            finish();
        }
    }

    static void captureObject(ShaderOptions options, Esp2DSettings.Gradient colors, int channel, float opacity,
                              double distanceSq, Runnable model) {
        captureEffects(options, colors, channel, 0, false, 0, opacity, distanceSq, true, false, model);
    }

    private static void capturePlayer(EspModule esp, int profile, int team, boolean hurt, float opacity,
                                      double distanceSq, boolean world, boolean occluded, Runnable model) {
        int resolved = esp.resolvedProfile(profile);
        captureEffects(esp.getShaders(profile), esp.get2D(resolved).global, resolved, team, hurt,
                esp.inheritedColorOverride(profile, team, hurt), opacity, distanceSq, world, occluded, model);
    }

    private static void captureEffects(ShaderOptions options, Esp2DSettings.Gradient colors, int channel, int team,
                                       boolean hurt, int override, float opacity, double distanceSq,
                                       boolean world, boolean occluded, Runnable model) {
        EspGradient gradient = null;
        for (ShaderEffect effect : ShaderEffect.DRAW_ORDER) {
            if (!options.selected(effect) || effect == ShaderEffect.GLASS && !glassSceneReady) continue;
            ShaderSettings settings = options.get(effect);
            double range = settings.range.getDouble();
            if (distanceSq > range * range) continue;
            float alpha = opacity * settings.opacity.getFloat() / 100F;
            boolean global = settings.colorMode.is("Global Gradient");
            if (global && gradient == null) {
                gradient = new EspGradient(colors, System.nanoTime() / 1.0e9, team, hurt);
            }
            int color = global ? 0xFFFFFFFF : settings.resolveColor(team, hurt, seconds());
            int tint = Math.round((color >>> 24) * alpha) << 24 | ((override == 0 ? color : override) & 0xFFFFFF);
            capture(channel, settings, tint, global ? gradient : null, override, world, occluded, model);
        }
    }

    private static void capture(int channel, ShaderSettings settings, int color, EspGradient gradient, int override,
                                boolean world, boolean occluded, Runnable model) {
        int alpha = color >>> 24;
        if (alpha == 0 || !supported() || !preparePrograms(settings.effect)) return;
        try (EffectState state = new EffectState()) {
            VIEWPORT.clear();
            GL11.glGetInteger(GL11.GL_VIEWPORT, VIEWPORT);
            int x = VIEWPORT.get(0), y = VIEWPORT.get(1), width = VIEWPORT.get(2), height = VIEWPORT.get(3);
            if (width <= 0 || height <= 0) return;
            int skin = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            Mask mask = MASKS[settings.effect.ordinal()][channel];
            if (mask.settings != null && (mask.settings != settings
                    || !mask.matches(state.destination(), x, y, width, height, world, occluded))) composite(mask);
            if (!mask.bind(width, height)) {
                unavailable = true;
                for (Mask[] profiles : MASKS) for (Mask entry : profiles) entry.release();
                FIELD.release();
                LogManager.getLogger("Vibe").warn("Shader ESP framebuffer is incomplete");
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
            bindGradient(gradient, override, width, height);
            model.run();
            mask.settings = settings;
            mask.world = world;
            mask.occluded = occluded;
            mask.destination = state.destination();
            mask.x = x;
            mask.y = y;
        }
    }

    static void finish() {
        for (Mask[] profiles : MASKS) for (Mask mask : profiles) if (mask.settings != null) composite(mask);
        glassSceneReady = false;
    }

    private static void bindGradient(EspGradient gradient, int override, int width, int height) {
        geometryProgram.integer("GradientCount", gradient == null ? 0 : gradient.colors.length);
        if (gradient == null) return;
        geometryProgram.vec2("GradientSize", width, height);
        geometryProgram.vec2("GradientDirection", gradient.dx, gradient.dy);
        geometryProgram.scalar("GradientPhase", gradient.phase);
        for (int i = 0; i < gradient.colors.length; i++) {
            int color = gradient.colors[i];
            if (override != 0) color = (color & 0xFF000000) | (override & 0xFFFFFF);
            geometryProgram.vec4("GradientColors[" + i + "]", (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                    (color & 255) / 255F, (color >>> 24) / 255F);
            geometryProgram.scalar("GradientStops[" + i + "]", gradient.positions[i]);
        }
    }

    private static void composite(Mask mask) {
        boolean scissored = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        ShaderSettings settings = mask.settings;
        mask.settings = null;
        try (EffectState ignored = new EffectState()) {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            float scale = Math.max(.65F, mask.height / 720F);
            boolean fire = settings.effect == ShaderEffect.FIRE;
            boolean glass = settings.effect == ShaderEffect.GLASS;
            if (glass && !glassSceneReady || !fire && !glass && !prepareDistance(mask, settings, scale)) return;
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, mask.destination);
            GL11.glViewport(mask.x, mask.y, mask.width, mask.height);
            if (scissored) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, mask.texture);
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, mask.depth);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            EffectProgram program = glass ? glassProgram : fire ? fireProgram : auraProgram;
            program.bind();
            program.integer("Mask", 0);
            program.integer("MaskDepth", 1);
            boolean worldDepth = ChamsSceneDepth.bind(program, mask.world);
            program.integer("OcclusionMode", mask.occluded ? 2 : worldDepth ? 1 : 0);
            int behind = settings.behindWallsColor.getArgb();
            program.vec4("OccludedColor", (behind >> 16 & 255) / 255F, (behind >> 8 & 255) / 255F,
                    (behind & 255) / 255F, (behind >>> 24) / 255F);
            program.vec2("Size", mask.width, mask.height);
            if (fire) {
                FireSettings flame = (FireSettings) settings;
                program.scalar("Width", flame.outlineWidth.getFloat() * scale);
                program.scalar("Height", flame.height.getFloat() * scale);
                program.scalar("Time", (float) (seconds() * flame.speed.getDouble()));
                program.scalar("Glow", flame.glow.getFloat());
            } else {
                GL13.glActiveTexture(GL13.GL_TEXTURE3);
                int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                try {
                    if (glass) {
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, GLASS_SCENE.color);
                        bindGlass(program, (GlassSettings) settings, scale);
                    } else {
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, FIELD.nearest);
                        program.vec2("FieldSize", FIELD.width, FIELD.height);
                        program.integer("Field", 3);
                        bindAura(program, settings, scale);
                    }
                    quad();
                } finally {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
                }
                return;
            }
            quad();
        }
    }

    private static void bindGlass(EffectProgram program, GlassSettings glass, float scale) {
        program.integer("Scene", 3);
        program.scalar("Refraction", glass.refraction.getFloat() * scale);
        program.scalar("Frost", glass.frost.getFloat());
        program.scalar("TintStrength", glass.tint.getFloat());
        program.scalar("RimWidth", glass.rimWidth.getFloat() * scale);
        program.scalar("RimStrength", glass.rimStrength.getFloat());
    }

    private static boolean prepareDistance(Mask mask, ShaderSettings settings, float scale) {
        int reduction = Math.max(2, (mask.height + 719) / 720);
        int width = Math.max(1, (mask.width + reduction - 1) / reduction);
        int height = Math.max(1, (mask.height + reduction - 1) / reduction);
        if (!FIELD.bind(width, height)) {
            FIELD.release();
            fieldUnavailable = true;
            LogManager.getLogger("Vibe").warn("Shader ESP distance framebuffer is incomplete");
            return false;
        }
        float reach = settings instanceof GlowSettings ? ((GlowSettings) settings).radius.getFloat() : ((WaveSettings) settings).reach.getFloat();
        float limit = (reach * scale + 2) * Math.max(width / (float) mask.width, height / (float) mask.height);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glViewport(0, 0, width, height);
        distanceProgram.bind();
        distanceProgram.integer("Source", 0);
        distanceProgram.vec2("FieldSize", width, height);
        distanceProgram.integer("Limit", Math.min(52, (int) Math.ceil(limit)));
        OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, FIELD.horizontal, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, mask.texture);
        distanceProgram.integer("Vertical", 0);
        quad();
        OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, FIELD.nearest, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, FIELD.horizontal);
        distanceProgram.integer("Vertical", 1);
        quad();
        return true;
    }

    private static void bindAura(EffectProgram program, ShaderSettings settings, float scale) {
        if (settings instanceof GlowSettings) {
            GlowSettings glow = (GlowSettings) settings;
            program.integer("Waves", 0);
            program.scalar("Reach", glow.radius.getFloat() * scale);
            program.scalar("Softness", glow.softness.getFloat());
            program.scalar("Strength", glow.strength.getFloat());
        } else {
            WaveSettings waves = (WaveSettings) settings;
            program.integer("Waves", 1);
            program.scalar("Reach", waves.reach.getFloat() * scale);
            program.scalar("Spacing", waves.spacing.getFloat() * scale);
            program.scalar("Width", waves.thickness.getFloat() * scale);
            program.scalar("Travel", (float) (seconds() * waves.speed.getDouble() % waves.spacing.getDouble()) * scale);
        }
    }

    private static void quad() {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(-1, -1);
        GL11.glVertex2f(1, -1);
        GL11.glVertex2f(1, 1);
        GL11.glVertex2f(-1, 1);
        GL11.glEnd();
    }

    private static boolean preparePrograms(ShaderEffect effect) {
        try {
            if (geometryProgram == null) geometryProgram = new EffectProgram("ShaderFireMask.vert", "ShaderFireMask.frag");
        } catch (IOException failure) {
            unavailable = true;
            LogManager.getLogger("Vibe").warn("Shader ESP mask shader is unavailable", failure);
            return false;
        }
        boolean fire = effect == ShaderEffect.FIRE;
        boolean glass = effect == ShaderEffect.GLASS;
        if (glass ? glassUnavailable : fire ? fireUnavailable : fieldUnavailable) return false;
        try {
            if (fire && fireProgram == null) fireProgram = new EffectProgram("ChamsHalo.vert", "ShaderFire.frag");
            if (glass && glassProgram == null) glassProgram = new EffectProgram("ChamsHalo.vert", "ShaderGlass.frag");
            if (!fire && !glass && auraProgram == null) {
                distanceProgram = new EffectProgram("ChamsHalo.vert", "ShaderDistance.frag");
                auraProgram = new EffectProgram("ChamsHalo.vert", "ShaderAura.frag");
            }
            return true;
        } catch (IOException failure) {
            if (glass) glassUnavailable = true;
            else if (fire) fireUnavailable = true;
            else {
                fieldUnavailable = true;
                if (distanceProgram != null) distanceProgram.close();
                distanceProgram = null;
            }
            LogManager.getLogger("Vibe").warn("{} shader is unavailable", effect.label, failure);
            return false;
        }
    }

    private static double seconds() { return (System.nanoTime() - START) * 1.0e-9; }

    private static final class DistanceField {
        int framebuffer, horizontal, nearest, width, height;

        boolean bind(int w, int h) {
            if (framebuffer != 0 && width == w && height == h) {
                OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
                return true;
            }
            release();
            width = w;
            height = h;
            horizontal = allocate(w, h);
            nearest = allocate(w, h);
            framebuffer = OpenGlHelper.glGenFramebuffers();
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, horizontal, 0);
            return OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER) == OpenGlHelper.GL_FRAMEBUFFER_COMPLETE;
        }

        private int allocate(int w, int h) {
            int texture = SceneTexture.allocate(w, h, false);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            return texture;
        }

        void release() {
            if (framebuffer != 0) OpenGlHelper.glDeleteFramebuffers(framebuffer);
            if (horizontal != 0) GL11.glDeleteTextures(horizontal);
            if (nearest != 0) GL11.glDeleteTextures(nearest);
            framebuffer = horizontal = nearest = 0;
        }
    }

    private static final class Mask {
        int framebuffer, texture, depth, width, height, destination, x, y;
        ShaderSettings settings;
        boolean world, occluded;

        boolean matches(int destination, int x, int y, int width, int height, boolean world, boolean occluded) {
            return this.destination == destination && this.x == x && this.y == y && this.width == width && this.height == height
                    && this.world == world && this.occluded == occluded;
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
