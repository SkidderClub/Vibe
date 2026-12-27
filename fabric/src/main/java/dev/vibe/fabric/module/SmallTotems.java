package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.player.ItemActivation;

/** Size and duration of the totem that flies across the screen when it saves the player. */
public final class SmallTotems {
    public final Option size = Option.number("Size (%)", 40, 10, 100, 1);
    public final Option speed = Option.decimal("Speed", 1, .25, 4, .05);
    public final Module module = VisualModules.visual("Small Totems", "Shrink the totem animation after a pop", size, speed);
    private float length = ItemActivation.ANIMATION_LENGTH;

    /** Ticks for a new animation. It keeps its duration when the settings change. */
    public int start() {
        length = ItemActivation.ANIMATION_LENGTH / (module.active() ? (float)speed.decimal() : 1);
        return ticks();
    }

    private int ticks() { return (int)Math.ceil(length); }

    public float progress(int left, float partial) { return Math.min(1, (ticks() - left + partial) / length); }

    public float scale() { return module.active() ? size.number() / 100f : 1; }
}
