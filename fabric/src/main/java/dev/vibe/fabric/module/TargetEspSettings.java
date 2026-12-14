package dev.vibe.fabric.module;

import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.MultiSelectSetting;
import dev.vibe.setting.NumberSetting;
import java.util.Arrays;

public final class TargetEspSettings extends VisualSettings {
    public static final String DIABLO="Diablo";
    public static final String HELIX = "Helix";
    public static final String SIMS = "Sims";
    public static final String CIRCLE = "Circle";
    public static final String SIGMA = "Sigma";
    public static final String TIRE = "Swimming Tire";
    public static final String TRACER = "Tracer";
    public static final String HIZZY = "Hizzy";

    public final MultiSelectSetting modes = addSetting(new MultiSelectSetting("Modes",
            Arrays.asList(HELIX, SIMS, CIRCLE, SIGMA, TIRE, TRACER, HIZZY, DIABLO), Arrays.asList(CIRCLE)));
    public final ColorSetting helixPrimary = color("Helix Color 1", HELIX, 0xFF2DE2C2);
    public final ColorSetting helixSecondary = color("Helix Color 2", HELIX, 0xFFA855F7);
    public final ColorSetting simsPrimary = color("Sims Color 1", SIMS, 0xFF68FF9B);
    public final ColorSetting simsSecondary = color("Sims Color 2", SIMS, 0xFF16B85A);
    public final ColorSetting circlePrimary = color("Circle Color 1", CIRCLE, 0xFF2DE2C2);
    public final ColorSetting circleSecondary = color("Circle Color 2", CIRCLE, 0xFFA855F7);
    public final ColorSetting sigmaPrimary = color("Sigma Color 1", SIGMA, 0xFF2DE2C2);
    public final ColorSetting sigmaSecondary = color("Sigma Color 2", SIGMA, 0xFFA855F7);
    public final ColorSetting tirePrimary = color("Tire Color 1", TIRE, 0xFF2DE2C2);
    public final ColorSetting tireSecondary = color("Tire Color 2", TIRE, 0xFFA855F7);
    public final ColorSetting tracerPrimary = color("Tracer Color 1", TRACER, 0xFFFFFFFF);
    public final ColorSetting tracerSecondary = color("Tracer Color 2", TRACER, 0xFFFFFFFF);
    public final ColorSetting hizzyPrimary = color("Hizzy Color 1", HIZZY, 0xFFFF3BD4);
    public final ColorSetting hizzySecondary = color("Hizzy Color 2", HIZZY, 0xFF3BE7FF);
    public final ColorSetting diabloPrimary=color("Diablo Color 1",DIABLO,0xFF9000C4);
    public final ColorSetting diabloSecondary=color("Diablo Color 2",DIABLO,0xFF9000C4);
    public final NumberSetting lineWidth = addSetting(new NumberSetting("Line Width", 2.0D, 1.0D, 5.0D, 0.5D));
    public final NumberSetting speed = addSetting(new NumberSetting("Animation Speed", 1.0D, 0.1D, 4.0D, 0.1D));

    private ColorSetting color(String name, final String mode, int value) {
        return addSetting(new ColorSetting(name, value, () -> modes.isSelected(mode)));
    }


    public ColorSetting getPrimaryColor(String mode) {
        if (DIABLO.equals(mode)) return diabloPrimary;
        if (HELIX.equals(mode)) return helixPrimary;
        if (SIMS.equals(mode)) return simsPrimary;
        if (SIGMA.equals(mode)) return sigmaPrimary;
        if (TIRE.equals(mode)) return tirePrimary;
        if (TRACER.equals(mode)) return tracerPrimary;
        if (HIZZY.equals(mode)) return hizzyPrimary;
        return circlePrimary;
    }

    public ColorSetting getSecondaryColor(String mode) {
        if (DIABLO.equals(mode)) return diabloSecondary;
        if (HELIX.equals(mode)) return helixSecondary;
        if (SIMS.equals(mode)) return simsSecondary;
        if (SIGMA.equals(mode)) return sigmaSecondary;
        if (TIRE.equals(mode)) return tireSecondary;
        if (TRACER.equals(mode)) return tracerSecondary;
        if (HIZZY.equals(mode)) return hizzySecondary;
        return circleSecondary;
    }
}
