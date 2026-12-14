package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class AnimationSettings extends VisualSettings {
    public final ModeSetting blockingStyle = addSetting(new ModeSetting("Blocking Style", "Vanilla",
            "Vanilla", "Reverse", "Reverse Spin", "Spin", "Orbit", "Swank", "Swing", "Swang", "Swong", "Swaing", "Punch", "Stella", "Styles", "Slide", "Interia", "Ethereal", "1.7", "Sigma", "Exhibition", "Smooth", "Spinning", "Diablo", "ExihiDiablo", "Adjust None", "Adjust Vanilla", "Adjust Bounce", "Adjust Stasis", "Adjust Horizontal", "Adjust Dig", "Adjust Shove", "Adjust Tap", "Adjust Slide", "Adjust Attract", "Adjust Detract", "Adjust Swank", "Adjust Punch"));
    public final NumberSetting adjustEquip=addSetting(new NumberSetting("Adjust Equip Animation",.5,0,1,.05,()->blockingStyle.getValue().startsWith("Adjust ")));
    public final MultiSelectSetting itemTypes = addSetting(new MultiSelectSetting("Items",
            Arrays.asList("Swords", "Bow", "Consumables", "Food", "Potions", "Other"), Arrays.asList("Swords")));
    public final NumberSetting itemScale = addSetting(new NumberSetting("Item Scale", 1, .1, 3, .05));
    public final NumberSetting animationSpeed = addSetting(new NumberSetting("Animation Speed", 1.0D, 0.1D, 4.0D, 0.1D,
            () -> simpleStyle()));
    public final NumberSetting rotation = addSetting(new NumberSetting("Rotation", 35.0D, 0.0D, 180.0D, 1.0D,
            () -> simpleStyle()));
    public final NumberSetting offsetX = addSetting(new NumberSetting("X Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> !blockingStyle.is("Vanilla")));
    public final NumberSetting offsetY = addSetting(new NumberSetting("Y Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> !blockingStyle.is("Vanilla")));
    public final NumberSetting offsetZ = addSetting(new NumberSetting("Z Offset", 0.0D, -1.0D, 1.0D, 0.01D,
            () -> !blockingStyle.is("Vanilla")));

    public boolean simpleStyle() {
        return switch (blockingStyle.getValue()) {
            case "Reverse", "Reverse Spin", "Spin", "Orbit" -> true;
            default -> false;
        };
    }
}
