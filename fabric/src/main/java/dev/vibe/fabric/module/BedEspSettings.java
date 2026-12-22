package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class BedEspSettings extends VisualSettings {
    public final Modules.Module module;
    public static final String OBSIDIAN = "Obsidian";
    public static final String WOOD = "Wood";
    public static final String GLASS = "Glass";
    public static final String ENDSTONE = "Endstone";

    private final ModeSetting colorMode = addSetting(new ModeSetting("Bed Color Mode", "Custom", "Custom", "Wool"));
    private final NumberSetting woolAlpha = addSetting(new NumberSetting("Wool Alpha", 69, 0, 255, 1, () -> colorMode.is("Wool")));
    private final BooleanSetting woolOutline = addSetting(new BooleanSetting("Wool Outline", true, () -> colorMode.is("Wool")));
    private final ColorSetting bedOutline = addSetting(new ColorSetting("Bed Outline", 0xFFFF4FA3, () -> colorMode.is("Custom")));
    private final ColorSetting bedFill = addSetting(new ColorSetting("Bed Fill", 0x45FF4FA3, () -> colorMode.is("Custom")));
    private final MultiSelectSetting highlights = addSetting(new MultiSelectSetting("Highlight Near Beds",
            Arrays.asList(OBSIDIAN, WOOD, GLASS, ENDSTONE), Arrays.asList(OBSIDIAN, WOOD, GLASS, ENDSTONE)));
    private final ColorSetting obsidianOutline = addSetting(new ColorSetting("Obsidian Outline", 0xFFFF4D4D,
            () -> highlights.isSelected(OBSIDIAN)));
    private final ColorSetting obsidianFill = addSetting(new ColorSetting("Obsidian Fill", 0x45FF4D4D,
            () -> highlights.isSelected(OBSIDIAN)));
    private final ColorSetting woodOutline = addSetting(new ColorSetting("Wood Outline", 0xFF9B6A3D,
            () -> highlights.isSelected(WOOD)));
    private final ColorSetting woodFill = addSetting(new ColorSetting("Wood Fill", 0x459B6A3D,
            () -> highlights.isSelected(WOOD)));
    private final ColorSetting glassOutline = addSetting(new ColorSetting("Glass Outline", 0xFFFFFFFF,
            () -> highlights.isSelected(GLASS)));
    private final ColorSetting glassFill = addSetting(new ColorSetting("Glass Fill", 0x40FFFFFF,
            () -> highlights.isSelected(GLASS)));
    private final ColorSetting endstoneOutline = addSetting(new ColorSetting("Endstone Outline", 0xFFFFE08A,
            () -> highlights.isSelected(ENDSTONE)));
    private final ColorSetting endstoneFill = addSetting(new ColorSetting("Endstone Fill", 0x45FFE08A,
            () -> highlights.isSelected(ENDSTONE)));
    private final NumberSetting viewDistance = addSetting(new NumberSetting("View Distance", 256.0D, 8.0D, 256.0D, 1.0D));
    private final BooleanSetting fadeAlpha = addSetting(new BooleanSetting("Fade Alpha At Max", true, () -> !isUnlimited()));
    private final NumberSetting lineWidth = addSetting(new NumberSetting("Line Width", 1.5D, 1.0D, 5.0D, 0.5D));
    public final BooleanSetting glow = addSetting(new BooleanSetting("Glow", false));
    public NumberSetting getViewDistance() { return viewDistance; }
    public BooleanSetting getFadeAlpha() { return fadeAlpha; }
    public boolean isUnlimited() { return viewDistance.getDouble() >= viewDistance.getMaximum(); }
    public float distanceAlpha(double distance) {
        if (isUnlimited()) return 1;
        if (distance > viewDistance.getDouble()) return 0;
        return fadeAlpha.isEnabled() ? (float) Math.max(0, 1 - distance / viewDistance.getDouble()) : 1;
    }

    BedEspSettings() {
        module = module("BedESP", "Highlights beds and nearby defensive blocks");
    }

    public ModeSetting getColorMode() { return colorMode; }
    public NumberSetting getWoolAlpha() { return woolAlpha; }
    public BooleanSetting getWoolOutline() { return woolOutline; }
    public ColorSetting getBedOutline() { return bedOutline; }
    public ColorSetting getBedFill() { return bedFill; }
    public MultiSelectSetting getHighlights() { return highlights; }
    public ColorSetting getOutline(String type) {
        if (OBSIDIAN.equals(type)) return obsidianOutline;
        if (WOOD.equals(type)) return woodOutline;
        if (GLASS.equals(type)) return glassOutline;
        return endstoneOutline;
    }
    public ColorSetting getFill(String type) {
        if (OBSIDIAN.equals(type)) return obsidianFill;
        if (WOOD.equals(type)) return woodFill;
        if (GLASS.equals(type)) return glassFill;
        return endstoneFill;
    }
    public NumberSetting getLineWidth() { return lineWidth; }
}
