package dev.vibe.fabric.screen;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.core.startup.GhostFrames;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import dev.vibe.ui.menu.FabricMenuThemes;
import dev.vibe.ui.menu.MenuPalette;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

/**
 * Legacy's lava lamp loading screen in place of the Mojang one. It runs before any resource pack is loaded,
 * so its shader, artwork and text come straight from the jar.
 */
public final class StartupScreen {
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Startup", UniformType.UNIFORM_BUFFER).build();
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "startup/loading");
    private static final Identifier TRIANGLE = Identifier.withDefaultNamespace("core/screentriangle");
    private static final RenderPipeline PIPELINE = RenderPipeline.builder().withLocation(SHADER).withVertexShader(TRIANGLE)
            .withFragmentShader(SHADER).withColorTargetState(ColorTargetState.DEFAULT).withBindGroupLayout(PARAMS)
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    private static final String DIGITS = "0123456789%";
    private static final int UNIFORM_BYTES = 16 * (8 + 3 * StartupDrips.COUNT);

    private static PipelineCache cache;
    private static TextureTarget scene;
    private static Art ghost, title, digits;
    private static float artScale;
    private static StartupDrips drips;
    private static long started;
    private static boolean failed;
    private static int frames;

    private StartupScreen() { }

    private record Art(TextureResources texture, int width, int height) {
        void close() { texture.close(); }
    }

    public static boolean available() { return !failed; }
    public static int frames() { return frames; }

    /** Draws the whole window. False means the original loading screen has to be drawn instead. */
    public static boolean draw(GuiGraphicsExtractor graphics, float progress, float opacity) {
        if (failed) return false;
        var client = Minecraft.getInstance();
        int width = client.getWindow().getWidth(), height = client.getWindow().getHeight();
        if (width < 1 || height < 1) return true;
        try {
            if (started == 0) started = System.nanoTime();
            float time = (System.nanoTime() - started) / 1e9f;
            float intro = Math.clamp(time / .6f, 0, 1);
            intro = 1 - (1 - intro) * (1 - intro) * (1 - intro);
            float scale = Math.clamp(Math.min(width / 960f, height / 600f), 1, 4);
            float w = width / scale, h = height / scale;
            boolean compact = h < 360 || w < 480;
            float margin = compact ? 16 : 40, padding = compact ? 20 : 48;
            float cardWidth = Math.min(640, w - margin * 2), cardHeight = Math.min(compact ? 208 : 330, h - margin * 2);
            float left = snap((w - cardWidth) / 2, scale), top = snap((h - cardHeight) / 2 + (1 - intro) * 14, scale);
            float barX = left + padding, barWidth = cardWidth - padding * 2;
            float barY = snap(top + cardHeight - (compact ? 60 : 92), scale), barHeight = 9;
            float floor = top + cardHeight - 6 - barY, pool = top + cardHeight * .90f - barY;

            render(width, height, scale, time, intro, progress, left, top, cardWidth, cardHeight,
                    barX, barY, barWidth, barHeight, floor, pool);
            float icon = compact ? 52 : 96;
            if (ghost == null || artScale != scale) load(scale, icon, compact ? 32 : 48);

            int alpha = Math.round(255 * Math.clamp(opacity, 0, 1)), shown = Math.round(alpha * intro);
            if (alpha == 0) return true;
            graphics.pose().pushMatrix().scale(1f / (float)client.getWindow().getGuiScale());
            try {
                blit(graphics, scene.getColorTextureView(), 0, 0, width, height, 0, 1, 1, 0, alpha << 24 | 0xffffff);
                int white = shown << 24 | 0xffffff;
                float artTop = top + (compact ? 26 : 50) + (float)Math.sin(time * 1.9) * (compact ? 1.5f : 3);
                int frame = GhostFrames.frame(Math.round(time * 1000), 12);
                float u = frame % GhostFrames.COLUMNS / (float)GhostFrames.COLUMNS, v = frame / GhostFrames.COLUMNS / (float)GhostFrames.COLUMNS;
                blit(graphics, ghost.texture.textureView(), px(barX, scale), px(artTop, scale), px(icon, scale), px(icon, scale),
                        u, u + 1f / GhostFrames.COLUMNS, v, v + 1f / GhostFrames.COLUMNS, white);
                float titleX = barX + icon + (compact ? 12 : 20), titleMiddle = top + (compact ? 26 : 50) + icon / 2;
                blit(graphics, title.texture.textureView(), px(titleX, scale), px(titleMiddle, scale) - title.height / 2,
                        title.width, title.height, 0, 1, 0, 1, white);
                String percent = Math.round(progress * 100) + "%";
                int cell = digits.width / DIGITS.length(), x = px(barX + barWidth, scale) - cell * percent.length();
                for (int i = 0; i < percent.length(); i++, x += cell) {
                    int index = DIGITS.indexOf(percent.charAt(i));
                    blit(graphics, digits.texture.textureView(), x, px(barY - 9, scale) - digits.height, cell, digits.height,
                            index / (float)DIGITS.length(), (index + 1) / (float)DIGITS.length(), 0, 1, white);
                }
            } finally { graphics.pose().popMatrix(); }
            frames++;
            return true;
        } catch (IOException | RuntimeException error) {
            VibeFabric.LOGGER.warn("Could not draw the Vibe loading screen", error);
            failed = true;
            close();
            return false;
        }
    }

    private static int px(float units, float scale) { return Math.round(units * scale); }
    private static float snap(float value, float scale) { return Math.round(value * scale) / scale; }

    private static void blit(GuiGraphicsExtractor graphics, GpuTextureView texture, int x, int y, int w, int h,
                             float u0, float u1, float v0, float v1, int color) {
        ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, texture,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x, y, x + w, y + h, u0, u1, v0, v1, color);
    }

    private static MenuPalette palette() {
        var theme = FabricMenuThemes.active();
        var palette = theme == null ? MenuPalette.custom("", MenuBackdrops.accent(), -1, "Solid", 1) : theme.palette();
        return palette.sample(System.currentTimeMillis());
    }

    private static void render(int width, int height, float scale, float time, float intro, float progress,
                               float left, float top, float cardWidth, float cardHeight, float barX, float barY,
                               float barWidth, float barHeight, float floor, float pool) throws IOException {
        if (cache == null) cache = new PipelineCache(RenderSystem.getPipelineBuilder(), sources());
        if (scene == null || scene.width != width || scene.height != height) {
            if (scene != null) scene.destroyBuffers();
            scene = new TextureTarget("Vibe loading screen", width, height, GpuFormat.RGBA8_UNORM, null);
        }
        if (drips == null) drips = new StartupDrips();
        drips.sample(time, barWidth, barHeight, 0, barWidth * progress, floor);
        var palette = palette();
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        try (var stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, UNIFORM_BYTES)
                    .putVec4(width, height, time, scale)
                    .putVec4(left, top, cardWidth, cardHeight)
                    .putVec4(barX, barY, barWidth, barHeight)
                    .putVec4(progress, intro, floor, pool);
            for (int color : new int[] {palette.accent, palette.lava, palette.light, palette.background})
                data.putVec4((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1);
            for (float[] values : new float[][] {drips.drops, drips.forms, drips.necks})
                for (int i = 0; i < values.length; i += 4) data.putVec4(values[i], values[i + 1], values[i + 2], values[i + 3]);
            var uniform = encoder.transientMemory().uploadGpu(data.get(),
                    device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
            try (var pass = encoder.createRenderPass(() -> "Vibe loading screen", RenderPassLayouts.COLOR_ONLY,
                    scene.getColorTextureView(), new GpuTextureView[0])) {
                var pipeline = cache.get(PIPELINE, pass.activeSubpass());
                if (pipeline == null) throw new IllegalStateException("The loading shader failed to compile.");
                pass.setPipeline(pipeline);
                pass.setUniform("Startup", uniform);
                pass.draw(3, 1, 0, 0);
            }
        }
    }

    private static ShaderSource sources() throws IOException {
        String fragment = text("/assets/vibe/shaders/startup/loading.fsh");
        // Shader includes are only listed once resource packs exist, so the one this shader needs is pasted in.
        String vertex = text("/assets/minecraft/shaders/core/screentriangle.vsh").replace(
                "#include <minecraft:fullscreen_triangle.glsl>", text("/assets/minecraft/shaders/include/fullscreen_triangle.glsl"));
        return new ShaderSource() {
            @Override public String getShader(Identifier id, ShaderType type) {
                return id.equals(SHADER) ? fragment : id.equals(TRIANGLE) ? vertex : null;
            }
            @Override public CachedIncludeSource getInclude(Identifier id) { return null; }
            @Override public void close() { }
        };
    }

    private static InputStream open(String path) throws IOException {
        InputStream stream = StartupScreen.class.getResourceAsStream(path);
        if (stream == null) stream = Minecraft.class.getResourceAsStream(path);
        if (stream == null) throw new IOException("Missing " + path);
        return stream;
    }

    private static String text(String path) throws IOException {
        try (var stream = open(path)) { return new String(stream.readAllBytes(), StandardCharsets.UTF_8); }
    }

    private static void load(float scale, float icon, int titleSize) throws IOException {
        closeArt();
        artScale = scale;
        BufferedImage sheet;
        try (var stream = open("/assets/vibe/branding/ghost-animation.png")) { sheet = ImageIO.read(stream); }
        // Halve the artwork until it is close to its final size. A single step would skip pixels and shimmer.
        while (sheet.getWidth() / GhostFrames.COLUMNS >= 2 * icon * scale) sheet = resize(sheet);
        ghost = upload("ghost", sheet);

        Font bold = new Font("Segoe UI", Font.BOLD, 1);
        var context = new FontRenderContext(null, true, true);
        Font titleFont = bold.deriveFont(titleSize * scale);
        var bounds = titleFont.getStringBounds("Vibe", context);
        var metrics = titleFont.getLineMetrics("Vibe", context);
        var image = new BufferedImage((int)Math.ceil(bounds.getWidth()) + 8, (int)Math.ceil(metrics.getHeight()) + 4, BufferedImage.TYPE_INT_ARGB);
        write(image, titleFont, "Vibe", 2, 2 + metrics.getAscent());
        title = upload("title", image);

        Font digitFont = bold.deriveFont(Font.PLAIN, 15 * scale);
        var digitMetrics = digitFont.getLineMetrics(DIGITS, context);
        int cell = 0;
        for (char digit : DIGITS.substring(0, 10).toCharArray())
            cell = Math.max(cell, (int)Math.ceil(digitFont.getStringBounds(String.valueOf(digit), context).getWidth()));
        int percent = (int)Math.ceil(digitFont.getStringBounds("%", context).getWidth());
        // The percent sign is wider than a digit, so it is narrowed to share the same cells.
        image = new BufferedImage(cell * DIGITS.length(), (int)Math.ceil(digitMetrics.getHeight()), BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 10; i++) write(image, digitFont, DIGITS.substring(i, i + 1), i * cell, digitMetrics.getAscent());
        write(image, digitFont.deriveFont(java.awt.geom.AffineTransform.getScaleInstance(Math.min(1, cell / (double)percent),
                Math.min(1, Math.sqrt(cell / (double)percent)))), "%", 10 * cell, digitMetrics.getAscent());
        digits = upload("digits", image);
    }

    private static void write(BufferedImage image, Font font, String value, float x, float baseline) {
        var graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setFont(font);
        graphics.setColor(Color.WHITE);
        graphics.drawString(value, x, baseline);
        graphics.dispose();
    }

    private static BufferedImage resize(BufferedImage source) {
        var result = new BufferedImage(source.getWidth() / 2, source.getHeight() / 2, BufferedImage.TYPE_INT_ARGB_PRE);
        var graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, result.getWidth(), result.getHeight(), null);
        graphics.dispose();
        return result;
    }

    private static Art upload(String name, BufferedImage image) {
        int width = image.getWidth(), height = image.getHeight();
        try (var pixels = new NativeImage(width, height, false)) {
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int color = image.getRGB(x, y);
                // White text keeps its colour in transparent pixels, so filtering does not darken the edges.
                pixels.setPixel(x, y, name.equals("ghost") ? color : color | 0xffffff);
            }
            return new Art(TextureResources.from2dImage(() -> "Vibe loading " + name, pixels), width, height);
        }
    }

    private static void closeArt() {
        for (Art art : new Art[] {ghost, title, digits}) if (art != null) art.close();
        ghost = title = digits = null;
    }

    /** Frees everything after the overlay is gone. Reloading the resource packs starts it again. */
    public static void close() {
        closeArt();
        if (scene != null) scene.destroyBuffers();
        if (cache != null) cache.close();
        scene = null;
        cache = null;
        drips = null;
        started = 0;
    }
}
