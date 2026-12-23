package dev.vibe.fabric.module;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;

public final class CuteSettings extends VisualSettings {
    public final ModeSetting colorPreset = addSetting(new ModeSetting("Color Preset", "Love",
            "Love", "Red", "Green", "Blue", "Yellow", "Gray", "Purple", "LightBlue", "Custom", "China", "Bavaria", "Catton Candy"));
    public final ColorSetting primaryColor = addSetting(new ColorSetting("Primary Color", 0xFFFF80CC, () -> colorPreset.is("Custom")));
    public final ColorSetting secondaryColor = addSetting(new ColorSetting("Secondary Color", 0xFFFF4D99, () -> colorPreset.is("Custom")));
    public final BooleanSetting bedSound = addSetting(new BooleanSetting("Bed Sound", true));
    public final BooleanSetting bedBurst = addSetting(new BooleanSetting("Bed Burst", true));
    public final NumberSetting burstCount = addSetting(new NumberSetting("Bed Burst Count", 20.0D, 5.0D, 40.0D, 1.0D,
            () -> bedBurst.isEnabled()));
    public final NumberSetting burstSize = addSetting(new NumberSetting("Bed Burst Size", 0.20D, 0.05D, 0.60D, 0.01D,
            () -> bedBurst.isEnabled()));
    public final NumberSetting burstSpeed = addSetting(new NumberSetting("Bed Burst Speed", 2.5D, 0.5D, 7.0D, 0.1D,
            () -> bedBurst.isEnabled()));
    public final NumberSetting burstLifetime = addSetting(new NumberSetting("Bed Burst Lifetime (ms)", 1500.0D, 500.0D, 3000.0D, 100.0D,
            () -> bedBurst.isEnabled()));
    public final BooleanSetting rainbow = addSetting(new BooleanSetting("Rainbow", true));
    public final NumberSetting rainbowLineWidth = addSetting(new NumberSetting("Rainbow Line Width", 5.0D, 1.0D, 12.0D, 0.5D,
            () -> rainbow.isEnabled()));
    public final NumberSetting rainbowDuration = addSetting(new NumberSetting("Rainbow Duration (ms)", 3000.0D, 1000.0D, 6000.0D, 200.0D,
            () -> rainbow.isEnabled()));
    public final BooleanSetting onlyMoving = addSetting(new BooleanSetting("Only While Moving", true));
    public final NumberSetting opacity = addSetting(new NumberSetting("Opacity", 85.0D, 20.0D, 100.0D, 5.0D));
    public final BooleanSetting hearts = addSetting(new BooleanSetting("Hearts", true));
    public final NumberSetting heartsRate = addSetting(new NumberSetting("Hearts Spawn Rate (ms)", 200.0D, 50.0D, 500.0D, 10.0D,
            () -> hearts.isEnabled()));
    public final NumberSetting heartsLifetime = addSetting(new NumberSetting("Hearts Lifetime (ms)", 1500.0D, 500.0D, 4000.0D, 100.0D,
            () -> hearts.isEnabled()));
    public final BooleanSetting dots = addSetting(new BooleanSetting("Dots", true));
    public final NumberSetting dotsRate = addSetting(new NumberSetting("Dots Spawn Rate (ms)", 100.0D, 20.0D, 200.0D, 10.0D,
            () -> dots.isEnabled()));
    public final NumberSetting dotsLifetime = addSetting(new NumberSetting("Dots Lifetime (ms)", 1500.0D, 500.0D, 5000.0D, 100.0D,
            () -> dots.isEnabled()));
    public final BooleanSetting glow = addSetting(new BooleanSetting("N an o Glow", false));
    public final BooleanSetting pulse = addSetting(new BooleanSetting("Pulse", false));
}
