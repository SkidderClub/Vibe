package dev.vibe.hud;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.NumberSetting;
import dev.vibe.setting.Setting;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

public final class ProgressBarSettings {
    public static final String FLY = "Rewound Fly", BED = "BedAura", PHASE = "Phase", CHATTER = "Chatter BlinkPhase";
    public static final String CHEST = "ChestStealer", FLAG = "Flag Detector";
    public final List<Setting<?>> all = new ArrayList<>();
    public final MultiSelectSetting sources;
    public final ModeSetting colorMode;
    public final ColorSetting fill, fade, track, outlineColor, textColor;
    public final NumberSetting width, height, radius, rainbowSpeed;
    public final BooleanSetting outline, bubbles, glow, labels, bedPercentage, chestPercentage;

    public ProgressBarSettings(Function<Setting<?>, Setting<?>> register) {
        List<String> options = Arrays.asList(FLY, BED, PHASE, CHATTER, CHEST, FLAG);
        sources = new MultiSelectSetting("Bar Sources", options, options);
        width = new NumberSetting("Bar Width", 100, 48, 260, 1);
        height = new NumberSetting("Bar Height", 4, 2, 24, 1);
        radius = new NumberSetting("Bar Corner Rounding", 0, 0, 12, .5);
        colorMode = new ModeSetting("Bar Color Mode", "Static", "Static", "Fade", "Rainbow");
        fill = new ColorSetting("Bar Fill Color", 0xFF77BBFF);
        fade = new ColorSetting("Bar Fade Color", 0xFFAD80FF, () -> colorMode.is("Fade"));
        rainbowSpeed = new NumberSetting("Bar Rainbow Speed", .25, .05, 2, .05, () -> colorMode.is("Rainbow"));
        track = new ColorSetting("Bar Track Color", 0x99000000);
        outline = new BooleanSetting("Bar Outline", false);
        outlineColor = new ColorSetting("Bar Outline Color", 0xAAE2ECFF, outline::isEnabled);
        glow = new BooleanSetting("Bar Glow", false);
        bubbles = new BooleanSetting("Bar Bubble Effect", false);
        labels = new BooleanSetting("Bar Source Labels", false);
        bedPercentage = new BooleanSetting("Bar BedAura Percentage", true, () -> sources.isSelected(BED));
        chestPercentage = new BooleanSetting("Bar ChestStealer Percentage", true, () -> sources.isSelected(CHEST));
        textColor = new ColorSetting("Bar Text Color", 0xFFF0F4FF,
                () -> labels.isEnabled() || sources.isSelected(BED) && bedPercentage.isEnabled()
                        || sources.isSelected(CHEST) && chestPercentage.isEnabled());
        all.addAll(Arrays.asList(sources, width, height, radius, colorMode, fill, fade, rainbowSpeed, track,
                outline, outlineColor, glow, bubbles, labels, bedPercentage, chestPercentage, textColor));
        all.forEach(register::apply);
    }

    public void addChestStealerSource() {
        if (!sources.isSelected(CHEST)) sources.toggle(CHEST);
    }

    public void addFlagDetectorSource() {
        if (!sources.isSelected(FLAG)) sources.toggle(FLAG);
    }
}
