package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's TeleportModule: repeatable teleport to the looked-at block with 3D portal rings. */
public final class TeleportModule {
    public final Option mode = Option.choice("Mode", "Vanilla", "Vanilla");
    public final Option range = Option.number("Range", 64, 4, 96, 1);
    public final Option cooldown = Option.number("Cooldown (ms)", 400, 100, 2000, 50);
    public final Option effects = Option.toggle("Portal Animation", true);
    public final Option duration = Option.number("Portal Duration (ms)", 1000, 400, 2500, 50).when(effects::on);
    public final Option size = Option.decimal("Portal Size", 1.0, 0.5, 2.0, 0.05).when(effects::on);
    public final Option glow = Option.decimal("Portal Glow", 0.6, 0.0, 1.5, 0.05).when(effects::on);

    public final Module module = Modules.toggle("Teleport", "Movement",
            "Press the bound key to teleport onto the block in view", false,
            mode, range, cooldown, effects, duration, size, glow);

    private record Portal(Vec3 position, long bornMs, int durationMs, int color, float radius) { }

    private final List<Portal> portals = new ArrayList<>();
    private ClientLevel world;
    private long lastMs = -1;

    public void tick(Minecraft client) {
        if (world != client.level || client.player == null) {
            portals.clear();
            lastMs = -1;
            world = client.level;
        }
        long now = System.nanoTime() / 1_000_000L;
        portals.removeIf(p -> now - p.bornMs >= p.durationMs);
        if (module.active()) {
            try {
                activate(client);
            } finally {
                module.enabled().set("Off");
            }
        }
    }

    public boolean activate(Minecraft client) {
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (p == null || level == null || client.gui.screen() != null || !p.isAlive()) return false;
        if (VibeFabric.CAMERA.flying()) {
            say(p, "Leave Freecam before teleporting.");
            return false;
        }
        if (p.isPassenger()) {
            say(p, "Dismount before teleporting.");
            return false;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (lastMs >= 0 && now - lastMs < cooldown.number()) return false;
        Vec3 look = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
        BlockHitResult hit = MovementSupport.lookBlock(level, p, p.getEyePosition(), look, range.number());
        if (hit == null) {
            say(p, "No loaded block in view within " + range.number() + " blocks.");
            return false;
        }
        Vec3 dest = MovementSupport.landingAbove(level, p, hit.getBlockPos());
        if (dest == null) {
            say(p, "There is no clear landing space on that block.");
            return false;
        }
        if (p.position().distanceToSqr(dest) < 0.01) {
            say(p, "You are already on that block.");
            return false;
        }
        Vec3 from = p.position();
        // Minecraft 26.4 rejects more than one position packet per tick (receivedPositionThisTick);
        // let vanilla's single sendPosition() tick transmit the updated coordinates cleanly.
        p.setPos(dest.x, dest.y, dest.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.setOnGround(true);
        lastMs = now;
        if (effects.on()) {
            float radius = (float) (0.75 * size.decimal());
            portals.add(new Portal(from.add(0, 0.04, 0), now, duration.number(), 0xFF359DFF, radius));
            portals.add(new Portal(dest.add(0, 0.04, 0), now, duration.number(), 0xFFFF912D, radius));
            while (portals.size() > 8) portals.removeFirst();
        }
        say(p, "Teleported to " + hit.getBlockPos().getX() + ", "
                + String.format(Locale.ROOT, "%.2f", dest.y) + ", " + hit.getBlockPos().getZ() + ".");
        return true;
    }

    public void render() {
        if (!effects.on() || portals.isEmpty()) return;
        long now = System.nanoTime() / 1_000_000L;
        for (Portal portal : portals) {
            float progress = Math.max(0f, Math.min(1f, (now - portal.bornMs) / (float) portal.durationMs));
            float fade = 1f - progress;
            int alpha = Math.max(12, Math.min(255, Math.round(fade * 220f)));
            int color = (alpha << 24) | (portal.color & 0x00FFFFFF);
            float r = portal.radius * (0.4f + 0.6f * (float) Math.sin(Math.min(1f, progress * 3f) * Math.PI * 0.5));
            Gizmos.circle(portal.position, r, GizmoStyle.stroke(color, (float) (1.8 + glow.decimal() * 1.5)));
            Gizmos.circle(portal.position.add(0, 0.02, 0), r * 0.68f, GizmoStyle.stroke(color, 1.2f));
        }
    }

    private static void say(LocalPlayer player, String message) {
        player.sendSystemMessage(Component.literal("[Vibe] " + message));
    }
}
