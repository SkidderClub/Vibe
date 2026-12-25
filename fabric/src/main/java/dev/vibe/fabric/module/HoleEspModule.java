package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Marks one and two block holes whose floor and walls survive crystal explosions. */
public final class HoleEspModule {
    private static final int SCAN_TICKS = 4;
    /** Obsidian, netherite and similar blocks. Crystals can't break anything at or above this. */
    private static final float BLAST_PROOF = 600;

    /** The lowest cells of a hole. Bedrock only when nothing around it can be mined. */
    public record Hole(AABB cells, boolean bedrock) { }

    public final Option range = Option.number("Range", 10, 2, 24, 1);
    public final Option vertical = Option.number("Vertical Range", 5, 1, 12, 1);
    public final Option bedrock = Option.toggle("Bedrock Holes", true);
    public final Option bedrockColor = Option.color("Bedrock Color", "#5CF08A").when(bedrock::on);
    public final Option obsidian = Option.toggle("Obsidian Holes", true);
    public final Option obsidianColor = Option.color("Obsidian Color", "#B56CFF").when(obsidian::on);
    public final Option doubles = Option.toggle("Double Holes", true);
    public final Option hideOwn = Option.toggle("Hide Own Hole", false);
    public final Option height = Option.decimal("Box Height", .2, .05, 1, .05);
    public final Option fade = Option.toggle("Fade With Distance", true);
    private final VisualModules.Paint paint = new VisualModules.Paint("Hole ESP", "", "White", true, "Crystal PVP");
    public final Module module;

    private List<Hole> holes = List.of();
    private int nextScan;

    public HoleEspModule() {
        paint.style.set("Both");
        module = Modules.toggle("Hole ESP", "Crystal PVP", "Marks nearby holes that are safe from crystals", false,
                range, vertical, bedrock, bedrockColor, obsidian, obsidianColor, doubles, hideOwn, height, fade,
                paint.style, paint.throughWalls, paint.width, paint.opacity);
    }

    public List<Hole> holes() { return holes; }

    public void tick(Minecraft client) {
        if (!module.active() || client.player == null || client.level == null) {
            holes = List.of();
            nextScan = 0;
            return;
        }
        if (nextScan-- > 0) return;
        nextScan = SCAN_TICKS;
        holes = find(client.level, client.player.blockPosition());
    }

    private List<Hole> find(Level level, BlockPos center) {
        var found = new ArrayList<Hole>();
        int r = range.number(), v = vertical.number();
        for (BlockPos cell : BlockPos.betweenClosed(center.offset(-r, -v, -r), center.offset(r, v, r))) {
            // The floor rules out nearly every cell, so check it first.
            if (strength(level, cell.below()) == 0 || !open(level, cell)) continue;
            add(found, level, cell.immutable(), null);
            if (!doubles.on()) continue;
            add(found, level, cell.immutable(), Direction.EAST);
            add(found, level, cell.immutable(), Direction.SOUTH);
        }
        return List.copyOf(found);
    }

    private void add(List<Hole> found, Level level, BlockPos cell, Direction second) {
        int weakest = walls(level, cell, second);
        AABB cells = new AABB(cell);
        if (second != null && weakest > 0) {
            BlockPos other = cell.relative(second);
            if (!open(level, other)) return;
            weakest = Math.min(weakest, walls(level, other, second.getOpposite()));
            cells = cells.minmax(new AABB(other));
        }
        if (weakest > 0 && (weakest == 2 ? bedrock : obsidian).on()) found.add(new Hole(cells, weakest == 2));
    }

    /** The weakest of the floor and the walls, leaving out the side that opens into the other half. */
    private static int walls(Level level, BlockPos cell, Direction open) {
        int weakest = strength(level, cell.below());
        for (Direction side : Direction.Plane.HORIZONTAL)
            if (side != open && weakest > 0) weakest = Math.min(weakest, strength(level, cell.relative(side)));
        return weakest;
    }

    /** 2 for bedrock, 1 for blocks that survive explosions but can be mined, 0 for everything else. */
    private static int strength(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(Blocks.BEDROCK)) return 2;
        return state.getBlock().getExplosionResistance() >= BLAST_PROOF && state.isCollisionShapeFullBlock(level, pos) ? 1 : 0;
    }

    /** A player has to fit inside and drop in from above. */
    private static boolean open(Level level, BlockPos cell) {
        for (int y = 0; y < 3; y++) {
            BlockPos pos = cell.above(y);
            var state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty()) return false;
        }
        return true;
    }

    public void render(Minecraft client) {
        if (!module.active() || client.player == null) return;
        for (Hole hole : holes) {
            AABB cells = hole.cells();
            if (hideOwn.on() && cells.contains(client.player.position().add(0, .1, 0))) continue;
            int color = (hole.bedrock() ? bedrockColor : obsidianColor).argb();
            if (fade.on()) {
                double distance = cells.getCenter().distanceTo(client.player.position());
                int alpha = (int)(255 * Math.clamp(1.2 - distance / (range.number() + 1), .15, 1));
                color = alpha << 24 | color & 0xffffff;
            }
            var box = new AABB(cells.minX, cells.minY, cells.minZ, cells.maxX, cells.minY + height.decimal(), cells.maxZ).deflate(.002);
            var gizmo = Gizmos.cuboid(box, paint.gizmo(color));
            if (paint.throughWalls.on()) gizmo.setAlwaysOnTop();
        }
    }
}