package dev.vibe.fabric.module;

import dev.vibe.fabric.module.EspProfile.Appearance;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.setting.ColorSetting;
import dev.vibe.ui.render.esp.EspGradient;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Legacy calls trapped chests "Redstone" in profiles and "Trapped" in the editor. */
public final class ChestAppearance {
    public static final int SHULKER = 3;
    EspEffects effects;
    public final Option boxStyle, cornerLength, rounding, edge, edgeWidth, edgeColor, width, distance;
    public final Option global, fade, near, far, fadeAlpha;
    public final Esp2DSettings.Gradient gradient;
    private final java.util.IdentityHashMap<dev.vibe.setting.Setting<?>, Option> controls = new java.util.IdentityHashMap<>();
    public final List<Option> options;
    public final List<Style> styles = List.of(new Style("Normal", 0xffd166),
            new Style("Redstone", 0xff5b6e), new Style("Ender", 0xb388ff), new Style("Shulker Boxes", "Shulker", 0xe7a6df));

    ChestAppearance(Option modes) {
        BooleanSupplier boxes = () -> modes.selected("2D");
        boxStyle = Option.choice("2D Box Style", "Corners", "Corners", "Full box").when(boxes);
        cornerLength = Option.decimal("Corner Length", .25, .05, .5, .01).when(() -> boxes.getAsBoolean() && boxStyle.selected("Corners"));
        rounding = Option.decimal("Corner Radius", 0, 0, 8, .25).when(boxes);
        edge = Option.toggle("2D Outline", false).when(boxes);
        BooleanSupplier withOutline = () -> boxes.getAsBoolean() && edge.on();
        edgeWidth = Option.decimal("2D Outline Width", 1, .25, 4, .25).when(withOutline);
        edgeColor = Option.legacy(new ColorSetting("2D Outline Color", 0xcf000000, withOutline));
        width = Option.decimal("Line Width", 1.5, 1, 5, .5);
        distance = Option.number("Max Distance", 96, 8, 256, 1);
        global = Option.toggle("Global Gradient", false);
        var all = new ArrayList<>(List.of(boxStyle, cornerLength, rounding, edge, edgeWidth, edgeColor, width, distance, global));
        gradient = new Esp2DSettings.Gradient("Global Gradient", () -> global.on() || effects != null && effects.shaders("Players").usesGradient(), setting -> {
            Option option = Option.legacy(setting);
            controls.put(setting, option);
            all.add(option);
        });
        fade = Option.toggle("Distance Color Fade", false).when(() -> !global.on());
        BooleanSupplier fading = () -> !global.on() && fade.on();
        near = Option.legacy(new ColorSetting("Near Color", 0xff2de2c2, fading));
        far = Option.legacy(new ColorSetting("Far Color", 0xffa855f7, fading));
        fadeAlpha = Option.toggle("Fade Alpha At Max", true);
        all.addAll(List.of(fade, near, far, fadeAlpha));
        for (Style style : styles) all.addAll(List.of(style.enabled, style.outline, style.fill));
        options = List.copyOf(all);
    }

    public Option control(dev.vibe.setting.Setting<?> setting) { return controls.get(setting); }

    public static int type(BlockState state) {
        if (state.is(Blocks.TRAPPED_CHEST)) return 1;
        if (state.is(Blocks.ENDER_CHEST)) return 2;
        if (state.getBlock() instanceof ShulkerBoxBlock) return SHULKER;
        return state.is(Blocks.CHEST) ? 0 : -1;
    }

    public boolean enabled(int type) { return type >= 0 && type < styles.size() && styles.get(type).enabled.on(); }

    public float opacity(float blocks) {
        return fadeAlpha.on() ? 1 - Math.clamp(blocks / distance.number(), 0f, 1f) : 1;
    }

    public Appearance resolve(int type, float blocks, int gradientColor) {
        Style style = styles.get(type);
        float ratio = Math.clamp(blocks / distance.number(), 0f, 1f);
        int tint = global.on() ? gradientColor : EspGradient.blend(near.argb(), far.argb(), ratio);
        float alpha = opacity(blocks);
        boolean tinted = global.on() || fade.on();
        return new Appearance(color(style.outline.argb(), tint, alpha, tinted),
                color(style.fill.argb(), tint, alpha, tinted), (float)width.decimal(), true);
    }

    private static int color(int base, int tint, float opacity, boolean apply) {
        float alpha = apply ? (tint >>> 24) / 255f : 1;
        return ((apply ? tint : base) & 0xffffff) | Math.round((base >>> 24) * alpha * opacity) << 24;
    }

    public static final class Style {
        public final Option enabled, outline, fill;
        private Style(String name, int rgb) {
            this(name + " Chests", name, rgb);
        }

        private Style(String label, String name, int rgb) {
            enabled = Option.toggle(label, true);
            outline = Option.legacy(new ColorSetting(name + " Outline", 0xff000000 | rgb, enabled::on));
            fill = Option.legacy(new ColorSetting(name + " Fill", 0x35000000 | rgb, enabled::on));
        }
    }
}
