package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;

/** QOL's Border: marks where the player came close to the world border and flies up from there on a key press. */
public final class BorderClimb {
    public static final String FEATURE = "Border";
    private static final double RADIUS = 1;
    /** Blocks per tick, the same as Fly's default. */
    private static final double SPEED = .35;

    public final Option hotkey;
    public final Option color;
    private final ClientModules settings;
    private LocalPlayer owner;
    private BlockPos entry;
    private boolean climbing;

    BorderClimb(ClientModules settings, Option features) {
        this.settings = settings;
        hotkey = Option.action("Border Hotkey", InputConstants.UNKNOWN.getValue(), this::press)
                .when(() -> features.selected(FEATURE));
        color = Option.color("Border Highlight Color", "#FF4D6A").when(() -> features.selected(FEATURE));
    }

    /** The block where the player walked into the border area, or null outside of it. */
    public BlockPos entry() { return entry; }
    public boolean climbing() { return climbing; }

    private void press() {
        if (climbing) stop();
        else climbing = entry != null && settings.qolActive(FEATURE);
    }

    public void tick(Minecraft client) {
        var player = client.player;
        if (player != owner || player == null || !player.isAlive() || !settings.qolActive(FEATURE)) {
            if (climbing && player == owner) stop();
            climbing = false;
            entry = null;
            owner = player;
            return;
        }
        if (Math.abs(player.level().getWorldBorder().getDistanceToBorder(player)) > RADIUS) entry = null;
        else if (entry == null) entry = player.blockPosition();
        if (climbing) rise(player, SPEED);
    }

    /** The server set the player's position. */
    public void correction() { if (climbing) stop(); }

    private void stop() {
        climbing = false;
        if (owner != null) rise(owner, 0);
    }

    private static void rise(LocalPlayer player, double speed) {
        var motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, speed, motion.z);
    }

    public void render() {
        if (entry == null || !settings.qolActive(FEATURE)) return;
        int argb = color.argb();
        Gizmos.cuboid(new AABB(entry).deflate(.002), GizmoStyle.strokeAndFill(argb, 2, 0x50000000 | argb & 0xffffff)).setAlwaysOnTop();
    }
}
