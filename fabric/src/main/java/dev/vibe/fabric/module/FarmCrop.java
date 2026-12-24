package dev.vibe.fabric.module;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What Auto Farm knows about each plant. Crops without a planted block grow back on their own. */
enum FarmCrop {
    WHEAT("Wheat", () -> Blocks.WHEAT, () -> Items.WHEAT_SEEDS, () -> List.of(Items.WHEAT)),
    CARROTS("Carrots", () -> Blocks.CARROTS, () -> Items.CARROT, () -> List.of()),
    POTATOES("Potatoes", () -> Blocks.POTATOES, () -> Items.POTATO, () -> List.of()),
    BEETROOTS("Beetroots", () -> Blocks.BEETROOTS, () -> Items.BEETROOT_SEEDS, () -> List.of(Items.BEETROOT)),
    NETHER_WART("Nether Wart", () -> Blocks.NETHER_WART, () -> Items.NETHER_WART, () -> List.of()),
    COCOA("Cocoa Beans", () -> Blocks.COCOA, () -> Items.COCOA_BEANS, () -> List.of()),
    TORCHFLOWERS("Torchflowers", () -> Blocks.TORCHFLOWER_CROP, () -> Items.TORCHFLOWER_SEEDS, () -> List.of(Items.TORCHFLOWER)),
    PITCHER_PLANTS("Pitcher Plants", () -> Blocks.PITCHER_CROP, () -> Items.PITCHER_POD, () -> List.of(Items.PITCHER_PLANT)),
    SWEET_BERRIES("Sweet Berries", null, null, () -> List.of(Items.SWEET_BERRIES)),
    SUGAR_CANE("Sugar Cane", null, null, () -> List.of(Items.SUGAR_CANE)),
    CACTUS("Cactus", null, null, () -> List.of(Items.CACTUS)),
    BAMBOO("Bamboo", null, null, () -> List.of(Items.BAMBOO)),
    MELONS("Melons", null, null, () -> List.of(Items.MELON_SLICE, Items.MELON)),
    PUMPKINS("Pumpkins", null, null, () -> List.of(Items.PUMPKIN));

    static final List<String> LABELS = Arrays.stream(values()).map(crop -> crop.label).toList();
    static final List<String> DEFAULTS = List.of("Wheat", "Carrots", "Potatoes", "Beetroots", "Nether Wart");

    final String label;
    /** Suppliers, because the option list is built before Minecraft's registries in some callers. */
    private final Supplier<Block> planted;
    private final Supplier<Item> seed;
    private final Supplier<List<Item>> drops;

    FarmCrop(String label, Supplier<Block> planted, Supplier<Item> seed, Supplier<List<Item>> drops) {
        this.label = label;
        this.planted = planted;
        this.seed = seed;
        this.drops = drops;
    }

    boolean replanted() { return planted != null; }
    Block planted() { return planted.get(); }
    Item seed() { return seed.get(); }

    boolean drops(ItemStack stack) {
        if (seed != null && stack.is(seed())) return true;
        for (Item item : drops.get()) if (stack.is(item)) return true;
        return false;
    }

    /** Berries are picked with the use key; every other crop is broken. */
    boolean picked() { return this == SWEET_BERRIES; }

    boolean onFarmland() { return seed != null && this != NETHER_WART && this != COCOA; }

    /** The crop that can be harvested here without losing the plant, or null. */
    static FarmCrop ripe(BlockGetter level, BlockPos pos, BlockState state) {
        if (state.isAir()) return null;
        if (state.getBlock() instanceof CropBlock crop) {
            if (!crop.isMaxAge(state)) return null;
            for (FarmCrop type : values()) if (type.replanted() && state.is(type.planted())) return type;
            return null;
        }
        if (state.is(Blocks.TORCHFLOWER))
            return level.getBlockState(pos.below()).getBlock() instanceof FarmlandBlock ? TORCHFLOWERS : null;
        if (state.is(Blocks.PITCHER_CROP))
            return state.getValue(PitcherCropBlock.AGE) >= PitcherCropBlock.MAX_AGE ? PITCHER_PLANTS : null;
        if (state.is(Blocks.NETHER_WART))
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE ? NETHER_WART : null;
        if (state.is(Blocks.COCOA)) return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE ? COCOA : null;
        if (state.is(Blocks.SWEET_BERRY_BUSH))
            return state.getValue(SweetBerryBushBlock.AGE) >= SweetBerryBushBlock.MAX_AGE ? SWEET_BERRIES : null;
        if (state.is(Blocks.SUGAR_CANE)) return secondBlock(level, pos, Blocks.SUGAR_CANE) ? SUGAR_CANE : null;
        if (state.is(Blocks.CACTUS)) return secondBlock(level, pos, Blocks.CACTUS) ? CACTUS : null;
        if (state.is(Blocks.BAMBOO)) return secondBlock(level, pos, Blocks.BAMBOO) ? BAMBOO : null;
        if (state.is(Blocks.MELON)) return grownByStem(level, pos, Blocks.ATTACHED_MELON_STEM) ? MELONS : null;
        if (state.is(Blocks.PUMPKIN)) return grownByStem(level, pos, Blocks.ATTACHED_PUMPKIN_STEM) ? PUMPKINS : null;
        return null;
    }

    /** Cutting directly above the base drops the whole column and leaves the plant growing. */
    private static boolean secondBlock(BlockGetter level, BlockPos pos, Block block) {
        return level.getBlockState(pos.below()).is(block) && !level.getBlockState(pos.below(2)).is(block);
    }

    /** Melon and pumpkin blocks used in builds have no stem facing them. */
    private static boolean grownByStem(BlockGetter level, BlockPos pos, Block stem) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var state = level.getBlockState(pos.relative(side));
            if (state.is(stem) && state.getValue(AttachedStemBlock.FACING) == side.getOpposite()) return true;
        }
        return false;
    }
}
