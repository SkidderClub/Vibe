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

/** Uses block collision boxes, including slabs/fences, without treating nearby players as walls. */
public final class WorldWalkTerrain implements WalkPathfinder.Terrain {
    private final Level world;
    private final boolean allowSwimming;
    /** Half the width and the height of whoever walks. */
    private final double half,tall;
    /** Companions also use blocks that are a little lower than a whole one, and stay off what hurts or hides them. */
    private final boolean companion;
    public WorldWalkTerrain(Level world, Entity player) { this(world,player,false); }
    public WorldWalkTerrain(Level world, Entity player,boolean allowSwimming) {
        this.world=world;this.allowSwimming=allowSwimming;companion=false;
        half=Math.max(.3,player.getBbWidth()*.5);tall=Math.max(1.8,player.getBbHeight());
    }
    WorldWalkTerrain(Level world,double half,double tall) {
        this.world=world;this.half=half;this.tall=tall;allowSwimming=companion=true;
    }

    @Override public boolean isSwimming(BlockPos feet) {
        return allowSwimming && (water(feet) || water(feet.below()) && !(companion && !Double.isNaN(support(feet))));
    }
    private boolean water(BlockPos pos) {
        return world.hasChunkAt(pos) && world.getBlockState(pos).getFluidState().is(FluidTags.WATER);
    }

    public boolean canStand(BlockPos feet) {
        return canStand(feet, standingY(feet));
    }
    /** Allows a bounded-search caller to reuse its cached support height. */
    public boolean canStand(BlockPos feet, double y) {
        if (!loadedAndSafe(feet.below()) || !loadedAndSafe(feet)) return false;
        return !Double.isNaN(y) && clear(body(feet,y));
    }
    public boolean canMove(BlockPos from, BlockPos to) {
        return canMove(from, to, standingY(from), standingY(to));
    }
    public boolean canMove(BlockPos from, BlockPos to, double fromY, double toY) {
        if(Double.isNaN(fromY))fromY=from.getY();
        boolean swimming=isSwimming(from);
        if(Double.isNaN(toY)||toY-fromY>(swimming&&isSwimming(to)?2:1.1)||fromY-toY>3)return false;
        double height = Math.max(fromY,toY);
        // Sweep at the raised height when jumping and check the entire descent.
        AABB start = body(from,height);
        AABB end = body(to,height);
        return clear(body(from,fromY).minmax(start))
                && clear(start.minmax(end)) && clear(end.minmax(body(to,toY)));
    }
    /** Check the real launch footprint, not the centre of the current grid cell. */
    public boolean canJumpFrom(AABB from,double x,double y,double z) {
        double rise=y-from.minY;
        if(!Double.isFinite(rise)||rise<=0||rise>1.25)return false;
        AABB raised=from.move(0,rise+.001,0);
        AABB landing=raised.move(x-(from.minX+from.maxX)*.5,0,z-(from.minZ+from.maxZ)*.5);
        return clear(from.minmax(raised))&&clear(raised.minmax(landing));
    }
    /** Nodes denote the block containing the feet; slabs may lift them by half a block. */
    public double standingY(BlockPos pos) {
        if (isSwimming(pos)) {
            BlockPos liquid=water(pos)?pos:pos.below();
            if (water(liquid.above())) return pos.getY();
            var state=world.getBlockState(liquid);
            double surface=liquid.getY()+state.getFluidState().getHeight(world,liquid);
            // Keep the feet immersed at the surface, rather than inventing
            // solid ground above the water. Flowing water uses its real level.
            return Math.max(liquid.getY(),surface-(companion?Math.min(.4,tall*.5):.4));
        }
        return support(pos);
    }
    /** The top of what lies under the feet, NaN if there is nothing. */
    private double support(BlockPos pos) {
        // Soul sand, honey, chests and beds end between half a block and a whole one.
        double top=companion?.999:.5;
        AABB support=new AABB(pos.getX()+.2,pos.getY()-.01,pos.getZ()+.2,
                pos.getX()+.8,pos.getY()+top+.01,pos.getZ()+.8);
        double result=Double.NaN;
        for(AABB collision:collisions(support))
            if(collision.maxY>=pos.getY() && collision.maxY<=pos.getY()+top)
                result=Double.isNaN(result)?collision.maxY:Math.max(result,collision.maxY);
        return result;
    }
    private AABB body(BlockPos pos,double y) {
        return new AABB(pos.getX()+.5-half,y+.001,pos.getZ()+.5-half,
                pos.getX()+.5+half,y+tall,pos.getZ()+.5+half);
    }
    private boolean clear(AABB box) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            if (!loadedAndSafe(pos)) return false;
        return collisions(box).isEmpty();
    }
    private boolean loadedAndSafe(BlockPos pos) {
        if (!world.hasChunkAt(pos)) return false;
        Block block = world.getBlockState(pos).getBlock();
        return (world.getFluidState(pos).isEmpty() || allowSwimming && water(pos))
                && block!=Blocks.FIRE && block!=Blocks.CACTUS && !(companion && (block==Blocks.SOUL_FIRE || block==Blocks.MAGMA_BLOCK
                || block==Blocks.CAMPFIRE || block==Blocks.SOUL_CAMPFIRE || block==Blocks.SWEET_BERRY_BUSH || block==Blocks.POWDER_SNOW
                || block==Blocks.COBWEB || block==Blocks.WITHER_ROSE));
    }
    private List<AABB> collisions(AABB box) {
        List<AABB> result = new ArrayList<>();
        // Shape implementations (stairs, panes, fences) inspect neighbouring blocks too.
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++)
            if (!world.hasChunkAt(BlockPos.containing((x == 0 ? box.minX - 1 : box.maxX + 1), box.minY,
                    (z == 0 ? box.minZ - 1 : box.maxZ + 1)))) return java.util.Collections.singletonList(box);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-1,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            // Unknown terrain is closed, not air. In particular standingY must never request a chunk.
            if (!world.hasChunkAt(pos)) return java.util.Collections.singletonList(box);
            var state=world.getBlockState(pos);
            for (AABB shape : state.getCollisionShape(world,pos).toAabbs()) {
                AABB block = shape.move(pos);
                if (block.intersects(box)) result.add(block);
            }
        }
        return result;
    }
}
