package dev.vibe.fabric.extension;

import net.minecraft.world.entity.LivingEntity;

/** An aura that shares targets with Vibe and never runs beside KillAura. */
public interface AuraProvider {
    boolean active();
    LivingEntity target();
    void disable();
}
