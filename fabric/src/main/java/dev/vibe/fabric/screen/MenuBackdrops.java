package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import dev.vibe.ui.menu.MenuPalette;
import dev.vibe.ui.menu.MenuTheme;
import dev.vibe.ui.menu.FabricMenuThemes;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

/** 1.8.9 menu presets rendered through Minecraft's backend-independent GUI pipeline. */
public final class MenuBackdrops {
    private static final BindGroupLayout PARAMS = BindGroupLayout.builder().withUniform("Backdrop", UniformType.UNIFORM_BUFFER).build();
    private static final Map<String, Background> PRESETS = Map.of(
            "Prestige", new Background("prestige.frag", MenuPalette.OCEAN),
            "Blue Fog", new Background("bluefog.frag", MenuPalette.OCEAN),
            "Galaxy", new Background("galaxy.frag", MenuPalette.LAVENDER),
            "Purple Water", new Background("purplewater.frag", MenuPalette.LAVENDER),
            "Retrowave", new Background("retrowave.frag", MenuPalette.ROSE),
            "Liquid Lava", new Background("liquid-lava.frag", MenuPalette.MINT),
            "Bubbles", new Background("bubbles.frag", MenuPalette.AMBER));
    private static final long ORIGIN = System.nanoTime();
    private static final LinkedHashMap<String, Preset> FILE_PRESETS = new LinkedHashMap<>(16, .75f, true);
    private static final HashSet<String> FAILED = new HashSet<>();
    private static final MenuPalette RAINBOW = MenuPalette.custom("Rainbow", -1, -1, "Rainbow", 1);
    private static MenuTheme preview;
    private static TextureTarget scene;
    private static Preset lastPreset;
    private static final long REVEAL = 850_000_000L;
    /** The background that is being replaced, kept until the new one has spread over it. */
    private static TextureTarget outgoing;
    /** The same for a look without a shader, which has no texture of its own. */
    private static final MenuCompositor.Thumbnail STILL = new MenuCompositor.Thumbnail();
    private static boolean fromStill;
    /** The shader file or the look on screen. */
    private static Object shown;
    private static long revealed = System.nanoTime() - REVEAL, lastDraw;
    private static final GuiPipeline REVEAL_PIPELINE = dev.vibe.fabric.render.ShaderManager.fragment("menu/backdrop_reveal", "menu/backdrop_reveal");
    private static long lastFrame;

    private MenuBackdrops() { }

    static Glass.Theme theme() {
        MenuTheme current = preview == null ? FabricMenuThemes.active() : preview;
        return menu(current == null ? VibeFabric.MODULES.menuStyle.value() : current.menuStyle);
    }

    private static Glass.Theme menu(String style) {
        var theme = Glass.Theme.from(style);
        return theme == Glass.Theme.XP ? Glass.Theme.LUNA : theme == Glass.Theme.WII ? Glass.Theme.WIIMENU : theme;
    }

    /** In a world, a menu left on lava takes the general HUD theme, so one switch turns the look off in game. */
    public static Glass.Theme screenTheme() {
        var theme = theme();
        if (theme == Glass.Theme.WIIMENU && Wii.dark(Minecraft.getInstance().gui.screen())) return Glass.Theme.WII;
        return theme == Glass.Theme.LAVALAMP && !outside()
                ? menu(VibeFabric.HUD.general.theme.value()) : theme;
    }

    /** Outside a world, or on the way into one. */
    static boolean outside() {
        var client = Minecraft.getInstance();
        return client.level == null || LoadingView.covers(client.gui.screen());
    }

    static MenuTheme selected() {
        MenuTheme active = FabricMenuThemes.active();
        if (active != null) return active.copy();
        var modules = VibeFabric.MODULES;
        if (!modules.menuStyle.value().equals("Lavalamp")) return MenuTheme.builtin(modules.menuStyle.value());
        var preset = PRESETS.get(modules.menuBackground.value());
        var theme = FabricMenuThemes.automatic(preset == null ? "panorama.frag" : preset.file());
        theme.colorMode = modules.menuColorMode.value();
        theme.first = legacyAccent(preset);
        theme.second = MenuPalette.LAVENDER.accent;
        return theme;
    }

    static int accent() {
        if (preview != null || FabricMenuThemes.active() != null) {
            return (preview == null ? FabricMenuThemes.active() : preview).palette().sample(System.currentTimeMillis()).accent;
        }
        var preset = PRESETS.get(VibeFabric.MODULES.menuBackground.value());
        int accent = legacyAccent(preset);
        String mode = VibeFabric.MODULES.menuColorMode.value();
        return "Solid".equals(mode) ? accent : MenuPalette.custom("", accent, MenuPalette.LAVENDER.accent, mode, 1)
                .sample(System.currentTimeMillis()).accent;
    }

    static int lavaAccent() {
        if (theme() != Glass.Theme.LAVALAMP && !outside())
            return RAINBOW.sample(System.currentTimeMillis()).accent;
        return accent();
    }

    private static int legacyAccent(Background preset) {
        var settings = VibeFabric.MODULES;
        MenuPalette base = switch (settings.menuColor.value()) {
            case "Ozean" -> MenuPalette.OCEAN;
            case "Lavender" -> MenuPalette.LAVENDER;
            case "Mint" -> MenuPalette.MINT;
            case "Rose" -> MenuPalette.ROSE;
            case "Amber" -> MenuPalette.AMBER;
            case "Graphite" -> MenuPalette.GRAPHITE;
            default -> preset == null ? MenuPalette.OCEAN : preset.palette();
        };
        return base.accent;
    }

    public static boolean draw(GuiGraphicsExtractor graphics) { return draw(graphics, null); }

    static boolean draw(GuiGraphicsExtractor graphics, MenuTheme draft) {
        boolean shader = backdrop(graphics, draft);
        MenuSnow.draw(graphics);
        return shader;
    }

    private static boolean backdrop(GuiGraphicsExtractor graphics, MenuTheme draft) {
        preview = draft;
        MenuTheme active = draft == null ? FabricMenuThemes.active() : draft;
        var background = PRESETS.get(VibeFabric.MODULES.menuBackground.value());
        String file = active == null ? background == null ? null : background.file() : active.background ? active.shader : null;
        var look = theme();
        Preset preset = file == null || look != Glass.Theme.LAVALAMP ? null : preset(file);
        long now = System.nanoTime();
        change(graphics, preset == null ? look : file, now);
        if (preset == null) return fallback(graphics, look, now);
        var client = Minecraft.getInstance();
        var target = client.gameRenderer.mainRenderTarget();
        var window = client.getWindow();
        int width = Math.max(1, window.getWidth()), height = Math.max(1, window.getHeight());
        // Legacy's ambient shaders budget physical framebuffer pixels.
        int budget = switch (file) {
            case "prestige.frag" -> 110_000;
            case "liquid-lava.frag" -> 160_000;
            default -> 520_000;
        };
        double scale = Math.min(1, Math.sqrt(budget / ((double)width * height)));
        int bufferWidth = Math.max(1, (int)Math.round(width * scale));
        int bufferHeight = Math.max(1, (int)Math.round(height * scale));
        if (scene == null || scene.width != bufferWidth || scene.height != bufferHeight) {
            if (scene != null) scene.destroyBuffers();
            scene = new TextureTarget("Vibe menu backdrop", bufferWidth, bufferHeight, target.getColorTexture().getFormat(), null);
            lastPreset = null;
        }
        long interval = switch (file) {
            case "prestige.frag" -> 66_000_000L;
            case "liquid-lava.frag" -> 50_000_000L;
            default -> 33_333_333L;
        };
        if (lastPreset != preset || now - lastFrame >= interval) {
            float mouseX = (float)(client.mouseHandler.getScaledXPos(window) / graphics.guiWidth() * bufferWidth);
            float mouseY = (float)(client.mouseHandler.getScaledYPos(window) / graphics.guiHeight() * bufferHeight);
            if (!render(preset, scene, mouseX, mouseY, (now - ORIGIN) / 1e9f, accent())) return fallback(graphics, look, now);
            lastPreset = preset;
            lastFrame = now;
        }
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        boolean changing = changing(now);
        ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, changing ? outgoing() : scene.getColorTextureView(), sampler, 0, 0,
                graphics.guiWidth(), graphics.guiHeight(), 0, 1, 1, 0, 0xffffffff);
        int day = daylight();
        if (day > 0 && !(changing && fromStill)) graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), day << 24 | 0xffffff);
        if (changing) reveal(graphics, scene.getColorTextureView(), now, false, day);
        return true;
    }

    /** Keeps the old background when another theme is selected. A menu that was closed in between starts without a transition. */
    private static void change(GuiGraphicsExtractor graphics, Object next, long now) {
        if (shown != null && !shown.equals(next) && now - lastDraw < 500_000_000L) {
            if (shown instanceof Glass.Theme look) {
                var window = Minecraft.getInstance().getWindow();
                MenuCompositor.beginThumbnail(graphics, STILL, 0, 0, graphics.guiWidth(), graphics.guiHeight(),
                        Math.max(1, window.getWidth()), Math.max(1, window.getHeight()));
                still(graphics, look);
                MenuCompositor.endThumbnail(graphics);
                fromStill = true;
                revealed = now;
            } else if (scene != null) {
                var spare = outgoing;
                outgoing = scene;
                scene = spare;
                lastPreset = null;
                fromStill = false;
                revealed = now;
            }
        }
        shown = next;
        lastDraw = now;
        if (fromStill && !changing(now)) {
            STILL.close();
            fromStill = false;
        }
    }

    private static boolean changing(long now) { return now - revealed < REVEAL; }
    private static GpuTextureView outgoing() { return fromStill ? STILL.view() : outgoing.getColorTextureView(); }

    /** Spreads a background from the middle, or opens it there when it is the one that leaves. */
    private static void reveal(GuiGraphicsExtractor graphics, GpuTextureView texture, long now, boolean leaving, int day) {
        reveal(graphics, texture, (now - revealed) / (float)REVEAL, leaving, day);
    }

    private static void reveal(GuiGraphicsExtractor graphics, GpuTextureView texture, float t, boolean leaving, int day) {
        float u = Math.round(t * t * (3 - 2 * t) * 1024), v = leaving ? 1 : 0;
        ((GuiBlitAccess)graphics).vibe$blit(REVEAL_PIPELINE, texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), 0, 0,
                graphics.guiWidth(), graphics.guiHeight(), u + .25f, u + .75f, v + .75f, v + .25f, 255 - day << 24 | accent() & 0xffffff);
    }

    /** Opens the background in the middle to uncover the world behind it. */
    static void open(GuiGraphicsExtractor graphics, float t, boolean first) {
        if (panorama() || shown == null) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(255 * (1 - t)) << 24 | 0x101724);
            return;
        }
        if (shown instanceof Glass.Theme look) {
            if (first) {
                var window = Minecraft.getInstance().getWindow();
                MenuCompositor.beginThumbnail(graphics, STILL, 0, 0, graphics.guiWidth(), graphics.guiHeight(),
                        Math.max(1, window.getWidth()), Math.max(1, window.getHeight()));
                still(graphics, look);
                MenuCompositor.endThumbnail(graphics);
                fromStill = true;
            }
            if (!fromStill) return;
            reveal(graphics, STILL.view(), t, true, 0);
            if (t >= 1) {
                STILL.close();
                fromStill = false;
            }
        } else if (scene != null) reveal(graphics, scene.getColorTextureView(), t, true, Math.round(52 * MenuMode.progress()));
    }

    /** How much white the light mode puts over a shader background. */
    private static int daylight() {
        return !outside() ? 0 : Math.round(52 * MenuMode.progress());
    }

    private static boolean fallback(GuiGraphicsExtractor graphics, Glass.Theme look, long now) {
        still(graphics, look);
        if (changing(now)) reveal(graphics, outgoing(), now, true, fromStill ? 0 : daylight());
        return false;
    }

    /** The background of a look without a shader. */
    private static void still(GuiGraphicsExtractor graphics, Glass.Theme look) {
        if (look == Glass.Theme.WIIMENU) {
            Wii.background(graphics, graphics.guiWidth(), graphics.guiHeight(), 1);
            return;
        }
        if (look == Glass.Theme.METRO) {
            Metro.background(graphics, graphics.guiWidth(), graphics.guiHeight(), Metro.DARK);
            return;
        }
        if (look == Glass.Theme.LUNA) {
            XpDesktop.wallpaper(graphics, 0, 0, graphics.guiWidth(), graphics.guiHeight());
            return;
        }
        int top = look == Glass.Theme.SKEET ? 0xff171717 : 0xff101724;
        int bottom = look == Glass.Theme.SKEET ? 0xff242424 : 0xff263447;
        if (MenuMode.supports(look) && outside()) {
            float light = MenuMode.progress();
            top = ClickThemeDesign.mix(top, 0xffdfe6ef, light);
            bottom = ClickThemeDesign.mix(bottom, 0xffb9c7d8, light);
        }
        graphics.fillGradient(0, 0, graphics.guiWidth(), graphics.guiHeight(), top, bottom);
    }

    private static Preset preset(String name) {
        if (FAILED.contains(name)) return null;
        var cached = FILE_PRESETS.get(name);
        if (cached != null) return cached;
        try {
            String source = LegacyShaderCatalog.fragment(name);
            var id = Identifier.fromNamespaceAndPath("vibe", "menu/legacy/" + Integer.toUnsignedString(name.hashCode(), 16));
            var pipeline = RenderPipeline.builder().withLocation(id).withVertexShader("core/screentriangle")
                    .withFragmentShader(id).withColorTargetState(ColorTargetState.DEFAULT)
                    .withBindGroupLayout(PARAMS).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
            var cache = new PipelineCache(RenderSystem.getPipelineBuilder(), LegacyShaderCatalog.sources(id, source));
            cached = new Preset(pipeline, name, cache);
            FILE_PRESETS.put(name, cached);
            if (FILE_PRESETS.size() > 32) {
                var eldest = FILE_PRESETS.pollFirstEntry().getValue();
                eldest.cache().close();
            }
            return cached;
        } catch (IOException | RuntimeException error) {
            FAILED.add(name);
            VibeFabric.LOGGER.warn("Could not load menu shader {}", name, error);
            return null;
        }
    }

    private static boolean render(Preset preset, TextureTarget buffer, float mouseX, float mouseY, float time, int accent) {
        if (FAILED.contains(preset.file())) return false;
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        try (var stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 48)
                    .putVec4(buffer.width, buffer.height, time, 0)
                    .putVec4(mouseX, mouseY, 0, 0)
                    .putVec4((accent >>> 16 & 255) / 255f, (accent >>> 8 & 255) / 255f, (accent & 255) / 255f, 1).get();
            var uniform = encoder.transientMemory().uploadGpu(data, device.getDeviceInfo().limits().minUniformOffsetAlignment(),
                    GpuBuffer.USAGE_UNIFORM);
            try (var pass = encoder.createRenderPass(() -> "Vibe menu backdrop", RenderPassLayouts.COLOR_ONLY,
                    buffer.getColorTextureView(), new com.mojang.renderpearl.api.textures.GpuTextureView[0])) {
                var pipeline = preset.cache().get(preset.pipeline(), pass.activeSubpass());
                if (pipeline == null) throw new IllegalStateException("The shader failed to compile.");
                pass.setPipeline(pipeline);
                pass.setUniform("Backdrop", uniform);
                pass.draw(3, 1, 0, 0);
            }
            return true;
        } catch (RuntimeException error) {
            if (FAILED.add(preset.file())) VibeFabric.LOGGER.warn("Could not render menu shader {}", preset.file(), error);
            return false;
        }
    }

    static TextureTarget thumbnail(MenuTheme item) {
        var preset = preset(item.shader);
        if (preset == null) return null;
        var buffer = new TextureTarget("Menu shader preview", 128, 72, GpuFormat.RGBA8_UNORM, null);
        if (render(preset, buffer, 0, 0, 12, item.first)) return buffer;
        buffer.destroyBuffers();
        return null;
    }

    static void thumbnail(GuiGraphicsExtractor graphics, TextureTarget texture, int x, int y, int w, int h) {
        float span = Math.min(1, (128 / 72f) / (w / (float)h));
        ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, texture.getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), x, y, x + w, y + h,
                0, 1, (1 + span) / 2, (1 - span) / 2, 0xffffffff);
    }

    static void clearPreview() { preview = null; }
    static boolean unavailable(String shader) { return FAILED.contains(shader); }

    public static void close() {
        if (scene != null) scene.destroyBuffers();
        scene = null;
        if (outgoing != null) outgoing.destroyBuffers();
        outgoing = null;
        STILL.close();
        fromStill = false;
        shown = null;
        revealed = System.nanoTime() - REVEAL;
        lastPreset = null;
        FILE_PRESETS.values().forEach(preset -> preset.cache().close());
        FILE_PRESETS.clear();
        FAILED.clear();
    }

    static boolean panorama() {
        return FabricMenuThemes.active() == null && "Panorama".equals(VibeFabric.MODULES.menuBackground.value())
                && theme() == Glass.Theme.LAVALAMP;
    }

    static void pane(GuiGraphicsExtractor graphics, int width, int height) {
        Glass.panel(graphics, screenTheme(), 6, 4, width - 12, height - 8);
    }

    public static boolean decorateButton(GuiGraphicsExtractor graphics, net.minecraft.client.gui.components.AbstractButton button) {
        if (!(button instanceof net.minecraft.client.gui.components.Button)) return false;
        var client = net.minecraft.client.Minecraft.getInstance();
        var screen = client.gui.screen();
        if (button.getClass() == net.minecraft.client.gui.components.Button.Plain.class && MenuForms.themed(screen)) {
            MenuForms.face(graphics, button);
            return true;
        }
        if (!(screen instanceof VibeMultiplayer || screen instanceof VibeWorlds || screen instanceof VibeLanguages)) return false;
        float hover = button.isHovered() || button.isFocused() ? 1 : 0;
        Glass.buttonFace(graphics, client.font, screenTheme(), button.getX(), button.getY(), button.getWidth(),
                button.getHeight(), button.getMessage().getString(), "", 0, hover, false, button.active);
        return true;
    }

    private record Background(String file, MenuPalette palette) { }
    private record Preset(RenderPipeline pipeline, String file, PipelineCache cache) { }
}
