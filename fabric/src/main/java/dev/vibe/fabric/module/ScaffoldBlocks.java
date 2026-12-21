package dev.vibe.fabric.module;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntUnaryOperator;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;

/** Keep the active stack until its reserve, then try the other stacks before spending any reserves. */
final class ScaffoldBlocks {
    private final int[] kept = new int[9];
    private int selected = -1;
    private int reserve;

    void reset() {
        selected = -1;
        reserve = 0;
        Arrays.fill(kept, 0);
    }

    boolean canSpend(int count) { return selected >= 0 && count > reserve; }

    int select(ScaffoldSettings settings, IntUnaryOperator count) {
        int remaining = selected < 0 ? 0 : count.applyAsInt(selected);
        if (canSpend(remaining)) return selected;
        if (selected >= 0) kept[selected] = remaining > 0 ? reserve : 0;
        reserve = ThreadLocalRandom.current().nextInt(settings.keepBlocks.getMinInt(), settings.keepBlocks.getMaxInt() + 1);
        String mode = settings.blockSelection.getValue();
        int next = find(mode, count, false);
        if (next < 0) {
            reserve = 0;
            next = remaining > 0 ? selected : find(mode, count, true);
        }
        selected = next;
        if (selected >= 0) kept[selected] = 0;
        return selected;
    }

    private int find(String mode, IntUnaryOperator count, boolean useReserves) {
        int best = -1, size = 0, eligible = 0;
        for (int i = 0; i < kept.length; i++) {
            if (!useReserves && i == selected) continue;
            int n = count.applyAsInt(i);
            if (n <= (useReserves ? 0 : Math.max(reserve, kept[i]))) continue;
            boolean pick = switch (mode) {
                case "Left" -> best < 0;
                case "Right" -> true;
                case "Random" -> ThreadLocalRandom.current().nextInt(++eligible) == 0;
                case "Highest" -> best < 0 || n > size;
                default -> best < 0 || n < size;
            };
            if (pick) {
                best = i;
                size = n;
            }
        }
        return best;
    }

    static int count(ItemStack stack) {
        return placeable(stack) ? stack.getCount() : 0;
    }

    private static boolean placeable(ItemStack stack) {
        if (!ScaffoldAndBlockIn.isSolidBlock(stack)) return false;
        var block = ((BlockItem)stack.getItem()).getBlock();
        var state = block.defaultBlockState();
        return block != Blocks.ENCHANTING_TABLE && block != Blocks.LADDER && block != Blocks.COBWEB
                && block != Blocks.SOUL_SAND && block != Blocks.ICE && block != Blocks.SNOW
                && block != Blocks.TRAPPED_CHEST && block != Blocks.TORCH && block != Blocks.NOTE_BLOCK
                && block != Blocks.JUKEBOX && block != Blocks.LEVER && block != Blocks.BROWN_MUSHROOM
                && block != Blocks.RED_MUSHROOM && block != Blocks.GOLD_BLOCK && block != Blocks.FLOWER_POT
                && !(block instanceof IronBarsBlock) && !state.is(BlockTags.WOOL_CARPETS)
                && !state.is(BlockTags.SLABS) && !state.is(BlockTags.BUTTONS)
                && !state.is(BlockTags.PRESSURE_PLATES) && !state.is(BlockTags.FLOWERS);
    }
}
