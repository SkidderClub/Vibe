package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.GuiBlitAccess;
import dev.vibe.ui.menu.MenuPalette;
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
    private static final Map<String, Preset> PRESETS = presets();
    private static final long ORIGIN = System.nanoTime();
    private static TextureTarget scene;
    private static Preset lastPreset;
    private static long lastFrame;

    private MenuBackdrops() { }

    private static Map<String, Preset> presets() {
        Map<String, Preset> result = new LinkedHashMap<>();
        add(result, "Prestige", "prestige", MenuPalette.OCEAN);
        add(result, "Blue Fog", "bluefog", MenuPalette.OCEAN);
        add(result, "Galaxy", "galaxy", MenuPalette.LAVENDER);
        add(result, "Purple Water", "purplewater", MenuPalette.LAVENDER);
        add(result, "Retrowave", "retrowave", MenuPalette.ROSE);
        add(result, "Liquid Lava", "liquid-lava", MenuPalette.MINT);
        add(result, "Bubbles", "bubbles", MenuPalette.AMBER);
        return result;
    }

    private static void add(Map<String, Preset> presets, String label, String id, MenuPalette palette) {
        RenderPipeline pipeline = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("vibe", "menu/" + id))
                .withVertexShader("core/screentriangle")
                .withFragmentShader(Identifier.fromNamespaceAndPath("vibe", "menu/" + id))
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withBindGroupLayout(PARAMS)
                .withCull(false)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .build();
        presets.put(label, new Preset(pipeline, palette, id.equals("prestige")));
    }

    static Glass.Theme theme() { return Glass.Theme.from(VibeFabric.MODULES.menuStyle.value()); }

    static int accent() {
        var settings = VibeFabric.MODULES;
        Preset preset = PRESETS.get(settings.menuBackground.value());
        MenuPalette base = switch (settings.menuColor.value()) {
            case "Ozean" -> MenuPalette.OCEAN;
            case "Lavender" -> MenuPalette.LAVENDER;
            case "Mint" -> MenuPalette.MINT;
            case "Rose" -> MenuPalette.ROSE;
            case "Amber" -> MenuPalette.AMBER;
            case "Graphite" -> MenuPalette.GRAPHITE;
            default -> preset == null ? MenuPalette.OCEAN : preset.palette();
        };
        String mode = settings.menuColorMode.value();
        return "Solid".equals(mode) ? base.accent : MenuPalette.custom(base.label, base.accent, MenuPalette.LAVENDER.accent, mode, 1)
                .sample(System.currentTimeMillis()).accent;
    }

    static boolean draw(GuiGraphicsExtractor graphics) {
        Preset preset = PRESETS.get(VibeFabric.MODULES.menuBackground.value());
        if (preset == null || theme() != Glass.Theme.LAVALAMP) {
            int top = theme() == Glass.Theme.SKEET ? 0xff171717 : 0xff101724;
            int bottom = theme() == Glass.Theme.SKEET ? 0xff242424 : 0xff263447;
            graphics.fillGradient(0, 0, graphics.guiWidth(), graphics.guiHeight(), top, bottom);
            return false;
        }
        var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int bufferWidth = Math.max(1, Math.min(target.width / 4, preset.expensive() ? 320 : 540));
        int bufferHeight = Math.max(1, Math.round((float)target.height * bufferWidth / target.width));
        if (scene == null || scene.width != bufferWidth || scene.height != bufferHeight) {
            close();
            scene = new TextureTarget("Vibe menu backdrop", bufferWidth, bufferHeight, target.getColorTexture().getFormat(), null);
        }
        long now = System.nanoTime();
        if (lastPreset != preset || now - lastFrame >= 33_333_333L) {
            updateScene(preset, target.width, target.height, now);
            lastPreset = preset;
            lastFrame = now;
        }
        ((GuiBlitAccess)graphics).vibe$blit(GuiPipeline.TEXTURED, scene.getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), 0, 0,
                graphics.guiWidth(), graphics.guiHeight(), 0, 1, 1, 0, 0xffffffff);
        return true;
    }

    private static void updateScene(Preset preset, int displayWidth, int displayHeight, long now) {
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int accent = accent();
        try (var stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 48)
                    .putVec4(scene.width, scene.height, (now - ORIGIN) / 1e9f, 0)
                    .putVec4(displayWidth, displayHeight, 0, 0)
                    .putVec4((accent >>> 16 & 255) / 255f, (accent >>> 8 & 255) / 255f, (accent & 255) / 255f, 1).get();
            var uniform = encoder.transientMemory().uploadGpu(data, device.getDeviceInfo().limits().minUniformOffsetAlignment(),
                    GpuBuffer.USAGE_UNIFORM);
            try (var pass = encoder.createRenderPass(() -> "Vibe menu backdrop", RenderPassLayouts.COLOR_ONLY,
                    scene.getColorTextureView(), new com.mojang.renderpearl.api.textures.GpuTextureView[0])) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(preset.pipeline(), pass.activeSubpass()));
                pass.setUniform("Backdrop", uniform);
                pass.draw(3, 1, 0, 0);
            }
        }
    }

    public static void close() {
        if (scene != null) scene.destroyBuffers();
        scene = null;
        lastPreset = null;
    }

    static boolean panorama() {
        return "Panorama".equals(VibeFabric.MODULES.menuBackground.value()) && theme() == Glass.Theme.LAVALAMP;
    }

    static void pane(GuiGraphicsExtractor graphics, int width, int height) {
        Glass.panel(graphics, theme(), 6, 4, width - 12, height - 8);
    }

    public static boolean decorateButton(GuiGraphicsExtractor graphics, net.minecraft.client.gui.components.AbstractButton button) {
        if (!(button instanceof net.minecraft.client.gui.components.Button)) return false;
        var client = net.minecraft.client.Minecraft.getInstance();
        var screen = client.gui.screen();
        if (!(screen instanceof VibeMultiplayer || screen instanceof VibeWorlds || screen instanceof VibeLanguages)) return false;
        float hover = button.isHovered() || button.isFocused() ? 1 : 0;
        Glass.buttonFace(graphics, client.font, theme(), button.getX(), button.getY(), button.getWidth(),
                button.getHeight(), button.getMessage().getString(), "", 0, hover, false, button.active);
        return true;
    }

    private record Preset(RenderPipeline pipeline, MenuPalette palette, boolean expensive) { }
}
