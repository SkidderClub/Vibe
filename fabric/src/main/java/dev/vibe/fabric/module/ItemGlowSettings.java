package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.setting.ColorSetting;
import dev.vibe.ui.render.esp.EspGradient;
import java.awt.Color;

/** ItemGlow settings from the Legacy branch. */
public final class ItemGlowSettings {
    private final long started = System.nanoTime();
    public final Option held = Option.toggle("Held Item", true);
    public final Option phone = Option.toggle("Phone", true);
    public final Option emptyHand = Option.toggle("Empty Hand", false).when(held::on);
    public final Option colorMode = Option.choice("Color Mode", "Gradient", "Static", "Gradient", "Rainbow");
    public final Option color = Option.legacy(new ColorSetting("Color", 0xff73dccf)).when(() -> !colorMode.selected("Rainbow"));
    public final Option secondaryColor = Option.legacy(new ColorSetting("Secondary Color", 0xffaa91ff)).when(() -> colorMode.selected("Gradient"));
    public final Option colorSpeed = Option.decimal("Color Speed", .3, 0, 2, .05).when(() -> !colorMode.selected("Static"));
    public final Option radius = Option.number("Radius", 10, 2, 24, 1);
    public final Option intensity = Option.decimal("Intensity", .85, 0, 2.5, .05);
    public final Option opacity = Option.decimal("Opacity", .8, 0, 1, .05);
    public final Option falloff = Option.decimal("Falloff", 1.4, .5, 3, .1);
    public final Option innerGlow = Option.decimal("Inner Glow", 0, 0, .4, .02);
    public final Option innerMode = Option.choice("Inner Mode", "Tint", "Tint", "Soft", "Rim", "Pulse", "Scan");
    public final Option innerSpeed = Option.decimal("Inner Speed", .35, 0, 3, .05)
            .when(() -> innerGlow.decimal() > 0 && (innerMode.selected("Pulse") || innerMode.selected("Scan")));
    public final Option innerWidth = Option.decimal("Inner Width", .12, .03, .5, .01)
            .when(() -> innerGlow.decimal() > 0 && innerMode.selected("Scan"));
    public final Option fade = Option.toggle("Fade", true);
    public final Option fadeSpeed = Option.decimal("Fade Speed", .6, .1, 3, .1).when(fade::on);
    public final Option minimumGlow = Option.decimal("Minimum Glow", .65, 0, 1, .05).when(fade::on);
    public final Option quality = Option.choice("Quality", "Balanced", "Performance", "Balanced", "High");
    public final Modules.Module module = Modules.toggle("ItemGlow", "Visual", "Soft customizable glow around held items and the Phone",
            false, held, phone, emptyHand, colorMode, color, secondaryColor, colorSpeed, radius, intensity, opacity, falloff,
            innerGlow, innerMode, innerSpeed, innerWidth, fade, fadeSpeed, minimumGlow, quality);

    public boolean active() { return module.active() && intensity.decimal() > 0 && opacity.decimal() > 0; }
    public double seconds() { return (System.nanoTime() - started) / 1e9; }

    public float strength(double seconds) {
        double wave = .5 + .5 * Math.sin(seconds * Math.PI * 2 * fadeSpeed.decimal());
        double factor = fade.on() ? minimumGlow.decimal() + (1 - minimumGlow.decimal()) * wave : 1;
        return (float)(intensity.decimal() * opacity.decimal() * factor);
    }

    public int colorAt(double seconds, float position) {
        if (colorMode.selected("Rainbow"))
            return Color.HSBtoRGB((float)((seconds * colorSpeed.decimal() * .1 + position * .12) % 1), .58f, 1);
        if (colorMode.selected("Static")) return color.argb();
        float mix = Math.clamp(position + (float)Math.sin(seconds * colorSpeed.decimal()) * .2f, 0, 1);
        return EspGradient.blend(color.argb(), secondaryColor.argb(), mix);
    }

    public int downsample() { return quality.selected("Performance") ? 4 : quality.selected("High") ? 2 : 3; }
    public int blurLimit() { return quality.selected("Performance") ? 640 : quality.selected("High") ? 1440 : 960; }
    public int support() { return quality.selected("Performance") ? 4 : quality.selected("High") ? 8 : 6; }
    public int innerModeIndex() { return innerMode.choices().indexOf(innerMode.value()); }
    public float innerPhase(double seconds) {
        double phase = seconds * innerSpeed.decimal();
        return (float)(phase - Math.floor(phase));
    }
}
