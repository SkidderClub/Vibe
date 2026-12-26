package dev.vibe.hud;

import dev.vibe.setting.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class TargetHudSettings {
    public final List<Setting<?>> all=new ArrayList<Setting<?>>();
    public final ModeSetting mode;
    public final ModeSetting upstreamHealth;
    public final BooleanSetting originalColours,thunderImage;
    public final ColorSetting health, healthEnd, background, text, particleColor;
    public final BooleanSetting gradient, absorption, ping, smoothing, damageTint, particles, animations;
    public final NumberSetting linger, width, radius, particleCount, particleSize, particleLifetime, maxTargets, animationDuration, gap;
    public final BooleanSetting barGlow;public final NumberSetting barGlowStrength;

    public TargetHudSettings(Function<Setting<?>,Setting<?>> register) {
        mode=add(register,new ModeSetting("Target HUD Mode","Novoline","Diablo","Adjust","Novoline","Tenacity","Zeroday","Rise","LiquidGlass","Lavalamp","ThunderHack","NurikZapen","NurikZapen Mini","CelkaPasta","LiquidBounce","Windows XP","Windows 8","Wii"));
        originalColours=add(register,new BooleanSetting("Target HUD Original Theme Colours",true,()->supportsUpstream(mode.getValue())||mode.is("Adjust")));
        thunderImage=add(register,new BooleanSetting("Target HUD ThunderHack Image",true,()->mode.is("ThunderHack")));
        upstreamHealth=add(register,new ModeSetting("Target HUD Health Display","HP",()->supportsUpstream(mode.getValue())&&!mode.is("LiquidBounce"),"HP","Percent"));
        linger=add(register,new NumberSetting("Target HUD Keep Visible",3,0,10,.25));
        maxTargets=add(register,new NumberSetting("Target HUD Max Targets",4,1,8,1));
        gap=add(register,new NumberSetting("Target HUD Card Spacing",6,0,20,1));
        animations=add(register,new BooleanSetting("Target HUD Animations",true));
        animationDuration=add(register,new NumberSetting("Target HUD Animation Duration",220,100,500,10,()->animations.isEnabled()));
        width=add(register,new NumberSetting("Target HUD Width",154,130,260,2));
        health=add(register,new ColorSetting("Target HUD Health Color",0xFFEC78DD));
        barGlow=add(register,new BooleanSetting("Target HUD Bar Glow",true,()->mode.is("LiquidGlass")||mode.is("Lavalamp")));barGlowStrength=add(register,new NumberSetting("Target HUD Bar Glow Strength",.8,0,2,.05,()->barGlow.isEnabled()&&(mode.is("LiquidGlass")||mode.is("Lavalamp"))));
        gradient=add(register,new BooleanSetting("Target HUD Gradient",true,()->!mode.is("Novoline")&&!mode.is("Zeroday")&&!mode.is("Windows 8")&&!mode.is("Wii")));
        healthEnd=add(register,new ColorSetting("Target HUD Gradient End",0xFF678FFF,()->gradient.isEnabled()&&!mode.is("Novoline")&&!mode.is("Zeroday")&&!mode.is("Windows 8")&&!mode.is("Wii")));
        background=add(register,new ColorSetting("Target HUD Background",0xB51A1C23,()->!mode.is("LiquidGlass")&&!mode.is("Lavalamp")&&!mode.is("Windows 8")&&!mode.is("Wii")));
        text=add(register,new ColorSetting("Target HUD Text",0xFFF4F5FA));
        radius=add(register,new NumberSetting("Target HUD Corners",10,0,22,1,()->!mode.is("Novoline")&&!mode.is("Zeroday")&&!mode.is("Windows 8")&&!mode.is("Wii")));
        absorption=add(register,new BooleanSetting("Target HUD Absorption",true));
        ping=add(register,new BooleanSetting("Target HUD Ping",true,()->mode.is("Zeroday")||mode.is("LiquidGlass")||mode.is("Lavalamp")||mode.is("Windows XP")||mode.is("Windows 8")||mode.is("Wii")));
        smoothing=add(register,new BooleanSetting("Target HUD Smooth Health",true));
        diabloColor=add(register,new ColorSetting("Target HUD Diablo Accent",0xFF9000C4,()->mode.is("Diablo")));
        damageTint=add(register,new BooleanSetting("Target HUD Damage Tint",true));
        particles=add(register,new BooleanSetting("Target HUD Particles",true,this::supportsParticles));
        particleColor=add(register,new ColorSetting("Target HUD Particle Color",0xFFB9AEFF,()->supportsParticles()&&particles.isEnabled()));
        particleCount=add(register,new NumberSetting("Target HUD Particle Count",14,4,32,1,()->supportsParticles()&&particles.isEnabled()));
        particleSize=add(register,new NumberSetting("Target HUD Particle Size",2,1,4,.25,()->supportsParticles()&&particles.isEnabled()));
        particleLifetime=add(register,new NumberSetting("Target HUD Particle Lifetime",750,250,1500,50,()->supportsParticles()&&particles.isEnabled()));
    }
    public final ColorSetting diabloColor;
    static boolean supportsUpstream(String mode) {
        return "ThunderHack".equals(mode) || "NurikZapen".equals(mode) || "NurikZapen Mini".equals(mode)
                || "CelkaPasta".equals(mode) || "LiquidBounce".equals(mode);
    }
    public boolean supportsParticles() {return mode.is("Rise")||mode.is("LiquidGlass")||mode.is("Lavalamp")||mode.is("ThunderHack");}
    private <T extends Setting<?>> T add(Function<Setting<?>,Setting<?>> register,T setting) {
        register.apply(setting);all.add(setting);return setting;
    }
}
