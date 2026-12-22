package dev.vibe.fabric.module;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.NumberSetting;

public final class BlockOverlaySettings extends VisualSettings {
    public final BooleanSetting outline = addSetting(new BooleanSetting("Outline", true));
    public final BooleanSetting glow = addSetting(new BooleanSetting("Glow", false));
    public final ModeSetting outlineMode = addSetting(new ModeSetting("Outline Mode", "Fade", this::drawsOutline,
            "Static", "Fade", "Rainbow"));
    public final ColorSetting outlinePrimary = addSetting(new ColorSetting("Outline Primary Color", 0xFFEFC2FF,
            () -> drawsOutline() && !outlineMode.is("Rainbow")));
    public final ColorSetting outlineSecondary = addSetting(new ColorSetting("Outline Secondary Color", 0xFF43E7D4,
            () -> drawsOutline() && outlineMode.is("Fade")));
    public final NumberSetting outlineWidth = addSetting(new NumberSetting("Outline Width", 1.6D, 0.5D, 5.0D, 0.1D,
            this::drawsOutline));
    public final BooleanSetting fill = addSetting(new BooleanSetting("Fill", true));
    public final ModeSetting fillMode = addSetting(new ModeSetting("Fill Mode", "Fade", () -> fill.isEnabled(),
            "Static", "Fade", "Rainbow"));
    public final ColorSetting fillPrimary = addSetting(new ColorSetting("Fill Primary Color", 0x482A6CFF,
            () -> fill.isEnabled() && !fillMode.is("Rainbow")));
    public final ColorSetting fillSecondary = addSetting(new ColorSetting("Fill Secondary Color", 0x4856F3C8,
            () -> fill.isEnabled() && fillMode.is("Fade")));
    public final ModeSetting breakAnimation = addSetting(new ModeSetting("Break Animation", "Inward Fill", () -> fill.isEnabled(),
            "Inward Fill", "Dissolve", "Pulse Shatter"));
    public final NumberSetting animationSpeed = addSetting(new NumberSetting("Animation Speed", 1.0D, 0.25D, 3.0D, 0.05D));
    public final BooleanSetting throughWalls = addSetting(new BooleanSetting("Through Walls", false));

    public final Modules.Module module = module("BlockOverlay", "Highlight the block under the crosshair.");

    private boolean drawsOutline() { return outline.isEnabled() || glow.isEnabled(); }
}
