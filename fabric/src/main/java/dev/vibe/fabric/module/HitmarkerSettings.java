package dev.vibe.fabric.module;

import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.ModeSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.NumberSetting;
import java.util.Arrays;

public final class HitmarkerSettings extends VisualSettings {
    public static final String COMIC = "Comic";
    private static final String SOUNDS = "Sounds";

    public final MultiSelectSetting modes = addSetting(new MultiSelectSetting("Modes",
            Arrays.asList("2D (Crosshair)", "3D (World)", "Torus", "Hologram", "Particle", COMIC, SOUNDS),
            Arrays.asList("2D (Crosshair)")));
    public final ModeSetting sound = addSetting(new ModeSetting("Sound", "Soft Tap", () -> modes.isSelected(SOUNDS),
            "Soft Tap", "Pulse", "Chime", "Bell", "Metal Tick", "Digital Beep", "Bubble", "Sharp Click"));
    public final NumberSetting soundVolume = addSetting(new NumberSetting("Sound Volume", 45, 0, 100, 1,
            () -> modes.isSelected(SOUNDS)));
    public final NumberSetting comicDuration = addSetting(new NumberSetting("Comic Duration (ms)", 550, 150, 1500, 25, () -> modes.isSelected(COMIC)));
    public final NumberSetting comicSize = addSetting(new NumberSetting("Comic Size", 1, .4, 2.5, .05, () -> modes.isSelected(COMIC)));
    public final NumberSetting comicCount = addSetting(new NumberSetting("Comic Words Per Hit", 2, 1, 5, 1, () -> modes.isSelected(COMIC)));
    public final ColorSetting comicColor = addSetting(new ColorSetting("Comic Color", 0xFFFFCC55, () -> modes.isSelected(COMIC)));
    public final BooleanSetting comicWalls = addSetting(new BooleanSetting("Comic Through Walls", false, () -> modes.isSelected(COMIC)));
    public final dev.vibe.hitmarker.HitParticleSettings particleSettings=new dev.vibe.hitmarker.HitParticleSettings(this::addSetting,()->modes.isSelected("Particle"));
    public final NumberSetting hologramLifetime=addSetting(new NumberSetting("Hologram Lifetime",1000,100,5000,50,()->modes.isSelected("Hologram")));
    public final NumberSetting hologramDelay=addSetting(new NumberSetting("Hologram Delay",100,0,1000,10,()->modes.isSelected("Hologram")));
    public final ColorSetting hologramColor=addSetting(new ColorSetting("Hologram Color",0xFF65D8FF,()->modes.isSelected("Hologram")));
    public final BooleanSetting hologramColorFade=addSetting(new BooleanSetting("Hologram Color Fade",false,()->modes.isSelected("Hologram")));
    public final ColorSetting hologramEndColor=addSetting(new ColorSetting("Hologram End Color",0xFFB493FF,()->modes.isSelected("Hologram")&&hologramColorFade.isEnabled()));
    public final NumberSetting hologramTransparency=addSetting(new NumberSetting("Hologram Transparency",45,0,100,1,()->modes.isSelected("Hologram")));
    public final BooleanSetting hologramFade=addSetting(new BooleanSetting("Hologram Fade",true,()->modes.isSelected("Hologram")));
    public final dev.vibe.setting.ModeSetting hologramEasing=addSetting(new dev.vibe.setting.ModeSetting("Hologram Fade Easing","Ease Out",()->modes.isSelected("Hologram")&&hologramFade.isEnabled(),"Linear","Ease In","Ease Out"));
    public final BooleanSetting hologramGlow=addSetting(new BooleanSetting("Hologram Glow",true,()->modes.isSelected("Hologram")));
    public final NumberSetting hologramGlowStrength=addSetting(new NumberSetting("Hologram Glow Strength",1,.1,3,.1,()->modes.isSelected("Hologram")&&hologramGlow.isEnabled()));
    public final BooleanSetting hologramSkin=addSetting(new BooleanSetting("Hologram Skin",false,()->modes.isSelected("Hologram")));
    public final NumberSetting hologramSkinOpacity=addSetting(new NumberSetting("Hologram Skin Opacity",65,0,100,1,()->modes.isSelected("Hologram")&&hologramSkin.isEnabled()));
    public final BooleanSetting hologramBrightness=addSetting(new BooleanSetting("Hologram Skin Brightness Only",false,()->modes.isSelected("Hologram")&&hologramSkin.isEnabled()));
    public final BooleanSetting hologramThroughWalls=addSetting(new BooleanSetting("Hologram Through Walls",false,()->modes.isSelected("Hologram")));
    public final ModeSetting torusMode = addSetting(new ModeSetting("Torus Mode", "Shizoid",
            () -> modes.isSelected("Torus"), "Shizoid", "N an o"));
    public final NumberSetting torusLifetime = addSetting(new NumberSetting("Torus Lifetime", 1000, 100, 5000, 50, () -> modes.isSelected("Torus")));
    public final NumberSetting torusDelay = addSetting(new NumberSetting("Torus Delay (ms)", 100, 0, 1000, 1, () -> modes.isSelected("Torus")));
    public final NumberSetting torusNoise = addSetting(new NumberSetting("Torus Noise", 50, 0, 100, 1,
            () -> modes.isSelected("Torus") && torusMode.is("Shizoid")));
    public final ColorSetting torusColor = addSetting(new ColorSetting("Torus Color", 0xFF00EFF5, this::nanoTorus));
    public final NumberSetting torusWidth = addSetting(new NumberSetting("Torus Line Width", 3, .5, 8, .25, this::nanoTorus));
    public final NumberSetting torusGlowRadius = addSetting(new NumberSetting("Torus Glow Radius", 19, 1, 36, 1, this::nanoTorus));
    public final NumberSetting torusGlowStrength = addSetting(new NumberSetting("Torus Glow Strength", .75, 0, 2, .05, this::nanoTorus));
    public final NumberSetting torusScale = addSetting(new NumberSetting("Torus Scale", 1, .1, 3, .05, () -> modes.isSelected("Torus")));
    public final BooleanSetting torusDepth = addSetting(new BooleanSetting("Torus Depth", false, () -> modes.isSelected("Torus")));
    public final ColorSetting color = addSetting(new ColorSetting("Color", 0xFFFFFFFF));
    public final NumberSetting duration = addSetting(new NumberSetting("Duration", 240.0D, 60.0D, 1500.0D, 10.0D));
    public final BooleanSetting fade = addSetting(new BooleanSetting("Fade", true));
    public final dev.vibe.setting.ModeSetting fadeEasing = addSetting(new dev.vibe.setting.ModeSetting("Fade Easing", "Ease Out",
            () -> fade.isEnabled(), "Linear", "Ease In", "Ease Out"));
    public final dev.vibe.setting.ModeSetting worldAnimation = addSetting(new dev.vibe.setting.ModeSetting("3D Animation", "Static",
            () -> modes.isSelected("3D (World)"), "Static", "Expand"));
    public final NumberSetting size2d = addSetting(new NumberSetting("2D Size", 8.0D, 2.0D, 32.0D, 1.0D,
            () -> modes.isSelected("2D (Crosshair)")));
    public final NumberSetting width2d = addSetting(new NumberSetting("2D Line Width", 1.5D, 1.0D, 5.0D, 0.5D,
            () -> modes.isSelected("2D (Crosshair)")));
    public final NumberSetting size3d = addSetting(new NumberSetting("3D Size", 0.16D, 0.04D, 0.65D, 0.01D,
            () -> modes.isSelected("3D (World)")));
    public final NumberSetting width3d = addSetting(new NumberSetting("3D Line Width", 2.0D, 1.0D, 5.0D, 0.5D,
            () -> modes.isSelected("3D (World)")));
    public final NumberSetting gap3d = addSetting(new NumberSetting("3D Centre Gap", 0.07D, 0.01D, 0.30D, 0.01D,
            () -> modes.isSelected("3D (World)")));
    public final BooleanSetting outline3d = addSetting(new BooleanSetting("3D Outline", true,
            () -> modes.isSelected("3D (World)")));
    public final ColorSetting outlineColor3d = addSetting(new ColorSetting("3D Outline Color", 0xC8000000,
            () -> modes.isSelected("3D (World)") && outline3d.isEnabled()));
    public final BooleanSetting throughWalls = addSetting(new BooleanSetting("3D Through Walls", true,
            () -> modes.isSelected("3D (World)")));

    public boolean nanoTorus() { return modes.isSelected("Torus") && torusMode.is("N an o"); }
}
