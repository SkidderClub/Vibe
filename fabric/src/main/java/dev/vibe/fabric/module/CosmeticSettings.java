package dev.vibe.fabric.module;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.hitmarker.HitParticleSettings;
import java.util.Arrays;

public final class CosmeticSettings extends VisualSettings {
    public final MultiSelectSetting effects = addSetting(new MultiSelectSetting("Cosmetics",
            Arrays.asList("China Hat", "Trail", "Jump Circle", "Killaura Circle", "Footprints", "Landing Dust"), Arrays.asList("China Hat")));
    public final ColorSetting primaryColor = addSetting(new ColorSetting("Primary Color", 0xFFFF4FA3));
    public final ColorSetting secondaryColor = addSetting(new ColorSetting("Secondary Color", 0xFF6A5CFF));
    public final BooleanSetting rainbow = addSetting(new BooleanSetting("Rainbow", false));
    public final NumberSetting rainbowSpeed = addSetting(new NumberSetting("Rainbow Speed", 1.0D, 0.05D, 5.0D, 0.05D,
            () -> rainbow.isEnabled()));
    public final NumberSetting opacity = addSetting(new NumberSetting("Opacity", 0.85D, 0.05D, 1.0D, 0.05D));
    public final BooleanSetting hatOnlyThirdPerson = addSetting(new BooleanSetting("China Hat Only Third Person", true,
            () -> active("China Hat")));
    public final NumberSetting hatRadius = addSetting(new NumberSetting("Hat Radius", 0.72D, 0.15D, 1.5D, 0.01D,
            () -> active("China Hat")));
    public final NumberSetting hatHeight = addSetting(new NumberSetting("Hat Height", 0.36D, 0.05D, 1.5D, 0.01D,
            () -> active("China Hat")));
    public final NumberSetting hatSegments = addSetting(new NumberSetting("Hat Detail", 160.0D, 24.0D, 256.0D, 4.0D,
            () -> active("China Hat")));
    public final BooleanSetting followHeadPitch = addSetting(new BooleanSetting("Hat Follow Head Pitch", true,
            () -> active("China Hat")));
    public final BooleanSetting hatFill = addSetting(new BooleanSetting("Hat Fill", true, () -> active("China Hat")));
    public final BooleanSetting hatOutline = addSetting(new BooleanSetting("Hat Outline", true, () -> active("China Hat")));
    public final BooleanSetting hatGlow = addSetting(new BooleanSetting("Hat Glow", false, () -> active("China Hat")));
    public final BooleanSetting trailOnlyThirdPerson = addSetting(new BooleanSetting("Trail Only Third Person", true,
            () -> active("Trail")));
    public final ModeSetting trailMode = addSetting(new ModeSetting("Trail Mode", "Line", () -> active("Trail"),
            "Line", "Ribbon", "Dots"));
    public final NumberSetting trailLength = addSetting(new NumberSetting("Trail Length", 1.5D, 0.2D, 6.0D, 0.1D,
            () -> active("Trail")));
    public final NumberSetting trailWidth = addSetting(new NumberSetting("Trail Width", 0.9D, 0.25D, 8.0D, 0.05D,
            () -> active("Trail")));
    public final BooleanSetting trailFade = addSetting(new BooleanSetting("Trail Fade", true, () -> active("Trail")));
    public final BooleanSetting trailGlow = addSetting(new BooleanSetting("Trail Glow", false, () -> active("Trail")));
    public final BooleanSetting jumpOnlyThirdPerson = addSetting(new BooleanSetting("Jump Circle Only Third Person", true,
            () -> active("Jump Circle")));
    public final ModeSetting jumpMode = addSetting(new ModeSetting("Jump Circle Mode", "Pulse", () -> active("Jump Circle"),
            "Ring", "Pulse", "Star", "Flower", "Spiral"));
    public final NumberSetting jumpRadius = addSetting(new NumberSetting("Jump Radius", 1.1D, 0.2D, 5.0D, 0.05D,
            () -> active("Jump Circle")));
    public final NumberSetting jumpDuration = addSetting(new NumberSetting("Jump Duration", 1250.0D, 250.0D, 4000.0D, 50.0D,
            () -> active("Jump Circle")));
    public final NumberSetting jumpDetail = addSetting(new NumberSetting("Jump Detail", 96.0D, 16.0D, 192.0D, 4.0D,
            () -> active("Jump Circle")));
    public final NumberSetting jumpLineWidth = addSetting(new NumberSetting("Jump Line Width", 2.0D, 0.5D, 6.0D, 0.1D,
            () -> active("Jump Circle")));
    public final BooleanSetting jumpFill = addSetting(new BooleanSetting("Jump Fill", true, () -> active("Jump Circle")));
    public final BooleanSetting jumpFade = addSetting(new BooleanSetting("Jump Fade", true, () -> active("Jump Circle")));
    public final BooleanSetting jumpGlow = addSetting(new BooleanSetting("Jump Glow", false, () -> active("Jump Circle")));
    public final BooleanSetting auraOnlyThirdPerson = addSetting(new BooleanSetting("Killaura Circle Only Third Person", true,
            () -> active("Killaura Circle")));
    public final NumberSetting auraHeight = addSetting(new NumberSetting("Killaura Circle Height", 0.03D, -1.0D, 2.0D, 0.01D,
            () -> active("Killaura Circle")));
    public final NumberSetting auraWidth = addSetting(new NumberSetting("Killaura Circle Width", 1.4D, .5D, 6.0D, .1D,
            () -> active("Killaura Circle")));
    public final NumberSetting auraDetail = addSetting(new NumberSetting("Killaura Circle Detail", 144D, 24D, 256D, 4D,
            () -> active("Killaura Circle")));
    public final BooleanSetting auraFade = addSetting(new BooleanSetting("Killaura Circle Fade", true,
            () -> active("Killaura Circle")));

    public final NumberSetting lifetime = addSetting(new NumberSetting("Footprint Lifetime (ms)", 3500, 500, 10000, 100,
            () -> active("Footprints")));
    public final NumberSetting limit = addSetting(new NumberSetting("Footprint Maximum", 96, 16, 192, 8,
            () -> active("Footprints")));
    public final ColorSetting footprintColor = addSetting(new ColorSetting("Footprint Color", 0xAA94DFFF,
            () -> active("Footprints")));
    public final HitParticleSettings dust = new HitParticleSettings(this::addSetting, () -> active("Landing Dust"));

    CosmeticSettings() {
        dust.bounce.setValue(.7);
        dust.lift.setValue(1.4);
        dust.speed.setValue(1.6);
    }

    public boolean active(String effect) { return effects.isSelected(effect); }
}
