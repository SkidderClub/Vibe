package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class PathSettings extends VisualSettings {
    public final ModeSetting targetMode = addSetting(new ModeSetting("Target", "Nearest Player",
            "Nearest Player", "Nearest Target", "Combat Target", "Priority Target"));
    public static final String TO_MURDERER = "To murderer", TO_BOW_HOLDERS = "To bow holders as murderer";
    public final MultiSelectSetting murderLines = addSetting(new MultiSelectSetting("Murder Mystery lines",
            Arrays.asList(TO_MURDERER, TO_BOW_HOLDERS), Arrays.asList(TO_MURDERER, TO_BOW_HOLDERS)));
    public final NumberSetting range = addSetting(new NumberSetting("Max Range", 64, 8, 128, 4));
    public final ColorSetting color = addSetting(new ColorSetting("Color", 0xFF44E88C));
    public final BooleanSetting gradient = addSetting(new BooleanSetting("Gradient", false));
    public final ColorSetting endColor = addSetting(new ColorSetting("End Color", 0xFF42DDF5, gradient::isEnabled));
    public final NumberSetting lineWidth = addSetting(new NumberSetting("Line Width", 1.5, 1, 6, .1));
    public final ModeSetting lineStyle = addSetting(new ModeSetting("Line Style", "Solid", "Solid", "Dashed"));
    public final NumberSetting dashLength = addSetting(new NumberSetting("Dash Length", .35, .1, 1, .05,
            () -> lineStyle.is("Dashed")));
    public final NumberSetting heightOffset = addSetting(new NumberSetting("Height Offset", .08, .03, 1, .01));
    public final BooleanSetting throughWalls = addSetting(new BooleanSetting("Through Walls", true));
    public final BooleanSetting endpoint = addSetting(new BooleanSetting("Endpoint", true));
    public final ModeSetting endpointStyle = addSetting(new ModeSetting("Endpoint Style", "Square", endpoint::isEnabled,
            "Square", "Box"));
    public final NumberSetting endpointSize = addSetting(new NumberSetting("Endpoint Size", .25, .1, .8, .05, endpoint::isEnabled));
    public final BooleanSetting partial = addSetting(new BooleanSetting("Show Partial Path", true));
    public final ColorSetting partialColor = addSetting(new ColorSetting("Partial Color", 0xFFFFC65C, partial::isEnabled));
    public final BooleanSetting jumps = addSetting(new BooleanSetting("Allow Jumps", true));
    public final BooleanSetting diagonals = addSetting(new BooleanSetting("Diagonal", true));
    public final BooleanSetting reuse = addSetting(new BooleanSetting("Reuse Path", true));
    public final NumberSetting stability = addSetting(new NumberSetting("Path Stability", 8, 0, 25, 1, reuse::isEnabled));
    public final NumberSetting optimizeInterval = addSetting(new NumberSetting("Optimize Interval", 750, 250, 3000, 250, reuse::isEnabled));
    public final NumberSetting drop = addSetting(new NumberSetting("Max Drop", 3, 0, 3, 1));
    public final NumberSetting updateInterval = addSetting(new NumberSetting("Update Interval", 250, 100, 1000, 50));
    public final NumberSetting searchBudget = addSetting(new NumberSetting("Search Budget", 2048, 256, 8192, 256));
    public final NumberSetting nodesPerTick = addSetting(new NumberSetting("Nodes per Tick", 64, 16, 256, 16));
    public final NumberSetting timeBudget = addSetting(new NumberSetting("Time Budget ms", 1.5, .25, 4, .25));

    PathSettings() {
        color.enableEntityOptions(this::addSetting);
        endColor.enableEntityOptions(this::addSetting);
    }
}
