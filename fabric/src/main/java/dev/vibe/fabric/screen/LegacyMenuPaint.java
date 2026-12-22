package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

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
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "menu/glass");
    static final GuiPipeline GLYPH = GuiPipeline.of(() -> pipeline("glyph", null,
            Identifier.fromNamespaceAndPath("vibe", "menu/glyph")));
    static final GuiPipeline OUTLINED_GLYPH = GuiPipeline.of(() -> pipeline("outlined_glyph", "OUTLINE",
            Identifier.fromNamespaceAndPath("vibe", "menu/glyph")));
    private static final GuiPipeline GLASS = GuiPipeline.of(() -> pipeline("glass", null));
    private static final GuiPipeline FROSTED = GuiPipeline.of(() -> pipeline("glass_frosted", "FROSTED"));
    private static final GuiPipeline HUD_LAVA = GuiPipeline.of(() -> pipeline("hud_lava", "HUD_LAVA"));
    private static final GuiPipeline HUD_GLASS = GuiPipeline.of(() -> pipeline("hud_glass", "HUD_GLASS"));
    private static final GuiPipeline REFRACTION = GuiPipeline.of(() -> pipeline("hud_refraction", null,
            Identifier.fromNamespaceAndPath("vibe", "menu/hud_refraction")));
    private static final GuiPipeline WAX = GuiPipeline.of(() -> pipeline("hud_wax", "HUD_WAX"));
    private static final GuiPipeline ARC = GuiPipeline.of(() -> pipeline("progress_arc", null,
            Identifier.fromNamespaceAndPath("vibe", "menu/progress_arc")));
    private static final GuiPipeline ARC_HALO = GuiPipeline.of(() -> pipeline("progress_arc_halo", "SOFT_HALO",
            Identifier.fromNamespaceAndPath("vibe", "menu/progress_arc")));

    private static final int GLOW_LAYERS = 5;

    public static void progressArc(GuiGraphicsExtractor g, float x, float y, float radius, float width,
                                   float fraction, boolean reverse, int color) {
        drawArc(g, ARC, x, y, radius, width, fraction, reverse, 0, color);
    }

    static void softArcGlow(GuiGraphicsExtractor g, float x, float y, float radius, float width,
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

    private static int glowLayer(int color, int layer) {
        float opacity = (GLOW_LAYERS + 1 - layer) * .045f;
        return color & 0x00ffffff | Math.round((color >>> 24) * opacity) << 24;
    }

    private static final GuiPipeline BOX = GuiPipeline.of(() -> pipeline("esp_box", null,
            Identifier.fromNamespaceAndPath("vibe", "menu/esp_box")));
    private static final GuiPipeline PHANTOM = GuiPipeline.of(() -> pipeline("phantom", null,
            Identifier.fromNamespaceAndPath("vibe", "menu/phantom")));
    private static final GuiPipeline WHEEL = GuiPipeline.of(() -> pipeline("phantom_wheel", "WHEEL",
            Identifier.fromNamespaceAndPath("vibe", "menu/phantom")));

    static void phantom(GuiGraphicsExtractor g, float x, float y, float w, float h, int color, double speed, boolean wheel) {
        float phase = (float)(((System.nanoTime() - START) * 1e-9 * speed) % (2 * Math.PI));
        float u = Math.round(phase * 256) + .25f, v = Math.floorMod(Math.round(y * 4), 1024) + .25f;
        g.pose().pushMatrix().translate(x, y).scale(w, h);
        g.blit(wheel ? WHEEL : PHANTOM, QUAD, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, color);
        g.pose().popMatrix();
    }
    private static final GuiPipeline ROTATED_BOX = GuiPipeline.of(() -> pipeline("rotated_box", "ROTATED_HUD",
            Identifier.fromNamespaceAndPath("vibe", "menu/esp_box")));
    private static final GuiPipeline GRADIENT_BOX = GuiPipeline.of(() -> pipeline("esp_gradient_box", "COLOR_STOPS",
            Identifier.fromNamespaceAndPath("vibe", "menu/esp_box")));

    private static RenderPipeline pipeline(String name, String variant) {
        return pipeline(name, variant, SHADER);
    }

    private static RenderPipeline pipeline(String name, String variant, Identifier shader) {
        var builder = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("vibe", "menu/" + name))
            .withVertexShader(shader.equals(SHADER) ? SHADER : Identifier.withDefaultNamespace("core/position_tex_color"))
            .withFragmentShader(shader)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS);
        if (variant != null) builder.withShaderDefine(variant);
        return builder.build();
    }

    private LegacyMenuPaint() { }

    static void espBox(GuiGraphicsExtractor g, float x, float y, float w, float h,
                       float radius, float thickness, float cornerFraction, int tint) {
        espBox(g, x, y, w, h, radius, thickness, cornerFraction, tint, null, false);
    }

    static void espBox(GuiGraphicsExtractor g, float x, float y, float w, float h,
                       float radius, float thickness, float cornerFraction, int tint,
                       dev.vibe.ui.render.esp.EspGradient gradient, boolean global) {
        espBox(g, x, y, w, h, radius, thickness, cornerFraction, tint, gradient, global,
                gradient == null ? BOX : GRADIENT_BOX);
    }

    public static void rotatedBox(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int tint) {
        espBox(g, x, y, w, h, radius, 0, 0, tint, null, false, ROTATED_BOX);
    }

    private static void espBox(GuiGraphicsExtractor g, float x, float y, float w, float h,
                               float radius, float thickness, float cornerFraction, int tint,
                               dev.vibe.ui.render.esp.EspGradient gradient, boolean global, GuiPipeline shape) {
        if (w <= 0 || h <= 0 || tint >>> 24 == 0) return;
        // Include padding for a centred stroke. UV integer tiles carry the shape parameters.
        int stroke = thickness <= 0 ? 0 : Math.clamp(Math.round(thickness * 4), 1, 120);
        float u = Math.clamp(Math.round(radius * 4), 0, 127) + 128 * stroke + .25f;
        float zoom = (float)Math.hypot(g.pose().m00(), g.pose().m01()) * (float)Minecraft.getInstance().getWindow().getGuiScale();
        int unit = Math.clamp(Math.round(zoom * 8), 1, 120);
        float v = Math.clamp(Math.round(cornerFraction * 100), 0, 50) + 51 * unit + .25f;
        float pad = stroke / 8f + 8f / unit;
        g.pose().pushMatrix().translate(x - pad, y - pad).scale(w + 2 * pad, h + 2 * pad);
        var texture = gradient == null ? QUAD : EspGradientStrip.texture(gradient);
        if (gradient != null) tint = EspGradientStrip.parameters(gradient, global, tint);
        g.blit(shape, texture, 0, 0, 2 * u, 2 * v, 1, 1, 1, 1, 2, 2, tint);
        g.pose().popMatrix();
    }

    static void hudGlass(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius,
                         int accent, float opacity, boolean lava, int seed) {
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
            MenuCompositor.placeHudGlass(graphics, REFRACTION, x, y, w, h,
                    32 * blur + Math.clamp(radius, 0, 31) + .25f,
                    41 * Math.clamp(Math.round(actualScale * 8), 1, 120) + refraction + .25f,
                    ClickThemeDesign.alpha(tint, Math.round(255 * Math.clamp(opacity, 0f, 1f))));
            if (!lava) return;
        }
        // Encode radius, scale and clock in the integer UV tiles. Alpha remains available for transitions.
        int frame = clock(seed);
        float u = frame % CLOCK_SIDE + CLOCK_SIDE * (Math.clamp(radius, 0, 31) % 8) + .25f;
        float v = frame / CLOCK_SIDE + CLOCK_SIDE * (Math.clamp(radius, 0, 31) / 8) + .25f;
        int color = ClickThemeDesign.alpha(accent, scale | (Math.round(Math.clamp(opacity, 0f, 1f) * 15) << 4));
        graphics.blit(inWorld ? WAX : lava ? HUD_LAVA : HUD_GLASS, QUAD, x, y, u * (2 * w), v * (2 * h), w, h, w, h, 2 * w, 2 * h, color);
    }

    static void glass(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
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
        float u = frame % CLOCK_SIDE + .25f;
        float v = frame / CLOCK_SIDE + .25f;
        if (MenuCompositor.inside()) MenuCompositor.placeGlass(graphics, FROSTED, x, y, w, h, u, v, color);
        else graphics.blit(GLASS, QUAD, x, y, u * (2 * w), v * (2 * h), w, h, w, h, 2 * w, 2 * h, color);
        if (rect != null) MenuCompositor.endWindow(graphics);
    }
}
