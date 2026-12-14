package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class BreakProgressSettings extends VisualSettings {
    public final ModeSetting mode = addSetting(new ModeSetting("Mode", "Percentage", "Percentage", "Second", "Decimal"));
    public final BooleanSetting showManual = addSetting(new BooleanSetting("Show manual", true));
    public final BooleanSetting showBedAura = addSetting(new BooleanSetting("Show BedAura", true));
    public final BooleanSetting fadeIn = addSetting(new BooleanSetting("Fade in", false));
}
