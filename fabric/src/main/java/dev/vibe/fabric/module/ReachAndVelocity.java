package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's ReachModule and VelocityModule. */
public final class ReachAndVelocity {
    // Reach
    public final Option reachExtension = Option.range("Reach Extension", 0.20, 0.20, 0.0, 3.0, 0.05);
    public final Option blockReachExtension = Option.range("Block Reach Extension", 0.0, 0.0, 0.0, 3.0, 0.05);
    public final Module reach = Modules.toggle("Reach", "Combat",
            "Adjust the client mouse-over reach for entities and blocks", false,
            reachExtension, blockReachExtension);

    // Velocity
    public final Option velocityModes = Option.multi("Modes",
            List.of("Normal", "Jump", "AACReverse", "Cancel", "Intave14"), List.of("Normal"));
    public final Option horizontal = Option.number("Horizontal", 0, -100, 100, 1)
            .when(() -> velocityModes.selected("Normal"));
    public final Option vertical = Option.number("Vertical", 0, -100, 100, 1)
            .when(() -> velocityModes.selected("Normal"));
    public final Option reverseStrength = Option.decimal("Reverse Strength", 1.0, 0.1, 1.0, 0.05)
            .when(() -> velocityModes.selected("AACReverse"));
    public final Option intaveExplosions = Option.toggle("Explosions", false)
            .when(() -> velocityModes.selected("Intave14"));
    public final Option onlyPlayerDamage = Option.toggle("Only Player Damage", true);
    public final Module velocity = Modules.toggle("Velocity", "Combat",
            "Reduce received knockback", false,
            velocityModes, horizontal, vertical, reverseStrength, intaveExplosions, onlyPlayerDamage);

    private long nextReachSample;
    private double activeReach;
    private double activeBlockReach;
    private boolean velocityInput;
    private boolean intaveReduceNext;

    public void tick(Minecraft client) {
        long now = System.nanoTime() / 1_000_000L;
        if (reach.active() && client.player != null && client.level != null && client.gui.screen() == null) {
            if (now >= nextReachSample) {
                activeReach = sample(reachExtension);
                activeBlockReach = sample(blockReachExtension);
                nextReachSample = now + 150L;
            }
        } else {
            activeReach = 0.0;
            activeBlockReach = 0.0;
        }

        LocalPlayer p = client.player;
        if (!velocity.active() || p == null || !p.isAlive()) {
            velocityInput = false;
            intaveReduceNext = false;
            return;
        }
        if (velocityModes.selected("AACReverse") && velocityInput) {
            if (p.hurtTime > 0 && !p.onGround() && !MovementSupport.inWeb(p) && !MovementSupport.inLiquid(p)) {
                MovementSupport.strafe(p, MovementSupport.horizontalSpeed(p) * reverseStrength.decimal());
            } else if (p.hurtTime == 0) {
                velocityInput = false;
            }
        }
        if (velocityModes.selected("Intave14") && intaveReduceNext) {
            intaveReduceNext = false;
            if (!p.isPassenger() && p.hurtTime > 0) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x * 0.6, v.y, v.z * 0.6);
            }
        }
    }

    public void input(LocalPlayer player) {
        if (!velocity.active() || !velocityModes.selected("Jump") || player == null) return;
        if (player.hurtTime >= 8 && player.onGround() && !MovementSupport.inLiquid(player)) {
            Input keys = player.input.keyPresses;
            player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(),
                    true, keys.shift(), keys.sprint());
        }
    }

    public double entityReach(double vanilla) {
        return reach.active() ? vanilla + activeReach : vanilla;
    }

    public double blockReach(double vanilla) {
        return reach.active() ? vanilla + activeBlockReach : vanilla;
    }

    /** Returns null to cancel the velocity packet, or the packet (possibly scaled) to apply. */
    public ClientboundSetEntityMotionPacket filterVelocity(Minecraft client, ClientboundSetEntityMotionPacket packet) {
        if (!velocity.active() || client.player == null) return packet;
        if (onlyPlayerDamage.on() && packet.id() != client.player.getId()) return packet;
        if (packet.id() != client.player.getId()) return packet;
        if (velocityModes.selected("Cancel")) return null;
        if (velocityModes.selected("Intave14")) {
            intaveReduceNext = true;
            return null;
        }
        if (velocityModes.selected("AACReverse")) {
            velocityInput = true;
            return packet;
        }
        if (!velocityModes.selected("Normal")) return packet;
        double h = horizontal.number() / 100.0;
        double v = vertical.number() / 100.0;
        if (h == 0.0 && v == 0.0) return null;
        Vec3 m = packet.movement();
        return new ClientboundSetEntityMotionPacket(packet.id(), new Vec3(m.x * h, m.y * v, m.z * h));
    }

    public boolean cancelExplosion() {
        return velocity.active() && (velocityModes.selected("Cancel")
                || velocityModes.selected("Intave14") && intaveExplosions.on());
    }

    private static double sample(Option range) {
        double lo = range.lower(), hi = range.upper();
        return hi <= lo ? lo : lo + ThreadLocalRandom.current().nextDouble() * (hi - lo);
    }
}
