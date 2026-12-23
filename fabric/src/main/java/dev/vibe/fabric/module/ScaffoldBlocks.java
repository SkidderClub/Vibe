package dev.vibe.fabric.module;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;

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
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return 0;
        var block = item.getBlock();
        if (block instanceof Fallable || block instanceof InfestedBlock || block instanceof PistonBaseBlock
                || block == Blocks.TNT || block == Blocks.MAGMA_BLOCK || block == Blocks.SLIME_BLOCK
                || block == Blocks.ICE || block == Blocks.PACKED_ICE || block == Blocks.BLUE_ICE || block == Blocks.FROSTED_ICE
                || block == Blocks.CRAFTING_TABLE || block == Blocks.SMITHING_TABLE
                || block == Blocks.CARTOGRAPHY_TABLE || block == Blocks.FLETCHING_TABLE
                || block == Blocks.LOOM || block == Blocks.BARRIER) return 0;
        var state = block.defaultBlockState();
        // Every variant has to behave as a stable, full block underfoot. Full cubes
        // can still be containers, signal sources, or blocks with a use action.
        if (state.canBeReplaced() || state.hasBlockEntity() || state.isSignalSource()
                || block == Blocks.NOTE_BLOCK) return 0;
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? stack.getCount() : 0;
    }
}
