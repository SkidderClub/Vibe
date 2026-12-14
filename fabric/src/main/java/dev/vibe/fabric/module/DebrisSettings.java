package dev.vibe.fabric.module;

import dev.vibe.setting.*;
import java.util.Arrays;

public final class DebrisSettings extends VisualSettings {
    public final dev.vibe.hitmarker.HitParticleSettings particles =
            new dev.vibe.hitmarker.HitParticleSettings(this::addSetting, () -> true);

    DebrisSettings() {
        particles.bounce.setValue(.7);
        particles.lift.setValue(2.0);
        particles.count.setValue(16.0);
    }
}
