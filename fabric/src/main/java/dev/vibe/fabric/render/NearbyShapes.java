package dev.vibe.fabric.render;

import dev.vibe.fabric.module.VisualModules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

/** Builds a replacement near the player while the last complete scan stays visible. */
final class NearbyShapes {
    private static final Direction[] DIRECTIONS = Direction.values();
    private final Scan tracked = new Scan(false), collision = new Scan(true);
    private String selection = "";
    private Set<Block> blocks = Set.of();

    List<Shape> blocks() { return tracked.visible; }
    List<Shape> collision() { return collision.visible; }

    void clear() {
        tracked.reset();
        collision.reset();
    }

    void tick(ClientLevel level, BlockPos center, VisualModules options) {
        String next = options.blockList.value();
        if (!next.equals(selection)) {
            selection = next;
            var parsed = new HashSet<Block>();
            for (String id : selection.split(",")) {
                Identifier key = Identifier.tryParse(id.trim());
                if (key != null) BuiltInRegistries.BLOCK.getOptional(key).ifPresent(parsed::add);
            }
            blocks = Set.copyOf(parsed);
            tracked.reset();
        }
        tracked.update(level, center, options.blockRange.number(), blocks, options.blockExposed.on(), options.blocks.active() && !blocks.isEmpty());
        collision.update(level, center, options.collisionRange.number(), Set.of(), false, options.collisions.active());
    }

    static boolean exposedToAir(ClientLevel level, BlockPos pos) {
        for (var side : DIRECTIONS) {
            var adjacent = pos.relative(side);
            if (level.hasChunkAt(adjacent) && level.getBlockState(adjacent).isAir()) return true;
        }
        return false;
    }

    record Shape(AABB bounds, int color, int mask, Identifier id, BlockPos pos, net.minecraft.world.phys.Vec3 center) {
        boolean exposed(Direction face) { return (mask & 1 << face.ordinal()) != 0; }
    }

    private static final class Scan {
        private final boolean collision;
        private BlockPos origin;
        private int range, searchHeight, cursor, refresh;
        private boolean scanning, exposedOnly;
        private List<Shape> visible = List.of();
        private final List<Shape> pending = new ArrayList<>();
        Scan(boolean collision) { this.collision = collision; }

        void reset() {
            if (origin != null || !visible.isEmpty()) {
                origin = null;
                scanning = false;
                visible = List.of();
                pending.clear();
            }
        }

        void update(ClientLevel level, BlockPos center, int radius, Set<Block> blocks, boolean onlyAirExposed, boolean enabled) {
            if (!enabled) { reset(); return; }
            if (exposedOnly != onlyAirExposed) reset();
            exposedOnly = onlyAirExposed;
            if (origin == null || radius != range || origin.distSqr(center) > 36
                    || !scanning && refresh-- <= 0) {
                range = radius;
                searchHeight = collision ? Math.min(4, radius) : Math.min(radius, 18);
                origin = center.immutable();
                cursor = 0;
                scanning = true;
                pending.clear();
            }
            if (!scanning) return;
            int width = range * 2 + 1;
            var pos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < (collision ? 1024 : 4096) && cursor < volume(); i++, cursor++) {
                int dx = cursor % width - range, dz = cursor / width % width - range;
                int dy = cursor / (width * width) - searchHeight;
                if (dx * dx + dz * dz + dy * dy > range * range) continue;
                pos.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                if (pos.getY() < level.getMinY() || pos.getY() > level.getMaxY()) continue;
                var chunk = level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                var state = chunk.getBlockState(pos);
                if (state.isAir() || !collision && !blocks.contains(state.getBlock())) continue;
                if (exposedOnly && !exposedToAir(level, pos)) continue;
                var shape = collision ? state.getCollisionShape(level, pos) : state.getShape(level, pos);
                if (shape.isEmpty()) {
                    if (collision) continue;
                    shape = Shapes.block();
                }
                int exposed = 63;
                if (collision) {
                    for (Direction side : DIRECTIONS) {
                        var neighbor = pos.relative(side);
                        var other = level.getBlockState(neighbor).getCollisionShape(level, neighbor);
                        if (!other.isEmpty() && Shapes.blockOccludes(shape, other, side)) exposed &= ~(1 << side.ordinal());
                    }
                    if (exposed == 0) continue;
                }
                int color = collision ? 0 : state.getMapColor(level, pos).col;
                var block = collision ? null : pos.immutable();
                var id = collision ? null : BuiltInRegistries.BLOCK.getKey(state.getBlock());
                var centerPoint = collision ? null : net.minecraft.world.phys.Vec3.atCenterOf(pos);
                for (AABB cell : shape.toAabbs()) {
                    pending.add(new Shape(cell.move(pos), color, exposed, id, block, centerPoint));
                    centerPoint = null;
                    if (pending.size() >= (collision ? 540 : 320)) break;
                }
                if (pending.size() >= (collision ? 540 : 320)) { cursor = volume(); break; }
            }
            if (cursor >= volume()) {
                scanning = false;
                visible = List.copyOf(pending);
                refresh = 28;
            }
        }

        int volume() { return (range * 2 + 1) * (range * 2 + 1) * (searchHeight * 2 + 1); }
    }
}
