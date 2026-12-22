package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class ScaffoldSettings {
    final List<Modules.Option> options = new ArrayList<>();

    private <T extends Setting<?>> T addSetting(T setting) {
        options.add(Modules.Option.legacy(setting));
        return setting;
    }

    boolean hypixelRotations() { return mode.is("Normal") && rotations.is("Hypixel"); }

    boolean autoJump() {
        return mode.is("Telly") || (hypixelRotations() ? hypixelTelly.is("Long")
                && !hypixelTellyOnJump.isEnabled() : jump.isEnabled());
    }

    boolean holdHeight(boolean jumping) {
        return keepY.isEnabled() && (mode.is("Telly") || !jump.isEnabled()) && !jumping;
    }

    final ModeSetting mode = addSetting(new ModeSetting("Mode", "Normal", "Normal", "Telly"));
    final ModeSetting rotations = addSetting(new ModeSetting("Rotations", "Normal",
            () -> mode.is("Normal"), "Normal", "GodBridge", "Hypixel"));
    // The Hypixel rotation profile is RavenBS's long-Telly/Telly-B branch.
    // Its omitted Raven settings deliberately remain Vibe's existing scaffold
    // features rather than creating parallel controls.
    final ModeSetting hypixelTelly = addSetting(new ModeSetting("Telly", "Long",
            () -> mode.is("Normal") && rotations.is("Hypixel"), "Disabled", "Long"));
    final ModeSetting hypixelMultiPlace = addSetting(new ModeSetting("Multi-place", "Disabled",
            () -> mode.is("Normal") && rotations.is("Hypixel"), "Disabled", "2", "3"));
    final NumberSetting hypixelClickSpeed = addSetting(new NumberSetting("Click speed", 20.0D, 0.0D, 20.0D, 0.5D,
            () -> mode.is("Normal") && rotations.is("Hypixel")));
    final NumberSetting hypixelIceThreshold = addSetting(new NumberSetting("Ice threshold", -0.6D, -0.6D, 0.6D, 0.01D,
            () -> mode.is("Normal") && rotations.is("Hypixel")));
    final BooleanSetting hypixelTellyOnJump = addSetting(new BooleanSetting("Telly on jump", true,
            () -> mode.is("Normal") && rotations.is("Hypixel")));
    final ModeSetting hypixelKeepMode = addSetting(new ModeSetting("Keep Y Mode", "Telly B",
            () -> hypixelRotations(), "Disabled", "Telly B"));
    final BooleanSetting hypixelDisableJumpPotion = addSetting(new BooleanSetting("Disable on jump potion", false,
            () -> hypixelRotations()));
    final BooleanSetting hypixelKeepRmb = addSetting(new BooleanSetting("Keep Y on RMB", false,
            () -> hypixelRotations()));
    final ModeSetting rotationMode = addSetting(new ModeSetting("Rotation Mode", "Normal",
            () -> mode.is("Normal") && !hypixelRotations(), "Normal", "Acceleration"));
    final RangeSetting rotationSpeed = addSetting(new RangeSetting("Rotation Speed", 45.0D, 60.0D, 1.0D, 180.0D, 0.5D,
            () -> mode.is("Normal") && !hypixelRotations() && rotationMode.is("Normal")));
    final RangeSetting rotationAcceleration = addSetting(new RangeSetting("Rotation Acceleration", 5.0D, 10.0D,
            0.25D, 40.0D, 0.25D, () -> mode.is("Normal") && !hypixelRotations() && rotationMode.is("Acceleration")));
    final RangeSetting tellyTicks = addSetting(new RangeSetting("Telly Ticks", 2.0D, 3.0D, 0.0D, 8.0D, 1.0D,
            () -> mode.is("Telly")));
    final BooleanSetting sideways = addSetting(new BooleanSetting("Sideways", false,
            () -> mode.is("Normal") && rotations.is("Normal")));
    final ModeSetting sprint = addSetting(new ModeSetting("Sprint", "Always", "Always", "Off", "Legit"));
    final ModeSetting tower = addSetting(new ModeSetting("Tower", "None", "None", "Vanilla", "NCP", "Timer", "Intave", "RewoundNovoline"));
    final BooleanSetting stopTowerOnFlag = addSetting(new BooleanSetting("Stop tower on flag", true, () -> tower.is("NCP")));
    final BooleanSetting keepY = addSetting(new BooleanSetting("Keep Y", true, () -> !hypixelRotations()));
    final BooleanSetting sneak = addSetting(new BooleanSetting("Sneak", false, () -> mode.is("Normal")));
    final MultiSelectSetting startOptions = addSetting(new MultiSelectSetting("Start Options",
            Arrays.asList("Sneak", "Faster Rotate"), java.util.Collections.<String>emptyList()));
    final NumberSetting startRotateSpeed = addSetting(new NumberSetting("Start Rotation Multiplier", 2.0D, 1.0D, 5.0D, 0.1D,
            () -> startOptions.isSelected("Faster Rotate")));
    final BooleanSetting lessMicro = addSetting(new BooleanSetting("Less Micro Adjustments", false));
    final BooleanSetting sneakOnFail = addSetting(new BooleanSetting("Sneak on Fail", false, () -> !sneak.isEnabled()));
    final NumberSetting blockEndDistance = addSetting(new NumberSetting("Block End Distance", 0.1D, 0.0D, 0.6D, 0.01D,
            () -> mode.is("Normal") && sneak.isEnabled()));
    final BooleanSetting randomizeUnsneak = addSetting(new BooleanSetting("Randomize Unsneak", true,
            () -> mode.is("Normal") && sneak.isEnabled()));
    final RangeSetting unsneakRange = addSetting(new RangeSetting("Unsneak Range", 50.0D, 100.0D, 0.0D, 500.0D, 5.0D,
            () -> mode.is("Normal") && sneak.isEnabled() && randomizeUnsneak.isEnabled()));
    final NumberSetting unsneakDelay = addSetting(new NumberSetting("Unsneak Delay", 50.0D, 0.0D, 500.0D, 5.0D,
            () -> mode.is("Normal") && sneak.isEnabled() && !randomizeUnsneak.isEnabled()));
    final BooleanSetting preventDoubleSneak = addSetting(new BooleanSetting("Prevent Double Sneaking", true,
            () -> mode.is("Normal") && sneak.isEnabled()));
    final BooleanSetting safeWalk = addSetting(new BooleanSetting("Safe Walk", true, () -> mode.is("Normal")));
    final BooleanSetting movementFix = addSetting(new BooleanSetting("Move Fix", true, () -> mode.is("Normal") && !hypixelRotations()));
    final ModeSetting blockSelection = addSetting(new ModeSetting("Selection Mode", "Lowest",
            "Random", "Left", "Right", "Highest", "Lowest"));
    final RangeSetting keepBlocks = addSetting(new RangeSetting("Keep Blocks", 0, 0, 0, 5, 1));
    public final dev.vibe.inventory.ItemSwitching switching = new dev.vibe.inventory.ItemSwitching(this::addSetting,"Silent");
    final BooleanSetting swing = addSetting(new BooleanSetting("Swing", false));
    final BooleanSetting jump = addSetting(new BooleanSetting("Jump", false, () -> mode.is("Normal") && !hypixelRotations()));
    final BooleanSetting dragClick = addSetting(new BooleanSetting("Drag Click", false));
    final BooleanSetting renderCount = addSetting(new BooleanSetting("Render Count", false));

    public final BooleanSetting line = addSetting(new BooleanSetting("Line", false));
    public final dev.vibe.setting.ColorSetting lineColor = addSetting(new dev.vibe.setting.ColorSetting("Line Color", 0xFF00AAFF, line::isEnabled));

    private static final List<String> PATHS = List.of("Straight", "Diagonal", "Upward");
    final BooleanSetting prediction = addSetting(new BooleanSetting("Prediction", true));
    final MultiSelectSetting predictionPaths = addSetting(new MultiSelectSetting("Prediction Paths",
            PATHS, PATHS, prediction::isEnabled));
    final NumberSetting predictionLength = addSetting(new NumberSetting("Prediction Length", 20, 1, 64, 1, prediction::isEnabled));
    final BooleanSetting predictionGlow = addSetting(new BooleanSetting("Prediction Glow", true, prediction::isEnabled));
    final ColorSetting predictionColor = addSetting(new ColorSetting("Prediction Color", 0xFF00F6FC, prediction::isEnabled));
    final NumberSetting predictionFill = addSetting(new NumberSetting("Prediction Fill (%)", 55, 0, 100, 1, prediction::isEnabled));
}
