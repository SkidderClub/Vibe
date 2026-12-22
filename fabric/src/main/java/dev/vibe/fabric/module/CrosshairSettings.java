package dev.vibe.fabric.module;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;

public final class CrosshairSettings extends VisualSettings {
    public final ModeSetting style = addSetting(new ModeSetting("Style", "Cross", "Cross", "Cross Dot", "Dot", "Circle", "Dynamic"));
    public final ColorSetting color = addSetting(new ColorSetting("Color", 0xFFFFFFFF));
    public final BooleanSetting rainbow = addSetting(new BooleanSetting("Rainbow", false));
    public final NumberSetting rainbowSpeed = addSetting(new NumberSetting("Rainbow Speed", 1.0D, 0.1D, 5.0D, 0.1D,
            () -> rainbow.isEnabled()));
    public final NumberSetting opacity = addSetting(new NumberSetting("Opacity", 255.0D, 20.0D, 255.0D, 1.0D));
    public final NumberSetting length = addSetting(new NumberSetting("Arm Length", 6.0D, 1.0D, 20.0D, 1.0D,
            () -> !style.is("Dot") && !style.is("Circle")));
    public final NumberSetting thickness = addSetting(new NumberSetting("Thickness", 1.0D, 1.0D, 5.0D, 1.0D));
    public final NumberSetting gap = addSetting(new NumberSetting("Gap", 3.0D, 0.0D, 16.0D, 1.0D,
            () -> !style.is("Dot") && !style.is("Circle")));
    public final BooleanSetting centerDot = addSetting(new BooleanSetting("Center Dot", false,
            () -> !style.is("Dot") && !style.is("Cross Dot")));
    public final NumberSetting circleRadius = addSetting(new NumberSetting("Circle Radius", 7.0D, 2.0D, 32.0D, 1.0D,
            () -> style.is("Circle")));
    public final NumberSetting circleSegments = addSetting(new NumberSetting("Circle Segments", 32.0D, 12.0D, 96.0D, 2.0D,
            () -> style.is("Circle")));
    public final BooleanSetting movementGap = addSetting(new BooleanSetting("Movement Gap", true,
            () -> style.is("Dynamic")));
    public final NumberSetting movementGapAmount = addSetting(new NumberSetting("Movement Gap Amount", 5.0D, 0.0D, 16.0D, 0.5D,
            () -> style.is("Dynamic") && movementGap.isEnabled()));
    public final BooleanSetting rotate = addSetting(new BooleanSetting("Rotate", false));
    public final NumberSetting rotationSpeed = addSetting(new NumberSetting("Rotation Speed", 1.0D, 0.1D, 6.0D, 0.1D,
            () -> rotate.isEnabled()));
    public final NumberSetting horizontalOffset = addSetting(new NumberSetting("Horizontal Offset", 0.0D, -80.0D, 80.0D, 1.0D));
    public final NumberSetting verticalOffset = addSetting(new NumberSetting("Vertical Offset", 0.0D, -80.0D, 80.0D, 1.0D));
    public final BooleanSetting outline = addSetting(new BooleanSetting("Outline", true));
    public final ColorSetting outlineColor = addSetting(new ColorSetting("Outline Color", 0xC0000000,
            () -> outline.isEnabled()));
    public final NumberSetting outlineSize = addSetting(new NumberSetting("Outline Size", 1.0D, 1.0D, 3.0D, 1.0D,
            () -> outline.isEnabled()));
    public final BooleanSetting breakCircle = addSetting(new BooleanSetting("Break Circle", true));
    public final BooleanSetting breakCircleOutside = addSetting(new BooleanSetting("Keep Break Circle Outside Crosshair", false,
            breakCircle::isEnabled));
    public final NumberSetting breakCircleRadius = addSetting(new NumberSetting("Break Circle Radius", 12.0D, 4.0D, 40.0D, 1.0D,
            () -> breakCircle.isEnabled()));
    public final NumberSetting breakCircleWidth = addSetting(new NumberSetting("Break Circle Width", 1.5D, 1.0D, 5.0D, 0.5D,
            () -> breakCircle.isEnabled()));
    public final ColorSetting breakCircleColor = addSetting(new ColorSetting("Break Circle Color", 0xFF2DE2C2,
            () -> breakCircle.isEnabled()));
    public final NumberSetting breakX = addSetting(new NumberSetting("Break Circle X", 0, -160, 160, 1, this::breakOffsetVisible));
    public final NumberSetting breakY = addSetting(new NumberSetting("Break Circle Y", 0, -160, 160, 1, this::breakOffsetVisible));
    public final ColorSetting breakTrack = addSetting(new ColorSetting("Break Circle Track", 0x85070a11, breakCircle::isEnabled));
    public final BooleanSetting breakReverse = addSetting(new BooleanSetting("Break Counterclockwise", false, breakCircle::isEnabled));
    public final BooleanSetting cooldown = addSetting(new BooleanSetting("Cooldown Indicator", true));
    public final ModeSetting cooldownStyle = addSetting(new ModeSetting("Cooldown Style", "Bar", cooldown::isEnabled, "Bar", "Ring"));
    public final ModeSetting cooldownSource = addSetting(new ModeSetting("Cooldown Source", "Both", cooldown::isEnabled,
            "Both", "Attack", "Item"));
    public final NumberSetting cooldownX = offset("Cooldown X", cooldown);
    public final NumberSetting cooldownY = offset("Cooldown Y", cooldown);
    public final NumberSetting cooldownLength = addSetting(new NumberSetting("Cooldown Length", 18, 5, 80, 1,
            () -> cooldown.isEnabled() && cooldownStyle.is("Bar")));
    public final NumberSetting cooldownRadius = addSetting(new NumberSetting("Cooldown Radius", 16, 3, 60, 1,
            () -> cooldown.isEnabled() && cooldownStyle.is("Ring")));
    public final NumberSetting cooldownWidth = addSetting(new NumberSetting("Cooldown Thickness", 2, .5, 8, .25, cooldown::isEnabled));
    public final BooleanSetting cooldownMatch = addSetting(new BooleanSetting("Match Crosshair Color", true, cooldown::isEnabled));
    public final ColorSetting cooldownColor = addSetting(new ColorSetting("Cooldown Color", 0xff70bcff,
            () -> cooldown.isEnabled() && !cooldownMatch.isEnabled()));
    public final ColorSetting cooldownTrack = addSetting(new ColorSetting("Cooldown Track", 0x99070a11, cooldown::isEnabled));
    public final BooleanSetting cooldownGlow = addSetting(new BooleanSetting("Cooldown Glow", false, cooldown::isEnabled));
    public final NumberSetting cooldownGlowRadius = addSetting(new NumberSetting("Cooldown Glow Radius", 4, 1, 8, .5,
            this::glowVisible));
    public final NumberSetting cooldownGlowStrength = addSetting(new NumberSetting("Cooldown Glow Strength", .65, .05, 1, .05,
            this::glowVisible));
    public final BooleanSetting cooldownGlowMatch = addSetting(new BooleanSetting("Match Cooldown Color", true,
            this::glowVisible));
    public final ColorSetting cooldownGlowColor = addSetting(new ColorSetting("Cooldown Glow Color", 0xff70bcff,
            () -> glowVisible() && !cooldownGlowMatch.isEnabled()));
    public final BooleanSetting cooldownReverse = addSetting(new BooleanSetting("Reverse Cooldown", false, cooldown::isEnabled));
    public final BooleanSetting showReady = addSetting(new BooleanSetting("Show When Ready", false, cooldown::isEnabled));

    private NumberSetting offset(String label, BooleanSetting enabled) {
        return addSetting(new NumberSetting(label, 0, -160, 160, 1, enabled::isEnabled));
    }

    private boolean glowVisible() { return cooldown.isEnabled() && cooldownGlow.isEnabled(); }
    private boolean breakOffsetVisible() { return breakCircle.isEnabled() && !breakCircleOutside.isEnabled(); }
}
