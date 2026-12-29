package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;

/** Runs the time of every particle slower or faster and can surround it with a glow. */
public final class ParticleModifier {
    private final Option speed = Option.decimal("Particle Speed", .6, .05, 1.5, .05);
    private final Option glow = Option.toggle("N an o Glow", false);
    public final Module module = VisualModules.visual("Particle Modifier", "Slow down particles and let them glow", speed, glow);

    public double speed() { return speed.decimal(); }
    public boolean glowing() { return module.active() && glow.on(); }

    /** The own time of a particle, counted in its ticks. */
    public interface Clock {
        void vibe$advance(double ticks);
        /** Brings the particle to a time between two game ticks and returns how far its current tick has come. */
        float vibe$catchUp(double ahead);
    }
}
