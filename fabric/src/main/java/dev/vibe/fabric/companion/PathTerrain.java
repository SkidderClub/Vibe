package dev.vibe.fabric.companion;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One-search geometry cache; discarded on every replan so block changes cannot accumulate. */
public final class PathTerrain implements WalkPathfinder.Terrain {
    private final WorldWalkTerrain terrain;
    private final java.util.function.Predicate<BlockPos> allowed;
    private final Level world;
    private final Entity player;
    private static final int CACHE_LIMIT = 32768;
    private final Map<BlockPos, Cell> cells = new HashMap<>();

    /** The ground for a companion of this size. */
    PathTerrain(Level world,double half,double tall) { terrain=new WorldWalkTerrain(world,half,tall);allowed=p->true;this.world=world;player=null; }
    public PathTerrain(Level world, Entity player,java.util.function.Predicate<BlockPos> allowed) { terrain = new WorldWalkTerrain(world, player,true);this.allowed=allowed;this.world=world;this.player=player; }
    @Override public boolean canStand(BlockPos feet) {
        return allowed.test(feet)&&cell(feet).standable;
    }

    @Override public boolean canMove(BlockPos from, BlockPos to) {
        return allowed.test(from)&&allowed.test(to)&&terrain.canMove(from, to, standingY(from), standingY(to));
    }

    public double standingY(BlockPos feet) {
        return cell(feet).height;
    }
    @Override public boolean isSwimming(BlockPos feet) { return cell(feet).swimming; }

    private Cell cell(BlockPos feet) {
        Cell value = cells.get(feet);
        if (value == null) {
            double height = terrain.standingY(feet);
            value = new Cell(terrain.canStand(feet, height), height,terrain.isSwimming(feet));
            if (cells.size() < CACHE_LIMIT) cells.put(feet, value);
        }
        return value;
    }

    private static final class Cell {
        final boolean standable,swimming;
        final double height;
        Cell(boolean standable, double height,boolean swimming) { this.standable = standable; this.height = height;this.swimming=swimming; }
    }

    /** Airborne actors route to the ground below them, not an invented platform in mid-air. */
    public BlockPos grounded(BlockPos feet) {
        for (int down = 0; down <= 3; down++) {
            BlockPos candidate = feet.below(down);
            if (canStand(candidate)) return candidate;
        }
        return null;
    }

    public BlockPos interactionGoal(Entity target) {
        BlockPos origin = target.blockPosition();
        BlockPos best = null;
        double bestCost = Double.POSITIVE_INFINITY;
        var aim = target.position().add(0, target.getBbHeight() * .65, 0);
        for (BlockPos candidate : BlockPos.betweenClosed(origin.offset(-2, -2, -2), origin.offset(2, 2, 2))) {
            BlockPos feet = candidate.immutable();
            if (!canStand(feet)) continue;
            var position = new net.minecraft.world.phys.Vec3(feet.getX() + .5, standingY(feet), feet.getZ() + .5);
            double distance = position.distanceToSqr(target.position());
            if (distance > 6.25) continue;
            double cost = player.position().distanceToSqr(position) + .05 * distance;
            if (cost >= bestCost) continue;
            var eyes = position.add(0, player.getEyeHeight(), 0);
            var hit = world.clip(new net.minecraft.world.level.ClipContext(eyes, aim,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            bestCost = cost;
            best = feet;
        }
        return best;
    }
}
