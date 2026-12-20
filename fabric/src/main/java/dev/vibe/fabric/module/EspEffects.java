package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.module.impl.visual.Esp2DSettings;
import dev.vibe.setting.*;
import java.awt.Color;
import java.util.*;
import java.util.function.*;

/** Legacy EspModule settings. The editor and the renderer share each setting instance. */
public final class EspEffects {
    private final MultiSelectSetting modes;
    private final EspProfile profiles;
    public final List<Option> options = new ArrayList<>();
    private final Map<Setting<?>, Option> controls = new IdentityHashMap<>();
    private final ShaderOptions[] shaders = new ShaderOptions[3];
    private final SkeletalSettings[] skeletons = new SkeletalSettings[3];
    private final ChamsSettings[][] chams = new ChamsSettings[3][2];
    public final Esp2DSettings.Gradient itemGradient;

    EspEffects(MultiSelectSetting modes, EspProfile profiles, boolean items) {
        this.modes = modes;
        this.profiles = profiles;
        for (int i = 0; i < (profiles == null ? 1 : 3); i++) {
            int index = i;
            String prefix = i == 0 ? "" : EspProfile.NAMES.get(i) + " ";
            shaders[i] = new ShaderOptions(prefix, modes, effect -> visibleFor(index, effect.label), this::addSetting);
            if (profiles != null) {
                skeletons[i] = new SkeletalSettings(prefix, i);
                chams[i][0] = new ChamsSettings(prefix, i, "Invisible", 0xBFFF5B6E);
                chams[i][1] = new ChamsSettings(prefix, i, "Visible",
                        i == 0 ? 0xBF2DE2C2 : i == 1 ? 0xBF5BE8A6 : 0xBFFF5B6E);
            }
        }
        itemGradient = items ? new Esp2DSettings.Gradient("Global Gradient", shaders[0]::usesGradient, this::addSetting) : null;
    }
    private boolean visibleFor(int index, String mode) {
        return modes.isSelected(mode) && (profiles == null || profiles.edit.selected(EspProfile.NAMES.get(index))
                && !profiles.inherits(EspProfile.NAMES.get(index)));
    }
    private <T extends Setting<?>> T addSetting(T setting) {
        var option = Option.legacy(setting);
        controls.put(setting, option);
        options.add(option);
        return setting;
    }
    public Option control(Setting<?> key) { return controls.get(key); }
    private int index(String kind) {
        return profiles == null || profiles.inherits(kind) ? 0 : EspProfile.NAMES.indexOf(kind);
    }
    public ShaderOptions shaders(String kind) { return shaders[index(kind)]; }
    public SkeletalSettings skeletal(String kind) { return skeletons[index(kind)]; }
    public ChamsSettings chams(String kind, boolean hidden) { return chams[index(kind)][hidden ? 0 : 1]; }

    public static final String SHADER_FIRE = "ShaderFire", SHADER_GLOW = "ShaderGlow", SHADER_WAVES = "ShaderWaves", SHADER_GLASS = "ShaderGlass";
    public enum ShaderEffect {
        // Outline red bits 16 and 32 are reserved for Chams and occlusion.
        GLASS(SHADER_GLASS, 8), GLOW(SHADER_GLOW, 2), WAVES(SHADER_WAVES, 4), FIRE(SHADER_FIRE, 1),
        NANO("N an o", 64);

        public static final List<ShaderEffect> DRAW_ORDER = Collections.unmodifiableList(Arrays.asList(values()));
        public static final List<ShaderEffect> MENU_ORDER = List.of(FIRE, GLOW, WAVES, GLASS, NANO);
        public final String label, title;
        public final int mask;
        ShaderEffect(String label, int mask) {
            this.label = label;
            this.title = label.startsWith("Shader") ? label.substring("Shader".length()) : label;
            this.mask = mask;
        }
    }
    public static final class ShaderOptions {
        private final MultiSelectSetting modes;
        private final ShaderSettings[] settings = new ShaderSettings[ShaderEffect.DRAW_ORDER.size()];

        ShaderOptions(String prefix, MultiSelectSetting modes, Predicate<ShaderEffect> visible, Consumer<Setting<?>> register) {
            this.modes = modes;
            settings[ShaderEffect.FIRE.ordinal()] = new FireSettings(prefix, () -> visible.test(ShaderEffect.FIRE), register);
            settings[ShaderEffect.GLOW.ordinal()] = new GlowSettings(prefix, () -> visible.test(ShaderEffect.GLOW), register);
            settings[ShaderEffect.WAVES.ordinal()] = new WaveSettings(prefix, () -> visible.test(ShaderEffect.WAVES), register);
            settings[ShaderEffect.GLASS.ordinal()] = new GlassSettings(prefix, () -> visible.test(ShaderEffect.GLASS), register);
            settings[ShaderEffect.NANO.ordinal()] = new NanoSettings(prefix, () -> visible.test(ShaderEffect.NANO), register);
        }

        ShaderOptions(MultiSelectSetting modes, Consumer<Setting<?>> register) {
            this("", modes, effect -> modes.isSelected(effect.label), register);
        }

        public ShaderSettings get(ShaderEffect effect) { return settings[effect.ordinal()]; }
        public boolean selected(ShaderEffect effect) { return modes.isSelected(effect.label); }
        public boolean active() {
            for (ShaderEffect effect : ShaderEffect.DRAW_ORDER) if (selected(effect)) return true;
            return false;
        }
        public boolean usesGradient() {
            for (ShaderEffect effect : ShaderEffect.DRAW_ORDER) {
                if (selected(effect) && get(effect).colorMode.is("Global Gradient")) return true;
            }
            return false;
        }
    }

    public static class ShaderSettings {
        public final ShaderEffect effect;
        public final ModeSetting colorMode;
        public final ColorSetting color, fadeColor, behindWallsColor;
        public final BooleanSetting separateWallColor;
        public final NumberSetting colorSpeed, opacity, range;
        final BooleanSupplier visible;
        final String prefix;

        private final Consumer<Setting<?>> register;

        private ShaderSettings(String prefix, BooleanSupplier visible, ShaderEffect effect, int defaultColor,
                               Consumer<Setting<?>> register) {
            this.effect = effect;
            prefix += effect.label + " ";
            this.prefix = prefix;
            this.visible = visible;
            this.register = register;
            colorMode = addSetting(new ModeSetting(prefix + "Color Mode", "Static", visible, "Static", "Fade", "Rainbow", "Global Gradient"));
            color = addSetting(new ColorSetting(prefix + "Color", defaultColor, () -> visible.getAsBoolean() && !colorMode.is("Global Gradient")));
            fadeColor = addSetting(new ColorSetting(prefix + "Fade Color", 0xFFFFC047, () -> visible.getAsBoolean() && colorMode.is("Fade")));
            colorSpeed = addSetting(new NumberSetting(prefix + "Color Speed", .25, .05, 2, .05,
                    () -> visible.getAsBoolean() && (colorMode.is("Fade") || colorMode.is("Rainbow"))));
            opacity = addSetting(new NumberSetting(prefix + "Opacity", 100, 0, 100, 1, visible));
            range = addSetting(new NumberSetting(prefix + "Range", 48, 4, 128, 1, visible));
            separateWallColor = effect == ShaderEffect.NANO
                    ? addSetting(new BooleanSetting(prefix + "Separate Wall Color", false, visible)) : null;
            behindWallsColor = addSetting(new ColorSetting(prefix + "Behind Walls Color", 0xC2B681FF,
                    () -> visible.getAsBoolean() && (separateWallColor == null || separateWallColor.isEnabled())));
        }

        final <T extends Setting<?>> T addSetting(T setting) {
            register.accept(setting);
            return setting;
        }

        public int resolveColor(int team, boolean hurt, double seconds) {
            int base = color.resolve(team, hurt);
            if (!colorMode.is("Fade") && !colorMode.is("Rainbow")) return base;
            double phase = seconds * colorSpeed.getDouble();
            if (colorMode.is("Rainbow")) {
                return (base & 0xFF000000) | (Color.HSBtoRGB((float) (phase % 1), .85F, 1F) & 0xFFFFFF);
            }
            float blend = (float) (.5 - .5 * Math.cos(phase * 2 * Math.PI));
            return dev.vibe.ui.render.esp.EspGradient.blend(base, fadeColor.resolve(team, hurt), blend);
        }
    }

    public static final class NanoSettings extends ShaderSettings {
        public final NumberSetting outlineWidth, coreBrightness, glowRadius, glowStrength, innerGlow, fillOpacity;

        private NanoSettings(String prefix, BooleanSupplier visible, Consumer<Setting<?>> register) {
            super(prefix, visible, ShaderEffect.NANO, 0xFFFF299E, register);
            outlineWidth = addSetting(new NumberSetting(this.prefix + "Outline Width", 2, .5, 6, .25, visible));
            coreBrightness = addSetting(new NumberSetting(this.prefix + "Core Brightness", 60, 0, 100, 1, visible));
            glowRadius = addSetting(new NumberSetting(this.prefix + "Glow Radius", 14, 1, 36, 1, visible));
            glowStrength = addSetting(new NumberSetting(this.prefix + "Glow Strength", .85, 0, 2, .05, visible));
            innerGlow = addSetting(new NumberSetting(this.prefix + "Inner Glow", 55, 0, 100, 1, visible));
            fillOpacity = addSetting(new NumberSetting(this.prefix + "Fill Opacity", 7, 0, 100, 1, visible));
        }
    }

    public static final class FireSettings extends ShaderSettings {
        public final NumberSetting outlineWidth, height, speed, glow;

        private FireSettings(String prefix, BooleanSupplier visible, Consumer<Setting<?>> register) {
            super(prefix, visible, ShaderEffect.FIRE, 0xFFFF5722, register);
            outlineWidth = addSetting(new NumberSetting(this.prefix + "Outline Width", 2, .5, 6, .25, visible));
            height = addSetting(new NumberSetting(this.prefix + "Flame Height", 18, 3, 32, 1, visible));
            speed = addSetting(new NumberSetting(this.prefix + "Flame Speed", 1, 0, 3, .05, visible));
            glow = addSetting(new NumberSetting(this.prefix + "Glow", .45, 0, 1, .05, visible));
        }
    }

    public static final class GlowSettings extends ShaderSettings {
        public final NumberSetting radius, strength, softness;

        private GlowSettings(String prefix, BooleanSupplier visible, Consumer<Setting<?>> register) {
            super(prefix, visible, ShaderEffect.GLOW, 0xFF3CF4DD, register);
            radius = addSetting(new NumberSetting(this.prefix + "Radius", 14, 3, 36, 1, visible));
            strength = addSetting(new NumberSetting(this.prefix + "Strength", .75, .1, 2, .05, visible));
            softness = addSetting(new NumberSetting(this.prefix + "Softness", .65, 0, 1, .05, visible));
        }
    }

    public static final class WaveSettings extends ShaderSettings {
        public final NumberSetting reach, spacing, thickness, speed;

        private WaveSettings(String prefix, BooleanSupplier visible, Consumer<Setting<?>> register) {
            super(prefix, visible, ShaderEffect.WAVES, 0xFF77AAFF, register);
            reach = addSetting(new NumberSetting(this.prefix + "Wave Reach", 32, 6, 48, 1, visible));
            spacing = addSetting(new NumberSetting(this.prefix + "Wave Spacing", 10, 4, 24, 1, visible));
            thickness = addSetting(new NumberSetting(this.prefix + "Wave Thickness", 1.75, .5, 5, .25, visible));
            speed = addSetting(new NumberSetting(this.prefix + "Wave Speed", 20, 0, 60, 1, visible));
        }
    }

    public static final class GlassSettings extends ShaderSettings {
        public final NumberSetting refraction, frost, tint, rimWidth, rimStrength;

        private GlassSettings(String prefix, BooleanSupplier visible, Consumer<Setting<?>> register) {
            super(prefix, visible, ShaderEffect.GLASS, 0xFFA8DEFF, register);
            refraction = addSetting(new NumberSetting(this.prefix + "Refraction", 5, 0, 14, .25, visible));
            frost = addSetting(new NumberSetting(this.prefix + "Frost", .25, 0, 1, .05, visible));
            tint = addSetting(new NumberSetting(this.prefix + "Tint Strength", .26, 0, 1, .05, visible));
            rimWidth = addSetting(new NumberSetting(this.prefix + "Rim Width", 2.5, .5, 7, .25, visible));
            rimStrength = addSetting(new NumberSetting(this.prefix + "Rim Strength", .6, 0, 1, .05, visible));
        }
    }

    /** Original skeletal controls, owned and enabled by ESP. */
    public final class SkeletalSettings {
        private final ColorSetting color;
        private final BooleanSetting rainbow,targets,walls,backplate;
        private final NumberSetting width;
        private SkeletalSettings(String prefix,int type) {
            java.util.function.BooleanSupplier visible=()->visibleFor(type,"Skeletal");
            color=addSetting(new ColorSetting(prefix+"Skeletal Color",0xFF2DE2C2,visible));
            rainbow=addSetting(new BooleanSetting(prefix+"Skeletal Rainbow",false,visible));
            width=addSetting(new NumberSetting(prefix+"Skeletal Line Width",2,1,5,.5,visible));
            targets=addSetting(new BooleanSetting(prefix+"Skeletal Only Targets",false,visible));
            walls=addSetting(new BooleanSetting(prefix+"Skeletal Through Walls",true,visible));
            backplate=addSetting(new BooleanSetting(prefix+"Skeletal Depth Backplate",false,visible));
        }
        public ColorSetting getColor() { return color; }
        public BooleanSetting getRainbow() { return rainbow; }
        public NumberSetting getLineWidth() { return width; }
        public BooleanSetting getOnlyTargets() { return targets; }
        public BooleanSetting getThroughWalls() { return walls; }
        public BooleanSetting getDepthBackplate() { return backplate; }
    }

    /** Invisible means the portions occluded by world geometry, including partial cover. */
    public final class ChamsSettings {
        private final BooleanSetting armor;
        private final BooleanSetting showSkin;
        private final ModeSetting mode;
        private final ColorSetting color;

        private ChamsSettings(String prefix,int profile,String side, int argb) {
            java.util.function.BooleanSupplier selected = () -> visibleFor(profile,"Chams");side=prefix+side;
            armor = addSetting(new BooleanSetting(side + " Armor", true, selected));
            showSkin = addSetting(new BooleanSetting(side + " Show Skin", false, selected));
            mode = addSetting(new ModeSetting(side + " Mode", "Flat", selected, "Flat", "Glow", "Metallic"));
            color = addSetting(new ColorSetting(side + " Color", argb, selected));
        }

        public BooleanSetting getArmor() { return armor; }
        public BooleanSetting getShowSkin() { return showSkin; }
        public ModeSetting getMode() { return mode; }
        public ColorSetting getColor() { return color; }
    }
}
