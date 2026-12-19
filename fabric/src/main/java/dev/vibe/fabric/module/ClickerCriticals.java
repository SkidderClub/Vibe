package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Predicts whether a normal jump or fall offers a window for a critical. */
final class ClickerCriticals {
    private ClickerCriticals() { }

    static boolean eligible(LocalPlayer p) {
        return !p.getAbilities().flying && !p.isFallFlying() && !p.isNoGravity() && !p.isPassenger()
                && !p.isHandsBusy() && !MovementSupport.inLiquid(p) && !p.onClimbable() && !MovementSupport.inWeb(p)
                && !p.hasEffect(MobEffects.BLINDNESS) && !p.hasEffect(MobEffects.LEVITATION)
                && !p.hasEffect(MobEffects.SLOW_FALLING) && !VibeFabric.MODULES.movement.fly.module.active();
    }

    static boolean criticalNow(LocalPlayer p, double charge) {
        return eligible(p) && !p.onGround() && p.fallDistance > 0 && !p.isSprinting() && charge > .9;
    }

    static boolean waiting(Minecraft client, String mode, double charge, double millisUntilReady) {
        var p = client.player;
        if (mode.equals("None")) return false;
        if (mode.equals("Always")) return !criticalNow(p, charge);
        if (!eligible(p)) return false;
        boolean jumping = client.options.keyJump.isDown() || p.input.keyPresses.jump();
        if (p.onGround() && !jumping) return false;
        if (!p.onGround() && p.getDeltaMovement().y <= 0 && p.fallDistance > 0 && charge > .9) return false;

        // Simulate the player's collision box without moving the real player. A low ceiling or
        // imminent landing must not hold Smart attacks waiting for an impossible critical.
        Vec3 motion = p.getDeltaMovement();
        if (p.onGround()) motion = new Vec3(motion.x,
                p.getAttributeValue(Attributes.JUMP_STRENGTH) + p.getJumpBoostPower(), motion.z);
        var box = p.getBoundingBox();
        double fallen = p.onGround() ? 0 : p.fallDistance;
        double tickMillis = client.level.tickRateManager().millisecondsPerTick()
                / VibeFabric.MODULES.world.effectiveTimerSpeed();
        int readyTick = (int)Math.ceil(millisUntilReady / tickMillis);
        for (int tick = 1; tick <= Math.min(80, Math.max(12, readyTick + 6)); tick++) {
            if (!MovementSupport.loaded(client.level, box.expandTowards(motion))) return false;
            Vec3 moved = Entity.collideBoundingBox(p, motion, box, client.level, java.util.List.of());
            if (motion.y < 0 && moved.y > motion.y + 1e-7) return false;
            if (tick >= readyTick && moved.y < 0 && fallen > 0) return true;
            box = box.move(moved);
            fallen = moved.y < 0 ? fallen - moved.y : 0;
            double vertical = moved.y != motion.y ? 0 : motion.y;
            motion = new Vec3(moved.x * .91, (vertical - p.getGravity()) * .98, moved.z * .91);
        }
        return false;
    }
}
