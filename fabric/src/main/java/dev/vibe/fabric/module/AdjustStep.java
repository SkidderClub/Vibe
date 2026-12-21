package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import java.util.ArrayList;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Legacy AdjustStep's collision paths, offsets and temporary timers. */
final class AdjustStep {
    private static final double[][] OFFSETS = {
            {.42, .753},
            {.42, .74998, 1.0008, 1.16, 1.23, 1.2},
            {.42, .78, .63, .51, .9, 1.21, 1.45, 1.43}
    };
    private static final double[] TIMERS = {.7, .35, .25};
    private static final double ADJUSTMENT = new java.util.Random().nextDouble();
    private LocalPlayer owner;
    private Vec3 origin;
    private long lastStep;
    private int timerTicks;
    private float prepared = .6f;

    void tick(LocalPlayer player) {
        prepared = .6f;
        if (owner != player) {
            reset();
            owner = player;
            lastStep = System.nanoTime() / 1_000_000;
        }
        if (timerTicks > 0 && --timerTicks == 0) VibeFabric.MODULES.world.clearTimerOverride("adjust-step");
    }

    float height() { return prepared; }

    void prepare(LocalPlayer player, Vec3 movement, float configured) {
        prepared = .6f;
        origin = null;
        if (player != owner || !player.onGround() || movement.y >= 0 || player.isPassenger()
                || player.isSpectator() || player.onClimbable() || MovementSupport.inLiquid(player)
                || System.nanoTime() / 1_000_000 - lastStep < 100
                || !ViaFabricProtocols.isLegacyJavaConnection(player.connection.getConnection())) return;
        var box = player.getBoundingBox();
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - .1, box.minZ),
                BlockPos.containing(box.maxX, box.minY - .1, box.maxZ))) {
            if (!player.level().getFluidState(pos).isEmpty()) return;
        }
        float maximum = Math.min(configured, 2);
        var swept = box.expandTowards(movement.x, maximum, movement.z);
        if (!MovementSupport.loaded((net.minecraft.client.multiplayer.ClientLevel)player.level(), swept)) return;
        var collisions = new ArrayList<VoxelShape>();
        player.level().getBlockCollisions(player, swept).forEach(collisions::add);
        double clippedX = Shapes.collide(Axis.X, box, collisions, movement.x);
        double clippedZ = Shapes.collide(Axis.Z, box.move(clippedX, 0, 0), collisions, movement.z);
        // Legacy compares a swept-up path with a straight-up path before landing.
        Vec3 first = path(box, movement, maximum, collisions, true);
        Vec3 second = path(box, movement, maximum, collisions, false);
        Vec3 best = first.horizontalDistanceSqr() >= second.horizontalDistanceSqr() ? first : second;
        if (clippedX * clippedX + clippedZ * clippedZ >= best.horizontalDistanceSqr()) return;
        double landing = Shapes.collide(Axis.Y, box.move(best), collisions, -best.y);
        double actual = best.y + landing;
        if (actual > .6001 && actual <= 2.0001) {
            prepared = maximum;
            origin = player.position();
        }
    }

    private static Vec3 path(AABB box, Vec3 motion, float maximum, java.util.List<VoxelShape> collisions, boolean swept) {
        double y = Shapes.collide(Axis.Y, swept ? box.expandTowards(motion.x, 0, motion.z) : box, collisions, maximum);
        box = box.move(0, y, 0);
        double x = Shapes.collide(Axis.X, box, collisions, motion.x);
        double z = Shapes.collide(Axis.Z, box.move(x, 0, 0), collisions, motion.z);
        return new Vec3(x, y, z);
    }

    void confirm(LocalPlayer player) {
        Vec3 start = origin;
        float attempted = prepared;
        prepared = .6f;
        origin = null;
        if (start == null || player != owner) return;
        double actual = player.getY() - start.y;
        if (actual <= .6001 || actual > attempted + .0001) return;
        int index = actual <= 1.0001 ? 0 : actual <= 1.5001 ? 1 : 2;
        for (int i = 0; i < OFFSETS[index].length; i++) {
            float offset = (float)(OFFSETS[index][i] + (i == 0 ? 0 : .0003000000142492354 * ADJUSTMENT));
            player.connection.send(new ServerboundMovePlayerPacket.Pos(start.x, start.y + offset, start.z, false, false));
        }
        var server = net.minecraft.client.Minecraft.getInstance().getCurrentServer();
        String host = server == null ? "" : server.ip.toLowerCase(java.util.Locale.ROOT).split(":", 2)[0];
        timerTicks = host.equals("hypixel.net") || host.endsWith(".hypixel.net") ? 1 : 3;
        VibeFabric.MODULES.world.setTimerOverride("adjust-step", TIMERS[index]);
        lastStep = System.nanoTime() / 1_000_000;
    }

    void reset() {
        owner = null;
        origin = null;
        prepared = .6f;
        timerTicks = 0;
        VibeFabric.MODULES.world.clearTimerOverride("adjust-step");
    }
}
