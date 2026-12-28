package dev.vibe.fabric.module;

import dev.vibe.movement.parkour.ParkourCell;
import dev.vibe.movement.parkour.ParkourWorld;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Turns the blocks around a course into what the parkour search needs to know about them. */
public final class ParkourBlocks {
    private ParkourBlocks() { }

    public static ParkourWorld copy(BlockGetter level, CollisionContext player, BlockPos min, BlockPos max) {
        var world = new ParkourWorld(min.getX(), min.getY(), min.getZ(),
                max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
        Map<BlockState, ParkourCell> known = new IdentityHashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            // Bamboo and dripstone sit somewhere else in every block.
            FluidState fluid = state.getFluidState();
            ParkourCell cell = state.hasOffsetFunction() || state.getBlock() instanceof TrapDoorBlock ? cell(level, player, pos, state)
                    : known.computeIfAbsent(state, s -> cell(level, player, pos, s));
            if (fluid.is(FluidTags.WATER) && !cell.deadly()) {
                Vec3 flow = fluid.getFlow(level, pos);
                cell = cell.with(new ParkourCell.Water(fluid.getHeight(level, pos), flow.x, flow.y, flow.z));
            }
            world.set(pos.getX(), pos.getY(), pos.getZ(), cell);
        }
        return world;
    }

    private static ParkourCell cell(BlockGetter level, CollisionContext player, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.BUBBLE_COLUMN) || block instanceof BaseFireBlock || state.is(BlockTags.PORTALS)
                || state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE)) return ParkourCell.DEADLY;
        List<AABB> shapes = state.getCollisionShape(level, pos, player).toAabbs();
        double[] boxes = new double[shapes.size() * 6];
        for (int i = 0; i < shapes.size(); i++) {
            AABB box = shapes.get(i);
            boxes[i * 6] = box.minX; boxes[i * 6 + 1] = box.minY; boxes[i * 6 + 2] = box.minZ;
            boxes[i * 6 + 3] = box.maxX; boxes[i * 6 + 4] = box.maxY; boxes[i * 6 + 5] = box.maxZ;
        }
        return new ParkourCell(boxes, block.getFriction(), block.getSpeedFactor(), block.getJumpFactor(),
                state.is(BlockTags.SUPPRESSES_BOUNCE) ? 0 : block.getBounceRestitution(),
                state.is(BlockTags.CLIMBABLE) || block instanceof TrapDoorBlock && ladderHatch(level, pos, state),
                state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS) || block instanceof FenceGateBlock,
                block instanceof HoneyBlock, state.is(Blocks.SLIME_BLOCK), false, null);
    }

    private static boolean ladderHatch(BlockGetter level, BlockPos pos, BlockState state) {
        BlockState below = level.getBlockState(pos.below());
        return state.getValue(TrapDoorBlock.OPEN) && below.is(Blocks.LADDER)
                && below.getValue(LadderBlock.FACING) == state.getValue(TrapDoorBlock.FACING);
    }
}
