package dev.vibe.fabric.module;

import dev.vibe.setting.*;

public final class BreakProgressSettings extends VisualSettings {
    public final ModeSetting mode = addSetting(new ModeSetting("Mode", "Percentage", "Percentage", "Second", "Decimal"));
    public final BooleanSetting showManual = addSetting(new BooleanSetting("Show manual", true));
    public final BooleanSetting showBedAura = addSetting(new BooleanSetting("Show BedAura", true));
    public final BooleanSetting fadeIn = addSetting(new BooleanSetting("Fade in", false));
    public final NumberSetting textScale = addSetting(new NumberSetting("Text Scale", 150, 75, 400, 5));
}
