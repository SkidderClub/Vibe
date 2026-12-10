package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.ui.menu.MenuPalette;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/** 1.8.9 menu presets rendered through Minecraft's backend-independent GUI pipeline. */
public final class MenuBackdrops {
    private static final Map<String, Preset> PRESETS = presets();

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
        GuiPipeline pipeline = GuiPipeline.of(() -> RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("vibe", "menu/" + id))
                .withVertexShader("core/gui")
                .withFragmentShader(Identifier.fromNamespaceAndPath("vibe", "menu/" + id))
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build());
        presets.put(label, new Preset(pipeline, palette));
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
        graphics.fill(preset.pipeline(), 0, 0, graphics.guiWidth(), graphics.guiHeight(), accent());
        return true;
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

    private record Preset(GuiPipeline pipeline, MenuPalette palette) { }
}
