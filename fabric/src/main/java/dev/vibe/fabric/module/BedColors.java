package dev.vibe.fabric.module;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;

public final class BedColors {
    private static final int[] COLORS = {0xFFF9F9F9,0xFFF9801D,0xFFC74EBD,0xFF3AB3DA,0xFFFED83D,0xFF80C71F,0xFFF38BAA,0xFF474F52,0xFF9D9D97,0xFF169C9C,0xFF8932B8,0xFF3C44AA,0xFF835432,0xFF5E7C16,0xFFB02E26,0xFF1D1D21};
    private static final List<BlockPos> OFFSETS = new ArrayList<>();
    private static final java.util.Map<net.minecraft.world.level.block.Block, Integer> WOOL = new java.util.IdentityHashMap<>();
    static {
        for (int x = -6; x <= 6; x++) for (int y = -3; y <= 3; y++) for (int z = -6; z <= 6; z++)
            OFFSETS.add(new BlockPos(x, y, z));
        OFFSETS.sort(Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
        for (var dye : DyeColor.values()) {
            var id = net.minecraft.resources.Identifier.withDefaultNamespace(dye.getName() + "_wool");
            WOOL.put(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(id), COLORS[dye.ordinal()]);
        }
    }

    public static int nearest(ClientLevel world, BlockPos foot) {
        for (var offset : OFFSETS) {
            var p = foot.offset(offset);
            if (!world.hasChunkAt(p)) continue;
            Integer rgb = WOOL.get(world.getBlockState(p).getBlock());
            if (rgb != null) return rgb;
        }
        return 0;
    }

    static int of(DyeColor color) { return COLORS[color.ordinal()]; }

    static int fromLegacyNameColor(int rgb) {
        if (rgb == 0) return 0;
        DyeColor dye = switch (rgb & 0xFFFFFF) {
            case 0x000000 -> DyeColor.BLACK;
            case 0x0000AA, 0x5555FF -> DyeColor.BLUE;
            case 0x00AA00 -> DyeColor.GREEN;
            case 0x00AAAA -> DyeColor.CYAN;
            case 0xAA0000, 0xFF5555 -> DyeColor.RED;
            case 0xAA00AA -> DyeColor.PURPLE;
            case 0xFFAA00 -> DyeColor.ORANGE;
            case 0xAAAAAA -> DyeColor.LIGHT_GRAY;
            case 0x555555 -> DyeColor.GRAY;
            case 0x55FF55 -> DyeColor.LIME;
            case 0x55FFFF -> DyeColor.LIGHT_BLUE;
            case 0xFF55FF -> DyeColor.PINK;
            case 0xFFFF55 -> DyeColor.YELLOW;
            case 0xFFFFFF -> DyeColor.WHITE;
            default -> null;
        };
        return dye == null ? closest(rgb) : of(dye);
    }

    public static int closest(int rgb) {
        int result = 0, distance = Integer.MAX_VALUE;
        if (rgb == 0) return 0;
        for (int c : COLORS) {
            int r = (rgb >> 16 & 255) - (c >> 16 & 255), g = (rgb >> 8 & 255) - (c >> 8 & 255), b = (rgb & 255) - (c & 255);
            int d = r*r + g*g + b*b;
            if (d < distance) { result = c; distance = d; }
        }
        return result;
    }
}
