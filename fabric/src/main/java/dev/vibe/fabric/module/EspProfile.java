package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ColorSetting;
import dev.vibe.module.impl.visual.Esp2DSettings;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.entity.player.Player;

/** Player ESP box appearance, using Legacy's priorities, keys, defaults and alpha-preserving overrides. */
public final class EspProfile {
    EspEffects effects;
    public static final List<String> NAMES = List.of("Players", "Friends", "Targets");
    public final Option edit = Option.choice("Edit Appearance", "Players", "Players", "Friends", "Targets");
    public final Option outline, fill, colorMode, colorFade, fadeStart, fadeEnd, fadeSpeed, lineWidth, throughWalls;
    private final Group friends, targets;
    private final Image[] images = new Image[3];
    private final Esp2DSettings players2D, friends2D, targets2D;
    private final java.util.IdentityHashMap<dev.vibe.setting.Setting<?>, Option> controls = new java.util.IdentityHashMap<>();
    private final List<Option> options;

    EspProfile(Option modes) {
        BooleanSupplier player = () -> edit.value().equals("Players") && boxes(modes);
        outline = color("Outline Color", 0xff2de2c2, player);
        fill = color("Fill Color", 0x342de2c2, player);
        colorMode = Option.choice("Player Color Mode", "Color", "Color", "Team Color", "Rainbow").when(player);
        colorFade = Option.toggle("Color Fade", false).when(player);
        BooleanSupplier fading = () -> player.getAsBoolean() && colorFade.on();
        fadeStart = color("Fade Start", 0xff2de2c2, fading);
        fadeEnd = color("Fade End", 0xffa855f7, fading);
        fadeSpeed = Option.decimal("Fade Speed", 1, .1, 4, .1).when(fading);
        lineWidth = Option.decimal("Line Width", 1.5, 1, 5, .5).when(player);
        throughWalls = Option.toggle("Through Walls", true).when(player);
        friends = new Group("Friends/Teams", 0xff5be8a6, () -> edit.value().equals("Friends"), modes);
        targets = new Group("Targets", 0xffff0000, () -> edit.value().equals("Targets"), modes);
        var all = new ArrayList<>(List.of(edit, outline, fill, colorMode, colorFade, fadeStart, fadeEnd, fadeSpeed, lineWidth, throughWalls));
        all.addAll(friends.options);
        all.addAll(targets.options);
        for (int i = 0; i < images.length; i++) {
            String profile = NAMES.get(i);
            images[i] = new Image(i, i == 0 ? "" : profile + " ",
                    () -> modes.selected("Image") && edit.selected(profile) && !inherits(profile), all);
        }
        java.util.function.Consumer<dev.vibe.setting.Setting<?>> register = setting -> {
            Option option = Option.legacy(setting);
            controls.put(setting, option);
            all.add(option);
        };
        players2D = new Esp2DSettings(register, () -> modes.selected("2D") && edit.selected("Players"), "", () -> effects != null && edit.selected("Players") && !inherits(edit.value()) && effects.shaders(edit.value()).usesGradient());
        friends2D = new Esp2DSettings(register, () -> modes.selected("2D") && edit.selected("Friends") && !friends.defaults.on(), "Friends ", () -> effects != null && edit.selected("Friends") && !inherits(edit.value()) && effects.shaders(edit.value()).usesGradient());
        targets2D = new Esp2DSettings(register, () -> modes.selected("2D") && edit.selected("Targets") && !targets.defaults.on(), "Targets ", () -> effects != null && edit.selected("Targets") && !inherits(edit.value()) && effects.shaders(edit.value()).usesGradient());
        options = List.copyOf(all);
    }

    public List<Option> options() { return options; }
    public boolean inherits(String kind) {
        Group group = group(kind);
        return group != null && group.defaults.on();
    }

    public Option control(dev.vibe.setting.Setting<?> setting) { return controls.get(setting); }
    public Group selectedGroup() { return group(edit.value()); }
    public Image image(String kind) { return images[inherits(kind) ? 0 : NAMES.indexOf(kind)]; }

    public Esp2DSettings layout(String kind) {
        if (inherits(kind)) return players2D;
        return switch (kind) { case "Friends" -> friends2D; case "Targets" -> targets2D; default -> players2D; };
    }

    public int override(String kind) {
        Group group = group(kind);
        return group != null && group.defaults.on() && group.override.on() ? group.overrideColor.argb() | 0xff000000 : 0;
    }

    public String kind(Player player) {
        return VibeFabric.TARGETS.isPriority(player.getGameProfile().name()) ? "Targets"
                : VibeFabric.MODULES.friends.isFriend(player) ? "Friends" : "Players";
    }

    public Appearance resolve(Player player) {
        String kind = kind(player);
        var team = player.getTeam();
        int tint = team == null ? 0 : team.getColor().map(color -> 0xff000000 | color.rgb()).orElse(0);
        var result=resolve(kind,tint);
        int color=VibeFabric.MODULES.hypixel.visualColor(player);
        return color==0?result:new Appearance(recolor(result.outline,color),recolor(result.fill,color),result.width,result.throughWalls);
    }

    public Appearance resolve(String kind, int team) {
        Group group = group(kind);
        if (group != null && !group.defaults.on()) {
            int rgb = animated(group.colorMode.value(), team);
            return new Appearance(recolor(group.outline.argb(), rgb), recolor(group.fill.argb(), rgb),
                    (float)group.width.decimal(), group.walls.on());
        }
        int tint = animated(colorMode.value(), team);
        if (tint == 0 && colorFade.on()) {
            double phase = System.nanoTime() / 5e9 * fadeSpeed.decimal();
            tint = mix(fadeStart.argb(), fadeEnd.argb(), .5 + .5 * Math.sin(phase * 2 * Math.PI)) | 0xff000000;
        }
        if (group != null && group.override.on()) tint = group.overrideColor.argb() | 0xff000000;
        return new Appearance(recolor(outline.argb(), tint), recolor(fill.argb(), tint), (float)lineWidth.decimal(), throughWalls.on());
    }

    private Group group(String kind) { return switch (kind) { case "Friends" -> friends; case "Targets" -> targets; default -> null; }; }
    private static boolean boxes(Option modes) { return modes.selected("3D"); }
    private static Option color(String name, int value, BooleanSupplier visible) { return Option.legacy(new ColorSetting(name, value, visible)); }

    private static int animated(String mode, int team) {
        if (mode.equals("Team Color") && team != 0) return team | 0xff000000;
        if (mode.equals("Rainbow")) return Color.HSBtoRGB((System.currentTimeMillis() % 6000L) / 6000f, .66f, 1);
        return 0;
    }

    private static int recolor(int source, int color) { return color == 0 ? source : (source & 0xff000000) | (color & 0xffffff); }

    private static int mix(int first, int last, double ratio) {
        int out = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int start = first >>> shift & 255, end = last >>> shift & 255;
            out |= (int)Math.round(start + (end - start) * ratio) << shift;
        }
        return out;
    }

    public record Appearance(int outline, int fill, float width, boolean throughWalls) { }

    public static final class Image {
        public final int profile;
        public final Option file, size, offset, opacity, range, throughWalls;

        private Image(int profile, String prefix, BooleanSupplier visible, List<Option> options) {
            this.profile = profile;
            file = Option.legacy(new dev.vibe.setting.StringSetting(prefix + "Image Filename", "", 128, visible));
            size = Option.decimal(prefix + "Image Size", .75, .2, 3, .05).when(visible);
            offset = Option.decimal(prefix + "Image Gap", .2, 0, 2, .05).when(visible);
            opacity = Option.number(prefix + "Image Opacity", 100, 5, 100, 1).when(visible);
            range = Option.number(prefix + "Image Range", 48, 4, 128, 1).when(visible);
            throughWalls = Option.toggle(prefix + "Image Through Walls", false).when(visible);
            options.addAll(List.of(file, size, offset, opacity, range, throughWalls));
        }
    }

    public static final class Group {
        public final Option defaults, override, overrideColor, outline, fill, colorMode, width, walls;
        final List<Option> options;

        Group(String prefix, int color, BooleanSupplier selected, Option modes) {
            defaults = Option.toggle(prefix + " Use Player Defaults", true).when(selected);
            override = Option.toggle(prefix + " Override Colors", true).when(() -> selected.getAsBoolean() && defaults.on());
            overrideColor = color(prefix + " Override Color", color, () -> selected.getAsBoolean() && defaults.on() && override.on());
            BooleanSupplier custom = () -> selected.getAsBoolean() && !defaults.on() && boxes(modes);
            colorMode = Option.choice(prefix + " Color Mode", "Color", "Color", "Team Color", "Rainbow").when(custom);
            outline = color(prefix + " Outline", color, custom);
            fill = color(prefix + " Fill", (color & 0xffffff) | 0x34000000, custom);
            width = Option.decimal(prefix + " Line Width", 1.5, 1, 5, .5).when(custom);
            walls = Option.toggle(prefix + " Through Walls", true).when(custom);
            options = List.of(defaults, override, overrideColor, colorMode, outline, fill, width, walls);
        }
    }
}
