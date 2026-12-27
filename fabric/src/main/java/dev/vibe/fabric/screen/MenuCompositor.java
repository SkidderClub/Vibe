package dev.vibe.fabric.screen;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/** Legacy's unblurred scene, frosted glass window, and premultiplied content layer. */
public final class MenuCompositor {
    private static final long DURATION = 220_000_000L;
    private static final long RESIZE_DURATION = 160_000_000L;
    public static final Identifier WINDOW_MARK = id("menu/window_boundary");
    public static final Identifier CONTENT_MARK = id("menu/content_boundary");
    public static final Identifier THUMBNAIL_MARK = id("menu/thumbnail_start");
    public static final Identifier THUMBNAIL_END_MARK = id("menu/thumbnail_end");
    private static final GuiPipeline THUMBNAIL_MARKER = marker(THUMBNAIL_MARK);
    private static final GuiPipeline THUMBNAIL_END_MARKER = marker(THUMBNAIL_END_MARK);
    private static final GuiPipeline WINDOW_MARKER = marker(WINDOW_MARK);
    private static final GuiPipeline CONTENT_MARKER = marker(CONTENT_MARK);
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder()
            .withUniform("MenuParams", UniformType.UNIFORM_BUFFER).build();
    private static final RenderPipeline FROST = pass("menu/frost", BindGroupLayouts.SAMPLER0, ColorTargetState.DEFAULT);
    private static final RenderPipeline CANVAS = pass("menu/hud_canvas", BindGroupLayouts.SAMPLER0, ColorTargetState.DEFAULT);
    private static final RenderPipeline THUMBNAIL = pass("menu/thumbnail", BindGroupLayouts.SAMPLER0, ColorTargetState.DEFAULT);
    private static final RenderPipeline COMPOSITE = pass("menu/composite", BindGroupLayouts.SAMPLER0_SAMPLER1,
            new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA));
    private static final Vector4f TRANSPARENT = new Vector4f(0, 0, 0, 0);
    private static final Vector4f CANVAS_COLOR = new Vector4f(.04f, .075f, .115f, 1);

    private static TextureTarget frostX, frostY, controls, previous, hudScene;
    private static TextureTarget hudBackdrop;
    private static Rectangle hudCanvas;
    private static TextureTarget thumbnailLayer;
    private static Thumbnail thumbnail;
    private static Rectangle thumbnailArea;
    private static boolean hudRequested, hudCaptured;
    private static Screen frameScreen, previousScreen;
    private static Rectangle frameWindow, previousWindow, from;
    private static long started;
    private static float incoming, outgoing;
    private static int guiScale;
    private static boolean capturePrevious, rendered;

    private MenuCompositor() { }

    record Rectangle(int x, int y, int width, int height) {
        Rectangle mix(Rectangle target, float t) {
            return new Rectangle(lerp(x, target.x, t), lerp(y, target.y, t),
                    lerp(width, target.width, t), lerp(height, target.height, t));
        }

        private static int lerp(int a, int b, float t) { return Math.round(a + (b - a) * t); }
    }

    static boolean supports(Screen screen) {
        return screen instanceof VibeHome || screen instanceof MinibloxConnectScreen || screen instanceof VibeMultiplayer || screen instanceof AccountsScreen
                || screen instanceof VibeWorlds || screen instanceof VibeLanguages || screen instanceof MenuThemeScreen
                || screen instanceof MenuThemeEditor || screen instanceof MenuThemeEditor.ColorScreen
                || screen instanceof MenuDocumentScreen || screen instanceof BackgroundGallery || screen instanceof TypefaceScreen || screen instanceof ToolScreen || screen instanceof AprilColorQuiz || screen instanceof GamertagSetup
                || screen instanceof ClickGui click && click.lavaGlass() || screen instanceof HudEditor;
    }

    static Rectangle beginWindow(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        Minecraft client = Minecraft.getInstance();
        Screen screen = client.gui.screen();
        if (frameScreen != null || !supports(screen)) return null;
        RenderTarget main = client.gameRenderer.mainRenderTarget();
        var window = client.gameRenderer.gameRenderState().windowRenderState;
        if (window.width <= 0 || window.height <= 0) return null;
        GpuFormat format = main.getColorTexture().getFormat();
        // Extraction happens before GameRenderer resizes its framebuffer.
        ensureTargets(window.width, window.height, Math.max(1, window.guiScale), format);
        long now = System.nanoTime();
        if (screen != previousScreen && previousWindow != null) {
            from = previousWindow;
            started = now;
            capturePrevious = true;
        }
        frameScreen = screen;
        Rectangle dest = new Rectangle(x, y, width, height);
        long age = now - started;
        if (from != null && age < DURATION) {
            frameWindow = from.mix(dest, smooth(age / (float)RESIZE_DURATION));
            incoming = smooth((age - RESIZE_DURATION) / (float)(DURATION - RESIZE_DURATION));
            outgoing = 1 - smooth(age * 3.15f / DURATION);
        } else {
            from = null;
            frameWindow = dest;
            incoming = 1;
            outgoing = 0;
        }
        mark(graphics, WINDOW_MARKER);
        return frameWindow;
    }

    /** The next screen opens inside the same window with an animation of its own. */
    static void stayOpen() { previousWindow = null; }

    static void endWindow(GuiGraphicsExtractor graphics) { mark(graphics, CONTENT_MARKER); }
    static boolean inside() { return frameScreen != null; }

    /** Put each boundary in a separate stratum so GUI batching cannot move it across the glass. */
    private static void mark(GuiGraphicsExtractor graphics, GuiPipeline pipeline) {
        graphics.nextStratum();
        graphics.fill(pipeline, 0, 0, 1, 1, 0xffffffff);
        graphics.nextStratum();
    }

    static void placeGlass(GuiGraphicsExtractor graphics, GuiPipeline pipeline, int x, int y, int w, int h,
                           float u, float v, int color) {
        ((GuiBlitAccess)graphics).vibe$blit(pipeline, frostY.getColorTextureView(), linear(),
                x, y, x + w, y + h, u, u + .5f, v, v + .5f, color);
    }

    public static boolean pending() { return frameScreen != null; }

    // Extraction runs before the world is drawn. Bind a reusable target now, and populate it
    // at the start of the GUI draw, before any text, items or panels can enter the sample.
    static void placeHudGlass(GuiGraphicsExtractor graphics, GuiPipeline pipeline, int x, int y, int w, int h,
                              float u, float v, int color, TextureHandle rows) {
        var renderer = Minecraft.getInstance().gameRenderer;
        var window = renderer.gameRenderState().windowRenderState;
        if (window.width <= 0 || window.height <= 0) return;
        GpuFormat format = renderer.mainRenderTarget().getColorTexture().getFormat();
        if (hudBackdrop == null || hudBackdrop.width != window.width || hudBackdrop.height != window.height
                || hudBackdrop.getColorTexture().getFormat() != format) {
            releaseHudBackdrop();
            hudBackdrop = new TextureTarget("Vibe HUD glass", window.width, window.height, format, null);
        }
        hudRequested = true;
        glassQuad(graphics, pipeline, hudBackdrop.getColorTextureView(), linear(), rows, x, y, w, h, u, v, color);
    }

    static void glassQuad(GuiGraphicsExtractor graphics, GuiPipeline pipeline, GpuTextureView texture, GpuSampler sampler,
                          TextureHandle rows, int x, int y, int w, int h, float u, float v, int color) {
        var textures = rows == null ? TextureSetup.singleTexture(texture, sampler)
                : TextureSetup.doubleTexture(texture, sampler, rows.textureView(), rows.sampler());
        graphics.guiRenderState.addGuiElement(new BlitRenderState(pipeline, textures, new Matrix3x2f(graphics.pose()),
                x, y, x + w, y + h, u, u + .5f, v, v + .5f, color, graphics.scissorStack.peek()));
    }

    public static void captureHud(RenderTarget main) {
        if (!hudRequested || hudCaptured || hudBackdrop == null) return;
        if (hudCanvas == null) copyFrame(main, hudBackdrop);
        else {
            // In the editor a full frame is scaled into the preview, so the refracted view
            // must use exactly the same screen-to-canvas transform as the preview quad.
            float sx = guiScale / (float)main.width, sy = guiScale / (float)main.height;
            run(RenderSystem.getDevice().createCommandEncoder(), CANVAS, hudBackdrop, main.getColorTextureView(), null,
                    hudCanvas.x * sx, 1 - (hudCanvas.y + hudCanvas.height) * sy, hudCanvas.width * sx, hudCanvas.height * sy);
        }
        hudCaptured = true;
    }

    public static void releaseHudBackdrop() {
        if (hudBackdrop != null) hudBackdrop.destroyBuffers();
        hudBackdrop = null;
        hudRequested = hudCaptured = false;
    }

    public static void captureBackdrop(RenderTarget main) {
        if (hudCanvas != null) copyFrame(main, hudScene);
        if (capturePrevious) {
            previous.copyColorFrom(controls);
            capturePrevious = false;
        }
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        float radius = 3f * guiScale;
        run(encoder, FROST, frostX, main.getColorTextureView(), null, radius / main.width, 0);
        run(encoder, FROST, frostY, frostX.getColorTextureView(), null, 0, radius / main.height);
    }

    static void hudPreview(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        if (frameScreen == null) return;
        if (hudScene == null) {
            hudScene = new TextureTarget("Vibe HUD preview", controls.width, controls.height, controls.getColorTexture().getFormat(), null);
        }
        hudCanvas = new Rectangle(x, y, w, h);
        ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, hudScene.getColorTextureView(), linear(),
                x, y, x + w, y + h, 0, 1, 1, 0, 0xffffffff);
    }

    /** A small picture of a HUD. It keeps its last content until the next capture. */
    static final class Thumbnail {
        private TextureTarget texture;
        private boolean fresh;

        boolean fresh() { return fresh; }
        void refresh() { fresh = false; }

        void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
            if (texture != null) ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, texture.getColorTextureView(), linear(),
                    x, y, x + w, y + h, 0, 1, 1, 0, 0xffffffff);
        }

        void close() {
            if (texture != null) texture.destroyBuffers();
            texture = null;
            fresh = false;
        }
    }

    /**
     * Everything drawn until {@link #endThumbnail} lands on a hidden copy of the screen instead, whose given area
     * then becomes the picture. Call it once per frame, before the window, with the area the live preview uses.
     */
    static void beginThumbnail(GuiGraphicsExtractor graphics, Thumbnail picture, int x, int y, int w, int h, int width, int height) {
        if (picture.texture == null || picture.texture.width != width || picture.texture.height != height) {
            picture.close();
            picture.texture = new TextureTarget("Vibe HUD thumbnail", width, height, GpuFormat.RGBA8_UNORM, null);
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(picture.texture.getColorTexture(), CANVAS_COLOR);
        }
        thumbnail = picture;
        thumbnailArea = new Rectangle(x, y, w, h);
        mark(graphics, THUMBNAIL_MARKER);
    }

    static void endThumbnail(GuiGraphicsExtractor graphics) { mark(graphics, THUMBNAIL_END_MARKER); }

    public static RenderTarget thumbnailLayer(RenderTarget main) {
        var format = main.getColorTexture().getFormat();
        if (thumbnailLayer == null || thumbnailLayer.width != main.width || thumbnailLayer.height != main.height
                || thumbnailLayer.getColorTexture().getFormat() != format) {
            if (thumbnailLayer != null) thumbnailLayer.destroyBuffers();
            thumbnailLayer = new TextureTarget("Vibe HUD thumbnail layer", main.width, main.height, format, null);
        }
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.clearColorTexture(thumbnailLayer.getColorTexture(), CANVAS_COLOR);
        if (thumbnail != null && Minecraft.getInstance().level != null) {
            float[] area = thumbnailBounds(main);
            run(encoder, CANVAS, thumbnailLayer, main.getColorTextureView(), null, area[0], area[1], area[2], area[3]);
        }
        return thumbnailLayer;
    }

    public static void captureThumbnail() {
        if (thumbnail == null || thumbnail.texture == null) return;
        float[] area = thumbnailBounds(thumbnailLayer);
        run(RenderSystem.getDevice().createCommandEncoder(), THUMBNAIL, thumbnail.texture, thumbnailLayer.getColorTextureView(), null,
                area[0], area[1], area[2], area[3]);
        thumbnail.fresh = true;
    }

    private static float[] thumbnailBounds(RenderTarget target) {
        int scale = Math.max(1, Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.guiScale);
        float sx = scale / (float)target.width, sy = scale / (float)target.height;
        var area = thumbnailArea;
        return new float[] {area.x * sx, 1 - (area.y + area.height) * sy, area.width * sx, area.height * sy};
    }

    private static void releaseThumbnailLayer() {
        if (thumbnailLayer != null) thumbnailLayer.destroyBuffers();
        thumbnailLayer = null;
    }

    public static RenderTarget beginControls() {
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(controls.getColorTexture(), TRANSPARENT);
        return controls;
    }

    public static void composite(RenderTarget main) {
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        // Keep both sampler bindings valid even after the transition has completed.
        GpuTextureView outgoingView = outgoing > 0 ? previous.getColorTextureView() : controls.getColorTextureView();
        run(encoder, COMPOSITE, main, controls.getColorTextureView(), outgoingView, incoming, outgoing);
        rendered = true;
    }

    private static void copyFrame(RenderTarget source, RenderTarget destination) {
        if (source.width == destination.width && source.height == destination.height
                && source.getColorTexture().getFormat() == destination.getColorTexture().getFormat()) {
            destination.copyColorFrom(source);
        } else {
            run(RenderSystem.getDevice().createCommandEncoder(), CANVAS, destination,
                    source.getColorTextureView(), null, 0, 0, 1, 1);
        }
    }

    public static void finishFrame() {
        hudRequested = hudCaptured = false;
        if (thumbnail == null) releaseThumbnailLayer();
        thumbnail = null;
        if (hudCanvas == null) releasePreview();
        hudCanvas = null;
        previousScreen = rendered ? frameScreen : null;
        previousWindow = rendered ? frameWindow : null;
        if (!rendered) {
            from = null;
            capturePrevious = false;
        }
        rendered = false;
        frameScreen = null;
        frameWindow = null;
    }

    private static void releasePreview() {
        if (hudScene != null) hudScene.destroyBuffers();
        hudScene = null;
        hudCanvas = null;
    }

    public static void close() {
        releaseThumbnailLayer();
        if (controls != null) {
            frostX.destroyBuffers();
            frostY.destroyBuffers();
            controls.destroyBuffers();
            previous.destroyBuffers();
            frostX = frostY = controls = previous = null;
        }
        releasePreview();
        from = previousWindow = frameWindow = null;
        previousScreen = frameScreen = null;
        capturePrevious = rendered = false;
    }

    private static void ensureTargets(int framebufferWidth, int framebufferHeight, int scale, GpuFormat format) {
        if (controls != null && controls.width == framebufferWidth && controls.height == framebufferHeight
                && scale == guiScale && controls.getColorTexture().getFormat() == format) return;
        close();
        guiScale = scale;
        int divisor = Math.max(4, 2 * scale);
        int width = Math.max(1, (framebufferWidth + divisor - 1) / divisor);
        int height = Math.max(1, (framebufferHeight + divisor - 1) / divisor);
        frostX = new TextureTarget("Vibe menu frost horizontal", width, height, format, null);
        frostY = new TextureTarget("Vibe menu frost vertical", width, height, format, null);
        controls = new TextureTarget("Vibe menu controls", framebufferWidth, framebufferHeight, format, null);
        previous = new TextureTarget("Vibe previous menu controls", framebufferWidth, framebufferHeight, format, null);
    }

    private static void run(com.mojang.renderpearl.api.commands.CommandEncoder encoder, RenderPipeline pipeline,
                            RenderTarget output, GpuTextureView current, GpuTextureView prior, float first, float second) {
        run(encoder, pipeline, output, current, prior, first, second, 0, 0);
    }

    private static void run(com.mojang.renderpearl.api.commands.CommandEncoder encoder, RenderPipeline pipeline,
                            RenderTarget output, GpuTextureView current, GpuTextureView prior,
                            float first, float second, float third, float fourth) {
        int alignment = RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment();
        try (var stack = MemoryStack.stackPush()) {
            var params = Std140Builder.onStack(stack, 16).putVec4(first, second, third, fourth).get();
            var uniform = encoder.transientMemory().uploadGpu(params, alignment, GpuBuffer.USAGE_UNIFORM);
            try (var pass = encoder.createRenderPass(() -> pipeline.getLocation().toString(), RenderPassLayouts.COLOR_ONLY,
                    output.getColorTextureView(), new GpuTextureView[0])) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
                pass.setUniform("MenuParams", uniform);
                var sampler = linear();
                pass.setUniform("Sampler0", current, sampler);
                if (prior != null) pass.setUniform("Sampler1", prior, sampler);

                pass.draw(3, 1, 0, 0);
            }
        }
    }

    private static GpuSampler linear() { return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR); }
    static float smooth(float t) { t = Math.clamp(t, 0f, 1f); return t * t * (3 - 2 * t); }
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("vibe", path); }

    private static RenderPipeline pass(String name, BindGroupLayout textures, ColorTargetState blend) {
        return RenderPipeline.builder().withLocation(id(name)).withVertexShader("core/screentriangle")
                .withFragmentShader(id(name)).withBindGroupLayout(textures).withBindGroupLayout(PARAMS)
                .withColorTargetState(blend).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    }

    private static GuiPipeline marker(Identifier name) {
        return GuiPipeline.of(() -> RenderPipeline.builder().withLocation(name)
                .withVertexShader("core/gui").withFragmentShader("core/gui")
                .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withColorTargetState(ColorTargetState.DEFAULT).withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS).build());
    }
}
