package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class FreecamSettings extends VisualSettings {
    public final ModeSetting camera = addSetting(new ModeSetting("Mode", "Drone", "Drone", "Basic"));
    public final NumberSetting cameraSpeed = addSetting(new NumberSetting("Camera Speed", 10, 1, 50, 1, () -> camera.is("Basic")));
    public final ModeSetting flightMode = addSetting(new ModeSetting("Flight Mode", "Acro", this::drone, "Acro", "Angle"));
    public final NumberSetting rates = addSetting(new NumberSetting("Turn Rate", 120, 30, 360, 5, this::drone));
    public final NumberSetting maxTilt = addSetting(new NumberSetting("Max Tilt", 45, 10, 75, 1,
            () -> drone() && flightMode.is("Angle")));
    public final NumberSetting thrust = addSetting(new NumberSetting("Thrust", 20, 12, 40, 1, this::drone));
    public final NumberSetting drag = addSetting(new NumberSetting("Air Drag", 0.35, 0.05, 2, 0.05, this::drone));
    public final BooleanSetting collisions = addSetting(new BooleanSetting("Collisions", false));
    public final NumberSetting cameraTilt = addSetting(new NumberSetting("Camera Tilt", 15, 0, 50, 1, this::drone));
    public final NumberSetting fov = addSetting(new NumberSetting("Drone FOV", 105, 60, 130, 1, this::drone));
    public final BooleanSetting droneHud = addSetting(new BooleanSetting("Drone HUD", true, this::drone));
    public final BooleanSetting hideHud = addSetting(new BooleanSetting("Hide HUD", true));
    public final BooleanSetting cameraRig=addSetting(new BooleanSetting("Camera Rig",false));
    public final BooleanSetting openRig=addSetting(new BooleanSetting("Open Camera Rig",false,cameraRig::isEnabled));
    public final ModeSetting rigMode=addSetting(new ModeSetting("Rig Timing","Per Pose",cameraRig::isEnabled,"Per Pose","Fixed Speed"));
    public final NumberSetting rigSpeed=addSetting(new NumberSetting("Rig Speed",2,.1,15,.1,()->cameraRig.isEnabled()&&rigMode.is("Fixed Speed")));
    public final BooleanSetting rigPreview=addSetting(new BooleanSetting("Rig Preview",false,cameraRig::isEnabled)),rigCollision=addSetting(new BooleanSetting("Rig Collision Check",true,cameraRig::isEnabled));
    public final dev.vibe.setting.StringSetting rigData=addSetting(new dev.vibe.setting.StringSetting("Rig Poses","[]",64000,()->false));
    public final BooleanSetting droneTrail=addSetting(new BooleanSetting("Drone Trail",false,this::drone));
    public final NumberSetting trailLifetime=addSetting(new NumberSetting("Trail Lifetime (s)",3,.5,10,.25,this::trail));
    public final ModeSetting mode = addSetting(new ModeSetting("Color Mode", "Static", this::trail, "Static", "Rainbow", "Fade"));
    public final ColorSetting primary = addSetting(new ColorSetting("Color", 0xBB64DFFF, this::trail));
    public final ColorSetting secondary = addSetting(new ColorSetting("Fade Color", 0xBBA078FF, () -> trail() && mode.is("Fade")));
    public final NumberSetting speed = addSetting(new NumberSetting("Color Speed", 1, .1, 5, .1, () -> trail() && !mode.is("Static")));
    public final NumberSetting width = addSetting(new NumberSetting("Line Width", 1.5, .5, 4, .1, this::trail));
    public final BooleanSetting fade = addSetting(new BooleanSetting("Distance Fade", true, this::trail));
    public final BooleanSetting glow = addSetting(new BooleanSetting("Glow", true, this::trail));

    private boolean drone() { return camera.is("Drone"); }
    private boolean trail() { return drone() && droneTrail.isEnabled(); }
}
