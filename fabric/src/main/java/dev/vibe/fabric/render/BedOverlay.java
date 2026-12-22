package dev.vibe.fabric.render;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.BedColors;
import dev.vibe.fabric.module.BedDefenseLayout.Material;
import dev.vibe.fabric.module.BedEspSettings;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

final class BedOverlay {
    private static final BedEspSettings S = VibeFabric.MODULES.visuals.bedEsp;
    private static final Material[] MATERIALS = {Material.OBSIDIAN, Material.WOOD, Material.GLASS, Material.ENDSTONE};
    private final Map<BlockPos, Integer> beds = new HashMap<>();
    private final Map<BlockPos, String> defense = new HashMap<>();
    private final ArrayDeque<BlockPos> pending = new ArrayDeque<>();
    private int refresh;

    void clear() {
        beds.clear();
        defense.clear();
        pending.clear();
        refresh = 0;
    }

    void changed(BlockPos pos, BlockState before, BlockState after) {
        if (!S.module.active()) return;
        if (isFoot(after)) beds.putIfAbsent(pos.immutable(), 0);
        else if (isFoot(before)) beds.remove(pos);
    }

    private static boolean isFoot(BlockState state) {
        return state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.FOOT;
    }

    void tick(Minecraft client) {
        if (!S.module.active()) { clear(); return; }
        var level = client.level;
        var center = client.player.blockPosition();
        if (pending.isEmpty() && refresh <= 0) {
            int radius = client.options.getEffectiveRenderDistance() + 2;
            if (!S.isUnlimited()) radius = Math.min(radius, 1 + S.getViewDistance().getInt() / 16);
            List<BlockPos> chunks = new ArrayList<>();
            for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++)
                chunks.add(new BlockPos(x, 0, z));
            chunks.sort(Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
            for (var offset : chunks) pending.add(new BlockPos((center.getX() >> 4) + offset.getX(), 0, (center.getZ() >> 4) + offset.getZ()));
        }
        for (int i = 0; i < 8 && !pending.isEmpty(); i++) {
            var c = pending.remove();
            var chunk = level.getChunkSource().getChunk(c.getX(), c.getZ(), ChunkStatus.FULL, false);
            if (chunk != null) chunk.findBlocks(BedOverlay::isFoot,
                    (p, state) -> beds.putIfAbsent(p.immutable(), 0));
        }
        if (--refresh > 0) return;
        refresh = 8;
        beds.keySet().removeIf(p -> !level.hasChunkAt(p) || !isFoot(level.getBlockState(p)));
        defense.clear();
        for (var entry : beds.entrySet()) {
            var foot = entry.getKey();
            if (S.distanceAlpha(client.player.position().distanceTo(Vec3.atCenterOf(foot))) <= 0) continue;
            if (S.getColorMode().is("Wool")) entry.setValue(BedColors.nearest(level, foot));
            var head = foot.relative(level.getBlockState(foot).getValue(BedBlock.FACING));
            for (var pos : BlockPos.betweenClosed(new BlockPos(Math.min(foot.getX(), head.getX()) - 5, foot.getY(), Math.min(foot.getZ(), head.getZ()) - 5),
                    new BlockPos(Math.max(foot.getX(), head.getX()) + 5, foot.getY() + 6, Math.max(foot.getZ(), head.getZ()) + 5))) {
                if (!level.hasChunkAt(pos)) continue;
                var block = level.getBlockState(pos).getBlock();
                for (Material m : MATERIALS) if (m.matches(block) && S.getHighlights().isSelected(m.label)) {
                    defense.put(pos.immutable(), m.label);
                    break;
                }
            }
        }
    }

    void draw(Minecraft client) {
        var world = client.level;
        beds.forEach((foot, wool) -> {
            if (!world.hasChunkAt(foot)) return;
            var state = world.getBlockState(foot);
            if (!isFoot(state)) return;
            var head = foot.relative(state.getValue(BedBlock.FACING));
            int rgb = wool == 0 ? 0xff4fa3ff : wool;
            boolean custom = S.getColorMode().is("Custom");
            int edge = custom ? S.getBedOutline().getArgb() : S.getWoolOutline().isEnabled() ? rgb : 0;
            int fill = custom ? S.getBedFill().getArgb() : (S.getWoolAlpha().getInt() << 24) | (rgb & 0xffffff);
            if (S.glow.isEnabled()) {
                float alpha = S.distanceAlpha(client.player.position().distanceTo(Vec3.atCenterOf(foot)));
                if (alpha <= 0) return;
                var shape = state.getShape(world, foot);
                var headState = world.getBlockState(head);
                if (headState.is(state.getBlock()) && headState.getValue(BedBlock.PART) == BedPart.HEAD
                        && headState.getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING)) {
                    var headShape = headState.getShape(world, head).move(head.getX() - foot.getX(),
                            head.getY() - foot.getY(), head.getZ() - foot.getZ());
                    shape = Shapes.or(shape, headShape);
                }
                int glow = VisualWorld.alpha(custom ? edge : rgb, alpha);
                NanoGlow.outline(shape, foot, glow, glow, S.getLineWidth().getFloat(), false);
                edge = 0;
            }
            box(client, foot, new AABB(foot).minmax(new AABB(head)).deflate(.02).contract(0, .4, 0), edge, fill);
        });
        defense.forEach((p, type) -> {
            if (world.hasChunkAt(p) && !world.getBlockState(p).isAir())
                box(client, p, new AABB(p).deflate(.02), S.getOutline(type).getArgb(), S.getFill(type).getArgb());
        });
    }

    private void box(Minecraft client, BlockPos pos, AABB bounds, int edge, int fill) {
        float alpha = S.distanceAlpha(client.player.position().distanceTo(Vec3.atCenterOf(pos)));
        if (alpha > 0) Gizmos.cuboid(bounds, GizmoStyle.strokeAndFill(VisualWorld.alpha(edge, alpha),
                S.getLineWidth().getFloat(), VisualWorld.alpha(fill, alpha))).setAlwaysOnTop();
    }
}
