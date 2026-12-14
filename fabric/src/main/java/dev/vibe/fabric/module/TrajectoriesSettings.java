package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class TrajectoriesSettings extends VisualSettings {
    public final NumberSetting lineWidth = addSetting(new NumberSetting("Line Width", 2.0D, 1.0D, 5.0D, .1D));
    public final NumberSetting maxTicks = addSetting(new NumberSetting("Max Ticks", 100.0D, 30.0D, 200.0D, 10.0D));
    public final ColorSetting defaultColor = addSetting(new ColorSetting("Default Color", 0xFF8B76FF));
    public final ColorSetting enemyColor = addSetting(new ColorSetting("Enemy Hit", 0xFFFF3232));
    public final ColorSetting wallColor = addSetting(new ColorSetting("Wall Hit", 0xFF32FF32));
    public final ColorSetting groundColor = addSetting(new ColorSetting("Ground Hit", 0xFF55FFFF));
    public final ModeSetting impactMode = addSetting(new ModeSetting("Impact", "Basic", "Basic", "Square", "Cube", "Circle", "Dot", "Cross"));
    public final BooleanSetting impactOutline = addSetting(new BooleanSetting("Impact Outline", true));
    public final ColorSetting impactOutlineColor = addSetting(new ColorSetting("Impact Outline Color", 0xFF55FFFF, () -> impactOutline.isEnabled()));
    public final NumberSetting impactOutlineWidth = addSetting(new NumberSetting("Impact Outline Width", 1.5, 1, 5, .1, () -> impactOutline.isEnabled()));
    public final BooleanSetting impactFill = addSetting(new BooleanSetting("Impact Fill", true));
    public final ColorSetting impactFillColor = addSetting(new ColorSetting("Impact Fill Color", 0x4055FFFF, () -> impactFill.isEnabled()));
    public final NumberSetting impactSize = addSetting(new NumberSetting("Impact Size", .3, .05, 1, .01));
    public final BooleanSetting landingBox = addSetting(new BooleanSetting("Show Landing Box", true, () -> impactMode.is("Basic")));
    public final BooleanSetting landingCross = addSetting(new BooleanSetting("Show Landing Cross", true, () -> impactMode.is("Basic")));
    public final BooleanSetting landingBlock = addSetting(new BooleanSetting("Show Landing Block", true));
    public final BooleanSetting highlightEntities = addSetting(new BooleanSetting("Highlight Entities", true));
    public final BooleanSetting entityTrail = addSetting(new BooleanSetting("Entity Trail", true));
    public final BooleanSetting fadeOut = addSetting(new BooleanSetting("Fade Out", true));
    public final BooleanSetting addPlayerVelocity = addSetting(new BooleanSetting("Add Player Velocity", false));
    public final BooleanSetting rainbow = addSetting(new BooleanSetting("Rainbow", false));
}
