package dev.vibe.fabric.module;

import dev.vibe.fabric.companion.WalkPathfinder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Bounded walking route around a farm. It never drops onto farmland, since landing can trample it. */
final class FarmPath implements WalkPathfinder.Terrain {
    private static final int NODES_PER_TICK = 400, NODES = 8000;
    private static final long BUDGET_NANOS = 2_000_000L;

    private final ClientLevel level;
    private final LocalPlayer player;
    private final BlockPos start;
    private final WalkPathfinder.Search search;
    private List<Vec3> points;
    private int next;

    FarmPath(ClientLevel level, LocalPlayer player, BlockPos goal, int range, boolean jumps) {
        this.level = level;
        this.player = player;
        start = feet(player);
        search = new WalkPathfinder.Search(this, start, goal, range + 4, NODES, 12, jumps, 3, true);
    }

    /** Farmland is slightly lower than a full block, so the raw position lies inside the soil. */
    static BlockPos feet(LocalPlayer player) {
        return BlockPos.containing(player.getX(), player.getY() + .2, player.getZ());
    }

    /** Searches a little further. True once the route, possibly a partial one, is known. */
    boolean ready() {
        if (points != null) return true;
        search.advance(NODES_PER_TICK, System.nanoTime() + BUDGET_NANOS);
        if (!search.isDone()) return false;
        points = new ArrayList<>();
        for (BlockPos node : search.path()) points.add(Vec3.atBottomCenterOf(node));
        return true;
    }

    /** The point to walk towards, or null when the route has ended. */
    Vec3 waypoint() {
        while (next < points.size()) {
            Vec3 point = points.get(next);
            double x = point.x - player.getX(), z = point.z - player.getZ();
            if (x * x + z * z > .3 * .3 || Math.abs(point.y - player.getY()) > 1.1) return point;
            next++;
        }
        return null;
    }

    List<Vec3> remaining() {
        return points == null || next >= points.size() ? List.of() : points.subList(next, points.size());
    }

    @Override public boolean canStand(BlockPos feet) {
        if (!level.hasChunkAt(feet) || level.isOutsideBuildHeight(feet)) return false;
        var below = feet.below();
        var ground = level.getBlockState(below);
        if (ground.getCollisionShape(level, below).isEmpty() || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CACTUS)
                || ground.getBlock() instanceof CampfireBlock) return false;
        for (BlockPos body : new BlockPos[]{feet, feet.above()}) {
            var state = level.getBlockState(body);
            if (!state.getFluidState().isEmpty() || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.FIRE)
                    || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.COBWEB) || state.is(Blocks.POWDER_SNOW)) return false;
        }
        return room(feet);
    }

    @Override public boolean canMove(BlockPos from, BlockPos to) {
        if (to.getY() > from.getY()) return room(from.above());
        if (to.getY() == from.getY()) return true;
        return !(level.getBlockState(to.below()).getBlock() instanceof FarmlandBlock)
                && room(new BlockPos(to.getX(), from.getY(), to.getZ()));
    }

    private boolean room(BlockPos feet) {
        double half = Math.min(.45, player.getBbWidth() * .5 + .05);
        double x = feet.getX() + .5, y = feet.getY() + .01, z = feet.getZ() + .5;
        return level.noBlockCollision(player, new AABB(x - half, y, z - half, x + half, y + player.getBbHeight() - .01, z + half));
    }
}
