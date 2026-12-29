package dev.vibe.fabric.screen;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.vibe.fabric.render.ShaderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

public final class LegacyMenuPaint {
    public static void shulker(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        hudGlass(g, x, y, width, height, 8, MenuBackdrops.lavaAccent(), 1, true, 263);
        Glass.roundOutline(g, x, y, width, height, 8, 1, 0x80e0d9ff);
        for (int i = 0; i < 27; i++)
            Glass.round(g, x + 5 + i % 9 * 18, y + 5 + i / 9 * 18, 17, 17, 4, 0x540f0d26);
    }

    private static final long START = System.nanoTime();
    // Two 12-bit tiles hold millisecond time. The fractional UVs remain exactly
    // representable even when the upper bits also carry the HUD corner radius.
    private static final int CLOCK_SIDE = 4096;
    private static int clock(int seed) {
        long offset = 137L * seed * 1000 / 60;
        return Math.floorMod((System.nanoTime() - START) / 1_000_000L + offset, CLOCK_SIDE * CLOCK_SIDE);
    }

    private static final Identifier QUAD = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final String GLASS_SHADER = "menu/glass", GLYPH_SHADER = "menu/glyph", ARC_SHADER = "menu/progress_arc",
            PHANTOM_SHADER = "menu/phantom", ROUNDED_SHADER = "menu/rounded";
    public static final GuiPipeline GLYPH = ShaderManager.fragment("menu/glyph", GLYPH_SHADER);
    public static final GuiPipeline OUTLINED_GLYPH = ShaderManager.fragment("menu/outlined_glyph", GLYPH_SHADER, "OUTLINE");
    private static final GuiPipeline GLASS = ShaderManager.program("menu/glass", GLASS_SHADER, GLASS_SHADER);
    private static final GuiPipeline FROSTED = ShaderManager.program("menu/glass_frosted", GLASS_SHADER, GLASS_SHADER, "FROSTED");
    private static final GuiPipeline HUD_LAVA = ShaderManager.program("menu/hud_lava", GLASS_SHADER, GLASS_SHADER, "HUD_LAVA");
    private static final GuiPipeline HUD_GLASS = ShaderManager.program("menu/hud_glass", GLASS_SHADER, GLASS_SHADER, "HUD_GLASS");
    private static final GuiPipeline WAX = ShaderManager.program("menu/hud_wax", GLASS_SHADER, GLASS_SHADER, "HUD_WAX");
    private static final GuiPipeline REFRACTION = ShaderManager.program("menu/hud_refraction", GLASS_SHADER, "menu/hud_refraction");
    private static final GuiPipeline LAVA_ROWS = ShaderManager.program("menu/hud_lava_rows", GLASS_SHADER, GLASS_SHADER, "HUD_LAVA", "SILHOUETTE");
    private static final GuiPipeline GLASS_ROWS = ShaderManager.program("menu/hud_glass_rows", GLASS_SHADER, GLASS_SHADER, "HUD_GLASS", "SILHOUETTE");
    private static final GuiPipeline WAX_ROWS = ShaderManager.program("menu/hud_wax_rows", GLASS_SHADER, GLASS_SHADER, "HUD_WAX", "SILHOUETTE");
    private static final GuiPipeline REFRACTION_ROWS = ShaderManager.program("menu/hud_refraction_rows", GLASS_SHADER, "menu/hud_refraction", "SILHOUETTE");
    private static final GuiPipeline DAY_NIGHT = ShaderManager.fragment("menu/day_night", "menu/day_night");
    private static final GuiPipeline ARC = ShaderManager.fragment("menu/progress_arc", ARC_SHADER);
    private static final GuiPipeline ARC_HALO = ShaderManager.fragment("menu/progress_arc_halo", ARC_SHADER, "SOFT_HALO");
    private static final GuiPipeline PHANTOM = ShaderManager.fragment("menu/phantom", PHANTOM_SHADER);
    private static final GuiPipeline WORLD_LAMP = ShaderManager.fragment("menu/world_lamp", "menu/world_lamp");
    private static final GuiPipeline PARTICLE = ShaderManager.fragment("menu/particle", "menu/particle");
    private static final GuiPipeline WHEEL = ShaderManager.fragment("menu/phantom_wheel", PHANTOM_SHADER, "WHEEL");
    private static final GuiPipeline ROUNDED = ShaderManager.program("menu/rounded", ROUNDED_SHADER, ROUNDED_SHADER);
    private static final GuiPipeline ROWS = ShaderManager.program("menu/rows", GLASS_SHADER, "menu/rows", "SILHOUETTE");
    private static final GuiPipeline ROWS_OUTLINE = ShaderManager.program("menu/rows_outline", GLASS_SHADER, "menu/rows", "SILHOUETTE", "OUTLINE");
    private static final GuiPipeline ROUNDED_STOPS = ShaderManager.program("menu/rounded_stops", ROUNDED_SHADER, ROUNDED_SHADER, "COLOR_STOPS");

    private static final int GLOW_LAYERS = 5;

    public static void progressArc(GuiGraphicsExtractor g, float x, float y, float radius, float width,
                                   float fraction, boolean reverse, int color) {
        drawArc(g, ARC, x, y, radius, width, fraction, reverse, 0, color);
    }

    public static void softArcGlow(GuiGraphicsExtractor g, float x, float y, float radius, float width,
                            float fraction, float spread, int color) {
        drawArc(g, ARC_HALO, x, y, radius, width, fraction, false, Math.clamp(Math.round(spread * 4), 1, 24), color);
    }

    private static void drawArc(GuiGraphicsExtractor g, GuiPipeline pipeline, float x, float y, float radius,
                                float width, float fraction, boolean reverse, int spread, int color) {
        if (fraction <= 0 || color >>> 24 == 0) return;
        int ringRadius = Math.max(1, Math.round(radius));
        float scale = radius / ringRadius;
        int stroke = Math.round(width * 16 / scale);
        float outer = (ringRadius + stroke / 32f + spread / 4f + 1) * scale;
        // The integer UV tiles carry sweep and stroke, leaving the fractional UVs for the quad.
        float u = Math.round(fraction * 1024) + (reverse ? 2048 : 0) + spread * 4096 + .25f;
        float v = stroke + 512 * ringRadius + .25f;
        g.pose().pushMatrix().translate(x - outer, y - outer).scale(2 * outer);
        g.blit(pipeline, QUAD, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, color);
        g.pose().popMatrix();
    }

    public static void progressArcGlow(GuiGraphicsExtractor g, float x, float y, float radius, float width,
                                       float fraction, boolean reverse, float glowRadius, int glowColor) {
        if (glowRadius <= 0 || fraction <= 0 || glowColor >>> 24 == 0) return;
        for (int layer = GLOW_LAYERS; layer > 0; layer--) {
            float spread = glowRadius * layer / GLOW_LAYERS;
            progressArc(g, x, y, radius, width + 2 * spread, fraction, reverse, glowLayer(glowColor, layer));
        }
    }

    public static void progressBar(GuiGraphicsExtractor g, float x, float y, int length, float width,
                                   float fraction, boolean reverse, int track, int color, float glowRadius, int glowColor) {
        float left = x - length * .5f;
        espBox(g, left, y, length, width, width / 2, 0, 0, track);
        float fill = length * fraction;
        if (fill <= 0) return;
        float start = reverse ? left + length - fill : left;
        if (glowRadius > 0 && glowColor >>> 24 != 0) {
            for (int layer = GLOW_LAYERS; layer > 0; layer--) {
                float spread = glowRadius * layer / GLOW_LAYERS;
                espBox(g, start - spread, y - spread, fill + 2 * spread, width + 2 * spread,
                        width / 2 + spread, 0, 0, glowLayer(glowColor, layer));
            }
        }
        espBox(g, start, y, fill, width, width / 2, 0, 0, color);
    }

    /** The light mode icon. 0 is the moon, 1 the sun, and everything between is one moving shape. */
    public static void dayNight(GuiGraphicsExtractor g, float x, float y, float radius, float progress, int color) {
        float u = Math.round(progress * 1024) + .25f, size = radius * 2.6f;
        g.pose().pushMatrix().translate(x - size / 2, y - size / 2).scale(size);
        g.blit(DAY_NIGHT, QUAD, 0, 0, 2 * u, .5f, 1, 1, 1, 1, 2, 2, color);
        g.pose().popMatrix();
    }

    private static int glowLayer(int color, int layer) {
        float opacity = (GLOW_LAYERS + 1 - layer) * .045f;
        return color & 0x00ffffff | Math.round((color >>> 24) * opacity) << 24;
    }

    public static void phantom(GuiGraphicsExtractor g, float x, float y, float w, float h, int color, double speed, boolean wheel) {
        float phase = (float)(((System.nanoTime() - START) * 1e-9 * speed) % (2 * Math.PI));
        float u = Math.round(phase * 256) + .25f, v = Math.floorMod(Math.round(y * 4), 1024) + .25f;
        g.pose().pushMatrix().translate(x, y).scale(w, h);
        g.blit(wheel ? WHEEL : PHANTOM, QUAD, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, color);
        g.pose().popMatrix();
    }

    private static final java.util.List<String> PARTICLES = java.util.List.of("Stars", "Balls", "Hearts", "Cross", "Snowflake");

    /** One ambient particle with its glow. The integer UV tiles carry the shape, rotation and age. */
    public static void particle(GuiGraphicsExtractor g, String shape, float x, float y, float radius, float turn, float age, int color) {
        float reach = radius * 2;
        float u = Math.floorMod(Math.round(turn * 512), 512) + 512 * Math.max(0, PARTICLES.indexOf(shape)) + .25f;
        float v = Math.floorMod(Math.round(age * 32), 2048) + .25f;
        g.pose().pushMatrix().translate(x - reach, y - reach).scale(2 * reach);
        g.blit(PARTICLE, QUAD, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, color);
        g.pose().popMatrix();
    }

    /** A glass ball with rising wax. The seconds repeat after 64. */
    static void worldLamp(GuiGraphicsExtractor g, float x, float y, float radius, float level, float seconds, int color) {
        float reach = radius * 1.6f;
        float u = Math.round(Math.clamp(level, 0f, 1f) * 1024) + .25f, v = Math.floorMod(Math.round(seconds * 32), 2048) + .25f;
        g.pose().pushMatrix().translate(x - reach, y - reach).scale(2 * reach);
        g.blit(WORLD_LAMP, QUAD, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, color);
        g.pose().popMatrix();
    }

    private LegacyMenuPaint() { }

    public static void espBox(GuiGraphicsExtractor g, float x, float y, float w, float h,
                       float radius, float thickness, float cornerFraction, int tint) {
        espBox(g, x, y, w, h, radius, thickness, cornerFraction, tint, null, false);
    }

    public static void espBox(GuiGraphicsExtractor g, float x, float y, float w, float h,
                       float radius, float thickness, float cornerFraction, int tint,
                       dev.vibe.ui.render.esp.EspGradient gradient, boolean global) {
        rounded(g, x, y, w, h, radius, thickness, cornerFraction, tint, tint, gradient, global);
    }

    public static void rotatedBox(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int tint) {
        rounded(g, x, y, w, h, radius, 0, 0, tint, tint, null, false);
    }

    /** Blend two colours from left to right. */
    public static void roundedGradient(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int left, int right) {
        rounded(g, x, y, w, h, radius, 0, 0, left, right, null, false);
    }

    public static void outlineGradient(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, float thickness, int left, int right) {
        rounded(g, x, y, w, h, radius, thickness, 0, left, right, null, false);
    }

    /** One stepped panel for HudArrayList. Colours fade between the quad's four corners. */
    public static void rows(GuiGraphicsExtractor g, int w, int h, float radius, TextureHandle rows,
                     int topLeft, int bottomLeft, int bottomRight, int topRight) {
        if (w <= 0 || h <= 0) return;
        float zoom = (float)Math.hypot(g.pose().m00(), g.pose().m01()) * (float)Minecraft.getInstance().getWindow().getGuiScale();
        var quad = Minecraft.getInstance().getTextureManager().getTexture(QUAD);
        g.pose().pushMatrix().scale(w, h);
        gradientQuad(g, ROWS, TextureSetup.doubleTexture(quad.textureView(), quad.sampler(), rows.textureView(), rows.sampler()),
                Math.round(radius * zoom * 64) + .25f, .25f, Math.round(radius * zoom * 64) + .75f, .75f, topLeft, bottomLeft, bottomRight, topRight);
        g.pose().popMatrix();
    }

    /** Antialiased line around the panel of {@link #rows}. The row colours blend into each other. */
    public static void rowsOutline(GuiGraphicsExtractor g, int w, int h, float radius, TextureHandle rows, boolean rectangle,
                            float stroke, float glow, float glowStrength, int[] colors) {
        if (w <= 0 || h <= 0) return;
        float zoom = (float)Math.hypot(g.pose().m00(), g.pose().m01()) * (float)Minecraft.getInstance().getWindow().getGuiScale();
        var quad = Minecraft.getInstance().getTextureManager().getTexture(QUAD);
        var textures = TextureSetup.doubleTexture(quad.textureView(), quad.sampler(), rows.textureView(), rows.sampler());
        // Integer UV tiles carry the parameters, as in rounded.vsh. Lengths are in screen pixels.
        int tileU = Math.clamp(Math.round(radius * zoom * 8), 0, 511) + 512 * Math.clamp(Math.round(glowStrength * 20), 0, 31)
                + (rectangle ? 16384 : 0);
        int tileV = Math.clamp(Math.round(stroke * zoom * 8), 1, 255) + 256 * Math.clamp(Math.round(glow * zoom / 2), 0, 127);
        float pad = stroke / 2 + glow / 2 + 1, left = unit(-pad, w, false), right = unit(w + pad, w, true);
        int count = colors.length;
        float top = unit(-pad, h, false);
        // Each strip runs from the middle of one row to the middle of the next.
        for (int i = 0; i <= count; i++) {
            float bottom = i == count ? unit(h + pad, h, true) : unit(h * (i + .5f) / count, h, true);
            int above = colors[Math.max(0, i - 1)], below = colors[Math.min(count - 1, i)];
            g.pose().pushMatrix().translate(w * (left * 4 - 1.5f), h * (top * 4 - 1.5f)).scale(w * (right - left) * 4, h * (bottom - top) * 4);
            gradientQuad(g, ROWS_OUTLINE, textures, tileU + left, tileV + top, tileU + right, tileV + bottom, above, below, below, above);
            g.pose().popMatrix();
            top = bottom;
        }
    }

    // Steps of 1/256 stay exact next to a large tile number, so the line does not shift.
    private static float unit(float position, float size, boolean up) {
        float value = (position / size + 1.5f) * 64;
        return Math.clamp((float)(up ? Math.ceil(value) : Math.floor(value)), 1, 255) / 256f;
    }

    private static void gradientQuad(GuiGraphicsExtractor g, GuiPipeline pipeline, TextureSetup textures, float u, float v, float u1, float v1,
                                     int topLeft, int bottomLeft, int bottomRight, int topRight) {
        var pose = new Matrix3x2f(g.pose());
        var scissor = g.scissorStack.peek();
        var bounds = new ScreenRectangle(0, 0, 1, 1).transformMaxBounds(pose);
        g.guiRenderState.addGuiElement(new GradientQuad(pipeline, textures, pose, u, v, u1, v1, topLeft, bottomLeft, bottomRight, topRight,
                scissor, scissor == null ? bounds : scissor.intersection(bounds)));
    }

    private static void rounded(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                float radius, float thickness, float cornerFraction, int left, int right,
                                dev.vibe.ui.render.esp.EspGradient gradient, boolean global) {
        if (w <= 0 || h <= 0 || (left | right) >>> 24 == 0) return;
        // Pad for a centred stroke and one pixel of antialiasing. rounded.vsh unpacks the integer UV tiles.
        int stroke = thickness <= 0 ? 0 : Math.clamp(Math.round(thickness * 4), 1, 1023);
        float zoom = (float)Math.hypot(g.pose().m00(), g.pose().m01()) * (float)Minecraft.getInstance().getWindow().getGuiScale();
        int unit = Math.clamp(Math.round(zoom * 64), 1, 4095);
        float u = Math.clamp(Math.round(radius * 4), 0, 1023) + 1024 * stroke + .25f;
        float v = Math.clamp(Math.round(cornerFraction * 100), 0, 50) + 51 * unit + .25f;
        float pad = stroke / 8f + 64f / unit;
        g.pose().pushMatrix().translate(x - pad, y - pad).scale(w + 2 * pad, h + 2 * pad);
        if (gradient != null) g.blit(ROUNDED_STOPS, EspGradientStrip.texture(gradient), 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2,
                EspGradientStrip.parameters(gradient, global, left));
        else if (left == right) g.blit(ROUNDED, QUAD, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, left);
        else {
            var texture = Minecraft.getInstance().getTextureManager().getTexture(QUAD);
            gradientQuad(g, ROUNDED, TextureSetup.singleTexture(texture.textureView(), texture.sampler()), u, v, u + .5f, v + .5f, left, left, right, right);
        }
        g.pose().popMatrix();
    }

    /** Minecraft's blit has one colour per quad, so a gradient needs its own vertices. */
    private record GradientQuad(GuiPipeline pipeline, TextureSetup textureSetup, Matrix3x2f pose, float u, float v, float u1, float v1,
                                int topLeft, int bottomLeft, int bottomRight, int topRight,
                                ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
        @Override public void buildVertices(VertexConsumer out) {
            out.addVertexWith2DPose(pose, 0, 0).setUv(u, v).setColor(topLeft);
            out.addVertexWith2DPose(pose, 0, 1).setUv(u, v1).setColor(bottomLeft);
            out.addVertexWith2DPose(pose, 1, 1).setUv(u1, v1).setColor(bottomRight);
            out.addVertexWith2DPose(pose, 1, 0).setUv(u1, v).setColor(topRight);
        }
    }

    public static void hudGlass(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius,
                         int accent, float opacity, boolean lava, int seed) {
        hudGlass(graphics, x, y, w, h, radius, accent, opacity, lava, seed, null);
    }

    /** With row shapes, the pane follows their stepped silhouette. */
    public static void hudGlass(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius,
                         int accent, float opacity, boolean lava, int seed, TextureHandle rows) {
        if (w <= 1 || h <= 1 || opacity <= 0) return;
        float zoom = (float)Math.hypot(graphics.pose().m00(), graphics.pose().m01());
        var client = Minecraft.getInstance();
        float actualScale = zoom * (float)client.getWindow().getGuiScale();
        int scale = Math.clamp(Math.round(actualScale), 1, 15);
        boolean inWorld = client.level != null;
        if (inWorld) {
            var settings = dev.vibe.fabric.VibeFabric.MODULES.client;
            int blur = settings.glassBlur.on() ? (int)Math.round(settings.glassBlurStrength.decimal() * 4) : 0;
            int refraction = (int)Math.round(settings.glassRefraction.decimal() * 4);
            int tint = settings.glassTint.argb();
            if (lava) {
                accent = MenuBackdrops.lavaAccent();
                tint = ClickThemeDesign.mix(Glass.Theme.LAVALAMP.canvas, tint, .12f);
            }
            opacity *= (float)settings.glassOpacity.decimal();
            // A whole UV tile carries the blur, refraction, radius and scale. The fractional
            // part covers the central half of the tile to keep edges stable when clipped.
            MenuCompositor.placeHudGlass(graphics, rows == null ? REFRACTION : REFRACTION_ROWS, x, y, w, h,
                    32 * blur + Math.clamp(radius, 0, 31) + .25f,
                    41 * Math.clamp(Math.round(actualScale * 8), 1, 120) + refraction + .25f,
                    ClickThemeDesign.alpha(tint, Math.round(255 * Math.clamp(opacity, 0f, 1f))), rows);
            if (!lava) return;
        }
        // Encode radius, scale and clock in the integer UV tiles. Alpha remains available for transitions.
        int frame = clock(seed);
        float u = frame % CLOCK_SIDE + CLOCK_SIDE * (Math.clamp(radius, 0, 31) % 8) + .25f;
        float v = frame / CLOCK_SIDE + CLOCK_SIDE * (Math.clamp(radius, 0, 31) / 8) + .25f;
        int color = ClickThemeDesign.alpha(accent, scale | (Math.round(Math.clamp(opacity, 0f, 1f) * 15) << 4));
        var pipeline = rows == null ? inWorld ? WAX : lava ? HUD_LAVA : HUD_GLASS
                : inWorld ? WAX_ROWS : lava ? LAVA_ROWS : GLASS_ROWS;
        var quad = client.getTextureManager().getTexture(QUAD);
        MenuCompositor.glassQuad(graphics, pipeline, quad.textureView(), quad.sampler(), rows, x, y, w, h, u, v, color);
    }

    public static void glass(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                      int accent, boolean window, float emphasis) {
        if (w <= 1 || h <= 1) return;
        var rect = window ? MenuCompositor.beginWindow(graphics, x, y, w, h) : null;
        if (rect != null) {
            x = rect.x();
            y = rect.y();
            w = rect.width();
            h = rect.height();
        }
        int scale = Math.clamp((int)Minecraft.getInstance().getWindow().getGuiScale(), 1, 15);
        int state = scale | (window ? 16 : 0) | (Math.round(Math.clamp(emphasis, 0f, 1f) * 7) << 5);
        int color = (state << 24) | (accent & 0x00ffffff);
        // GUI pipelines have no per-widget uniforms. Keep each quad's local UVs
        // in the middle half of a tile, and carry the wall clock in its tile indices.
        // Minecraft's GameTime uniform stops at the title screen and in paused worlds.
        int frame = clock(0);
        // The bits above the clock carry the light mode, like the corner radius of the HUD variants.
        int light = Math.round(MenuMode.amount() * 63);
        float u = frame % CLOCK_SIDE + CLOCK_SIDE * (light & 7) + .25f;
        float v = frame / CLOCK_SIDE + CLOCK_SIDE * (light >> 3) + .25f;
        if (MenuCompositor.inside()) MenuCompositor.placeGlass(graphics, FROSTED, x, y, w, h, u, v, color);
        else graphics.blit(GLASS, QUAD, x, y, u * (2 * w), v * (2 * h), w, h, w, h, 2 * w, 2 * h, color);
        if (rect != null) MenuCompositor.endWindow(graphics);
    }
}
