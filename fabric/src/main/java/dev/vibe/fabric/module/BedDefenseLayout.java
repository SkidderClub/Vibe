package dev.vibe.fabric.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.level.block.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;

/** Bed-relative coordinates. The head is one block south of the foot in the editor. */
public final class BedDefenseLayout {
    public static final int RADIUS = 3;
    public static final int MAX_Y = 3;
    public static final BlockPos FOOT = BlockPos.ZERO;
    public static final BlockPos HEAD = new BlockPos(0, 0, 1);
    public static final String CUSTOM = "Custom";
    public static final List<String> PRESETS = Collections.unmodifiableList(Arrays.asList(
            "Wool", "Double Wool", "ThirtyVirus", "Butterfly", "Endstone and Wool",
            "Wood", "Glass", "Endstone", "Obsidian", "Water"));

    private BedDefenseLayout() { }

    public enum Material {
        WOOL("Wool", "wool_colored_white", 0xECEBF7),
        WOOD("Wood", "planks_oak", 0xECCC9C),
        GLASS("Glass", "glass", 0xA7E9F9),
        ENDSTONE("Endstone", "end_stone", 0xF5E9A9),
        OBSIDIAN("Obsidian", "obsidian", 0xC0A2EF),
        WATER("Water", "water_still", 0x4FAEF9);

        public final String label, texture;
        public final int tint;

        Material(String label, String texture, int tint) {
            this.label = label;
            this.texture = "minecraft:blocks/" + texture;
            this.tint = tint;
        }

        public boolean matches(ItemStack stack) {
            if (stack == null || stack.isEmpty()) return false;
            if (this == WATER) return stack.getItem() == Items.WATER_BUCKET;
            return stack.getItem() instanceof BlockItem && matches(((BlockItem)stack.getItem()).getBlock());
        }
        public boolean matches(Block block) {
            return switch (this) {
                case WOOL -> block.defaultBlockState().is(BlockTags.WOOL);
                case WOOD -> block.defaultBlockState().is(BlockTags.PLANKS) || block.defaultBlockState().is(BlockTags.LOGS);
                case GLASS -> block == Blocks.GLASS || block instanceof StainedGlassBlock;
                case ENDSTONE -> block == Blocks.END_STONE;
                case OBSIDIAN -> block == Blocks.OBSIDIAN;
                case WATER -> block == Blocks.WATER;
            };
        }

    }

    public static boolean inside(BlockPos cell) {
        return Math.abs((long)cell.getX()) <= RADIUS && cell.getZ() >= -RADIUS && cell.getZ() <= RADIUS + 1;
    }

    public static boolean editable(BlockPos cell) {
        return inside(cell) && cell.getY() >= 0 && cell.getY() <= MAX_Y && !bed(cell);
    }

    public static boolean bed(BlockPos cell) { return FOOT.equals(cell) || HEAD.equals(cell); }

    public static boolean roof(BlockPos cell) { return cell.getY() == 1 && bed(cell.below()); }

    public static BlockPos toWorld(BlockPos foot, Direction facing, BlockPos cell) {
        return foot.relative(facing, cell.getZ()).relative(facing.getCounterClockWise(), cell.getX()).above(cell.getY());
    }

    public static void edit(Map<BlockPos, Material> blocks, BlockPos cell, Material material,
                            boolean mirrorAcross, boolean mirrorLength) {
        if (!editable(cell)) return;
        set(blocks, cell, material);
        if (mirrorAcross) set(blocks, new BlockPos(-cell.getX(), cell.getY(), cell.getZ()), material);
        if (mirrorLength) set(blocks, new BlockPos(cell.getX(), cell.getY(), 1 - cell.getZ()), material);
        if (mirrorAcross && mirrorLength) set(blocks, new BlockPos(-cell.getX(), cell.getY(), 1 - cell.getZ()), material);
    }

    private static void set(Map<BlockPos, Material> blocks, BlockPos cell, Material material) {
        if (material == null) blocks.remove(cell);
        else blocks.put(cell, material);
    }

    public static Map<BlockPos, Material> preset(String name) {
        Map<BlockPos, Material> blocks = new LinkedHashMap<>();
        switch (name) {
            case "Double Wool":
                shell(blocks, 1, Material.WOOL);
                shell(blocks, 2, Material.WOOL);
                break;
            case "ThirtyVirus":
                shell(blocks, 1, Material.WOOD);
                edit(blocks, new BlockPos(0, 0, -2), Material.WOOD, false, true);
                edit(blocks, new BlockPos(0, 1, -1), Material.WOOD, false, true);
                edit(blocks, new BlockPos(2, 0, 0), Material.WOOL, true, true);
                edit(blocks, new BlockPos(1, 1, 0), Material.WOOL, true, true);
                edit(blocks, FOOT.above(2), Material.WOOL, false, true);
                break;
            case "Butterfly":
            case "Endstone and Wool":
                Material shell = name.equals("Butterfly") ? Material.GLASS : Material.WOOL;
                shell(blocks, 1, Material.ENDSTONE);
                shell(blocks, 2, shell);
                edit(blocks, new BlockPos(1, 0, -1), Material.ENDSTONE, true, true);
                edit(blocks, new BlockPos(0, 1, -2), shell, false, true);
                break;
            case "Water":
                blocks.put(HEAD.above(), Material.WATER);
                break;
            default:
                shell(blocks, 1, Material.valueOf(name.toUpperCase(Locale.ROOT)));
                break;
        }
        return blocks;
    }

    private static void shell(Map<BlockPos, Material> blocks, int layer, Material material) {
        for (int y = 0; y <= layer; y++) {
            for (int x = -layer; x <= layer; x++) for (int z = -layer; z <= layer + 1; z++) {
                int distance = Math.abs(x) + Math.max(0, Math.max(-z, z - 1)) + y;
                if (distance == layer) blocks.put(new BlockPos(x, y, z), material);
            }
        }
    }

    public static JsonObject encode(Map<BlockPos, Material> blocks) {
        JsonObject data = new JsonObject();
        blocks.forEach((cell, material) -> {
            if (editable(cell) && material != null) data.addProperty(
                    cell.getX() + "," + cell.getY() + "," + cell.getZ(), material.name());
        });
        return data;
    }

    public static Map<BlockPos, Material> decode(JsonObject data) {
        Map<BlockPos, Material> blocks = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : data.entrySet()) {
            String[] coordinates = entry.getKey().split(",");
            if (coordinates.length != 3 || !entry.getValue().isJsonPrimitive()) continue;
            try {
                BlockPos cell = new BlockPos(Integer.parseInt(coordinates[0]), Integer.parseInt(coordinates[1]), Integer.parseInt(coordinates[2]));
                if (editable(cell)) blocks.put(cell, Material.valueOf(entry.getValue().getAsString()));
            } catch (IllegalArgumentException ignored) {
                // Old or manually edited configs can contain unknown materials or positions.
            }
        }
        return blocks;
    }

    /** A bounded visual estimate. Flow cells are never sent to the placement planner. */
    public static Map<BlockPos, Integer> waterFlow(Map<BlockPos, Material> blocks) {
        Map<BlockPos, Integer> levels = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        blocks.forEach((cell, material) -> {
            if (material == Material.WATER) {
                levels.put(cell, 0);
                queue.add(cell);
            }
        });
        while (!queue.isEmpty()) {
            BlockPos cell = queue.removeFirst();
            int level = levels.get(cell);
            BlockPos below = cell.below();
            if (flowable(below, blocks)) {
                offer(levels, queue, below, 1);
            } else if (level < 7) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos next = cell.relative(side);
                    if (flowable(next, blocks)) offer(levels, queue, next, level + 1);
                }
            }
        }
        return levels;
    }

    private static boolean flowable(BlockPos cell, Map<BlockPos, Material> blocks) {
        return inside(cell) && cell.getY() >= 0 && !bed(cell) && !blocks.containsKey(cell);
    }

    private static void offer(Map<BlockPos, Integer> levels, ArrayDeque<BlockPos> queue, BlockPos cell, int level) {
        Integer previous = levels.get(cell);
        if (previous != null && previous <= level) return;
        levels.put(cell, level);
        queue.addLast(cell);
    }
}
