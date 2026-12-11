package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;

public final class FastBreak {
    private final Option mode = Option.choice("Mode", "Speed", "Speed", "FinishFaster");
    private final Option speed = Option.decimal("Speed Multiplier", 1.65, 1, 4, .05).when(() -> mode.value().equals("Speed"));
    private final Option finishAt = Option.number("Finish At (%)", 82, 10, 99, 1).when(() -> mode.value().equals("FinishFaster"));
    private final Option onlyTools = Option.toggle("Only With Tools", true);
    private final Option exclude = Option.multi("Not On", List.of("Obsidian", "Woods", "Stones", "Bed"), List.of("Obsidian"));
    final Module module = Modules.toggle("FastBreak", "World", "Tune the normal block-damage controller", false,
            mode, speed, finishAt, onlyTools, exclude);

    public int delay(int original, MultiPlayerGameMode gameMode, BlockPos pos) {
        return eligible(gameMode, pos) ? 0 : original;
    }

    public float step(float original, MultiPlayerGameMode gameMode, BlockPos pos) {
        return mode.value().equals("Speed") && eligible(gameMode, pos) ? original * (float)speed.decimal() : original;
    }

    public float progress(float next, MultiPlayerGameMode gameMode, BlockPos pos) {
        return mode.value().equals("FinishFaster") && next >= finishAt.number() / 100F && eligible(gameMode, pos)
                ? Math.max(1, next) : next;
    }

    private boolean eligible(MultiPlayerGameMode controller, BlockPos pos) {
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        if (!module.active() || controller != client.gameMode || client.level == null || player == null
                || client.gui.screen() != null || player.isSpectator() || player.isCreative()) return false;
        var state = client.level.getBlockState(pos);
        if (state.isAir() || onlyTools.on() && player.getMainHandItem().getDestroySpeed(state) <= 1) return false;
        if (exclude.selected("Obsidian") && state.is(Blocks.OBSIDIAN)) return false;
        if (exclude.selected("Bed") && state.getBlock() instanceof BedBlock) return false;
        if (exclude.selected("Stones") && (state.is(Blocks.STONE) || state.is(Blocks.GRANITE) || state.is(Blocks.POLISHED_GRANITE)
                || state.is(Blocks.DIORITE) || state.is(Blocks.POLISHED_DIORITE) || state.is(Blocks.ANDESITE)
                || state.is(Blocks.POLISHED_ANDESITE))) return false;
        return !exclude.selected("Woods") || !(state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.WOODEN_SLABS) || state.is(Blocks.OAK_STAIRS));
    }
}
