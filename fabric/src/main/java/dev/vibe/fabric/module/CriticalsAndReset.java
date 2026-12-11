package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.combat.SprintResetCycle;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.Random;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;

/** Port of Legacy's CriticalsModule, WTapModule (W-Tab), and SprintResetModule. */
public final class CriticalsAndReset {
    // Criticals
    public final Option critMode = Option.choice("Mode", "NoGround", "NoGround", "Jump", "Rewound");
    public final Module criticals = Modules.toggle("Criticals", "Combat",
            "Controls NoGround, Jump and imported Rewound critical-hit modes", false, critMode);

    // W-Tab
    public final Option wtapChance = Option.number("Chance", 90, 0, 100, 1);
    public final Option wtapRelease = Option.number("Release Delay (ms)", 0, 0, 500, 1);
    public final Option wtapRepress = Option.number("Re-press Delay (ms)", 50, 0, 500, 1);
    public final Option wtapSelectHits = Option.toggle("Select Hits", true);
    public final Option wtapPlayersOnly = Option.toggle("Players Only", true);
    public final Module wtap = Modules.toggle("W-Tab", "Combat",
            "Release and re-press forward after a selected hit", false,
            wtapChance, wtapRelease, wtapRepress, wtapSelectHits, wtapPlayersOnly);

    // Sprint Reset
    public final Option resetMode = Option.choice("Mode", "WTap", "WTap", "Sneak", "NoStop");
    public final Option resetDelay = Option.decimal("Delay (ms)", 200.0, 0.0, 400.0, 0.5);
    public final Option resetDuration = Option.decimal("Stop Duration (ms)", 100.0, 50.0, 300.0, 0.5);
    public final Option resetRandomize = Option.toggle("Randomize", true);
    public final Option resetDamaged = Option.toggle("Damaged", false);
    public final Option resetWeapon = Option.toggle("Holding Weapon", false);
    public final Module sprintReset = Modules.toggle("Sprint Reset", "Combat",
            "Crab sprint reset with WTap, Sneak and NoStop", false,
            resetMode, resetDelay, resetDuration, resetRandomize, resetDamaged, resetWeapon);

    private final Random random = new Random();
    private final SprintResetCycle cycle = new SprintResetCycle(random);

    private String previousCritMode = "NoGround";
    private boolean critPrime = true;
    private int critAttackTicks;
    private boolean critSpoofNoGround;

    private long wtapReleaseAt = -1;
    private long wtapRepressAt = -1;
    private boolean wtapHoldingRelease;
    private int lastAttackTick = -1;

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        // Criticals state
        if (!critMode.value().equals(previousCritMode)) {
            previousCritMode = critMode.value();
            critPrime = critMode.value().equals("NoGround");
            critAttackTicks = 0;
        }
        if (critAttackTicks > 0) critAttackTicks--;
        critSpoofNoGround = criticals.active() && critMode.value().equals("NoGround") && critAllowed(client);
        if (!MovementSupport.playing(client)) {
            critAttackTicks = 0;
            critPrime = critMode.value().equals("NoGround");
        }

        // W-Tab timer
        long now = System.nanoTime() / 1_000_000L;
        if (!wtap.active() || p == null || !p.isAlive() || client.gui.screen() != null) {
            wtapReleaseAt = -1;
            wtapRepressAt = -1;
            wtapHoldingRelease = false;
        } else {
            if (wtapReleaseAt >= 0 && now >= wtapReleaseAt) {
                wtapReleaseAt = -1;
                wtapHoldingRelease = true;
                wtapRepressAt = now + wtapRepress.number();
            }
            if (wtapRepressAt >= 0 && now >= wtapRepressAt) {
                wtapRepressAt = -1;
                wtapHoldingRelease = false;
            }
        }

        // Sprint Reset cycle
        if (!sprintReset.active() || p == null || !p.isAlive() || client.gui.screen() != null) {
            cycle.reset();
            lastAttackTick = -1;
        } else {
            boolean weaponOk = !resetWeapon.on() || p.getMainHandItem().is(ItemTags.SWORDS);
            cycle.tick(System.nanoTime() / 1.0E9, p.tickCount, lastAttackTick, p.hurtTime, weaponOk,
                    (float) (resetDelay.decimal() / 50.0), (float) (resetDuration.decimal() / 50.0),
                    resetRandomize.on(), resetDamaged.on());
        }
    }

    public void onAttack(Minecraft client, Entity target) {
        LocalPlayer p = client.player;
        if (p == null || !(target instanceof LivingEntity living) || !living.isAlive()) return;
        lastAttackTick = p.tickCount;

        // Criticals
        if (criticals.active() && critAllowed(client)) {
            if (critMode.value().equals("Jump")) {
                critAttackTicks = 4;
            } else if (critMode.value().equals("Rewound") && p.onGround()) {
                // Keep within 26.4's one-position-packet-per-tick rule using a small vertical hop.
                var v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, 0.12, v.z);
                p.setOnGround(false);
            }
        }

        // W-Tab
        if (wtap.active() && wtapReleaseAt < 0 && wtapRepressAt < 0
                && (!wtapPlayersOnly.on() || living instanceof Player)
                && isPhysicalDown(client.options.keyUp)
                && random.nextDouble() * 100.0 <= wtapChance.number()) {
            if (!wtapSelectHits.on() || living.hurtTime <= 4) {
                wtapReleaseAt = System.nanoTime() / 1_000_000L + wtapRelease.number();
            }
        }
    }

    public void input(LocalPlayer p) {
        var client = Minecraft.getInstance();
        Input keys = p.input.keyPresses;
        boolean forward = keys.forward();
        boolean shift = keys.shift();
        boolean sprint = keys.sprint();
        boolean jump = keys.jump();

        // Criticals jump
        if (criticals.active() && !critMode.value().equals("Rewound") && critAllowed(client)
                && !shift && p.onGround()) {
            LivingEntity combatTarget = VibeFabric.MODULES.combat.currentTarget();
            boolean wants = critMode.value().equals("NoGround") ? critPrime
                    : critAttackTicks > 0 || combatTarget != null && CombatSupport.distanceToBox(p, combatTarget) <= 3.0;
            if (wants && p.level().noBlockCollision(p, p.getBoundingBox().move(0, 0.42, 0))) {
                jump = true;
                critPrime = false;
            }
        }

        // W-Tab release
        if (wtap.active() && wtapHoldingRelease) {
            forward = false;
        }

        // Sprint Reset stop
        if (sprintReset.active() && cycle.isStopping()) {
            String m = resetMode.value();
            if ("Sneak".equals(m)) shift = true;
            else if ("NoStop".equals(m)) sprint = false;
            else forward = false;
            p.setSprinting(false);
        }

        if (forward != keys.forward() || shift != keys.shift() || sprint != keys.sprint() || jump != keys.jump()) {
            p.input.keyPresses = new Input(forward, keys.backward(), keys.left(), keys.right(), jump, shift, sprint);
        }
    }

    public boolean overridePacketOnGround(boolean vanilla) {
        return critSpoofNoGround ? false : vanilla;
    }

    private boolean critAllowed(Minecraft client) {
        LocalPlayer p = client.player;
        return MovementSupport.controlling(client) && !p.getAbilities().flying
                && !VibeFabric.MODULES.movement.fly.module.active()
                && !MovementSupport.inLiquid(p) && !p.onClimbable() && !MovementSupport.inWeb(p)
                && !p.hasEffect(MobEffects.BLINDNESS) && !p.isUsingItem();
    }

    private static boolean isPhysicalDown(KeyMapping mapping) {
        var key = InputConstants.getKey(mapping.saveString());
        return !key.equals(InputConstants.UNKNOWN)
                && key.getType() == InputConstants.Type.KEYBOARD
                && InputConstants.isKeyDown(key.getValue());
    }
}
