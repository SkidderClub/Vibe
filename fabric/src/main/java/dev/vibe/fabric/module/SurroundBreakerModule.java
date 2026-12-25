package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Mines the block beside an enemy's feet whose loss lets crystals deal the most damage. */
public final class SurroundBreakerModule {
    private static final String OWNER = "surround_breaker";
    /** Below the crystal and anchor auras, so they attack as soon as they can. */
    private static final int PRIORITY = 20;
    private static final int CHOOSE_TICKS = 5;

    public final Option range = Option.decimal("Target Range", 5, 1, 8, .1);
    public final Option silentAim = Option.toggle("Silent Aim", true);
    public final Option smoothAim = Option.toggle("Smooth Aim", true);
    public final Option aimSpeed = Option.number("Aim Speed", 60, 1, 180, 1).when(smoothAim::on);
    public final Option onlySurrounded = Option.toggle("Only Surrounded", true);
    public final Option keepOwn = Option.toggle("Keep Own Surround", true);
    public final Option requireTool = Option.toggle("Require Pickaxe", true);
    public final Option disableAfter = Option.toggle("Disable After Break", false);
    public final Option showBlock = Option.toggle("Show Block", true);
    public final Option color = Option.color("Block Color", "#FF6376").when(showBlock::on);
    public final ItemSwitching switching;
    public final Module module;

    private final BlockMiner miner;
    private LocalPlayer actor;
    private ClientLevel world;
    private Player target;
    private BlockPos chosen, pending;
    private int nextChoice;

    public SurroundBreakerModule() {
        var options = new ArrayList<>(List.of(range, silentAim, smoothAim, aimSpeed, onlySurrounded, keepOwn, requireTool,
                disableAfter, showBlock, color));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        miner = new BlockMiner(switching);
        module = Modules.toggle("Surround Breaker", "Crystal PVP", "Mines the block at an enemy's feet that exposes them most to crystals",
                false, options.toArray(Option[]::new));
    }

    public boolean ownsMining(Minecraft client) { return module.active() && miner.ownsMining(client); }

    public void prepare(Minecraft client) {
        pending = null;
        LocalPlayer player = client.player;
        if (!module.active() || player == null || actor != player || world != client.level) {
            reset(client);
            if (!module.active() || player == null) return;
            actor = player;
            world = client.level;
        }
        if (!canAct(client) || MoveFix.hasOtherRotationOwner(OWNER) || VibeFabric.MODULES.combat.surround.wantsTurn(client)) {
            idle(client);
            return;
        }
        // Keep mining the same block. A new choice would throw the progress away.
        if (chosen != null && !valid(player, chosen)) {
            chosen = null;
            nextChoice = 0;
        }
        if (chosen == null && player.tickCount >= nextChoice) {
            nextChoice = player.tickCount + CHOOSE_TICKS;
            target = findTarget(player);
            chosen = target == null ? null : choose(player, target);
        }
        var hit = chosen == null ? null : BlockMiner.aim(world, player, chosen, player.blockInteractionRange());
        if (hit == null) {
            chosen = null;
            idle(client);
            return;
        }
        var angles = MoveFix.angles(player);
        var wanted = CombatSupport.rotationsTo(player.getEyePosition(), hit.getLocation());
        float speed = smoothAim.on() ? aimSpeed.number() : 180;
        float yaw = angles.yaw() + Math.clamp(RotationMath.difference(wanted[0], angles.yaw()), -speed, speed);
        float pitch = angles.pitch() + Math.clamp(wanted[1] - angles.pitch(), -speed, speed);
        if (!MoveFix.request(player, OWNER, PRIORITY, yaw, pitch)) return;
        if (!silentAim.on()) {
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
        pending = chosen;
    }

    /** Mine during input handling, using the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        BlockPos block = pending;
        pending = null;
        LocalPlayer player = client.player;
        if (block == null || player != actor || client.level != world || !MoveFix.ownsRotation(OWNER) || !canAct(client)) return;
        if (!miner.mine(client, player, block, player.blockInteractionRange())) return;
        chosen = null;
        // The enemy needs a moment to refill the gap, and crystals can go in first.
        nextChoice = player.tickCount + CHOOSE_TICKS;
        miner.releaseItem();
        MoveFix.release(OWNER);
        if (disableAfter.on()) {
            module.enabled().set("Off");
            VibeFabric.saveSettings();
        }
    }

    private Player findTarget(LocalPlayer player) {
        Player nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Player candidate : world.players()) {
            double distance = player.distanceToSqr(candidate);
            if (distance >= best || !validTarget(player, candidate)) continue;
            best = distance;
            nearest = candidate;
        }
        return nearest;
    }

    private boolean validTarget(LocalPlayer player, Player candidate) {
        return candidate != player && candidate.isAlive() && !candidate.isCreative() && !candidate.isSpectator()
                && player.distanceToSqr(candidate) <= range.decimal() * range.decimal()
                && VibeFabric.MODULES.targets.canTarget(candidate);
    }

    private boolean valid(LocalPlayer player, BlockPos block) {
        return target != null && world.getEntity(target.getId()) == target && validTarget(player, target)
                && SurroundModule.ring(target).contains(block) && minable(player, block);
    }

    private boolean minable(LocalPlayer player, BlockPos block) {
        var state = world.getBlockState(block);
        return !state.canBeReplaced() && state.getDestroySpeed(world, block) >= 0
                && (!requireTool.on() || miner.hasTool(player, state))
                && !(keepOwn.on() && SurroundModule.ring(player).contains(block));
    }

    private BlockPos choose(LocalPlayer player, Player enemy) {
        Set<BlockPos> ring = SurroundModule.ring(enemy);
        if (onlySurrounded.on() && ring.stream().anyMatch(cell -> world.getBlockState(cell).canBeReplaced())) return null;
        BlockPos best = null;
        double bestScore = 0;
        for (BlockPos block : ring) {
            if (!minable(player, block)) continue;
            var hit = BlockMiner.aim(world, player, block, player.blockInteractionRange());
            if (hit == null) continue;
            // Between equal blocks, take the one that needs the least turning.
            double score = exposure(enemy, block) - hit.getLocation().distanceTo(player.getEyePosition()) * .01;
            if (best != null && score <= bestScore) continue;
            best = block;
            bestScore = score;
        }
        return best;
    }

    /** The strongest crystal the enemy could take once this block is gone. */
    private double exposure(Player enemy, BlockPos removed) {
        // Without obsidian below, a crystal can't stand in the gap yet. The opening still lets blasts from outside through.
        double best = .5 * CrystalBlast.damageWithout(enemy, Vec3.atBottomCenterOf(removed), removed);
        for (BlockPos base : BlockPos.betweenClosed(removed.offset(-2, -2, -2), removed.offset(2, 1, 2))) {
            var state = world.getBlockState(base);
            BlockPos above = base.above();
            if (base.equals(removed) || !state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK)
                    || !above.equals(removed) && !world.isEmptyBlock(above)
                    || !world.getEntities(null, new AABB(above).expandTowards(0, 1, 0)).isEmpty()) continue;
            best = Math.max(best, CrystalBlast.damageWithout(enemy, Vec3.atBottomCenterOf(above), removed));
        }
        return best;
    }

    public void render() {
        if (!module.active() || !showBlock.on() || chosen == null || actor == null) return;
        int argb = color.argb();
        Gizmos.cuboid(chosen, GizmoStyle.strokeAndFill(argb, 2, argb & 0xffffff | 0x38000000)).setAlwaysOnTop();
    }

    private boolean canAct(Minecraft client) {
        return module.active() && client.level != null && client.gameMode != null && MovementSupport.controlling(client)
                && !client.player.isSpectator() && !client.player.isUsingItem() && !client.player.isHandsBusy()
                && client.getCameraEntity() == client.player && !client.options.keyAttack.isDown()
                && (miner.mining() != null || !client.gameMode.isDestroying())
                && !VibeFabric.MODULES.combat.shieldBreaker.busy() && !VibeFabric.MODULES.combat.auraHasTarget();
    }

    private void idle(Minecraft client) {
        miner.stop(client);
        miner.releaseItem();
        MoveFix.release(OWNER);
    }

    private void reset(Minecraft client) {
        if (actor == null) return;
        idle(client);
        actor = null;
        world = null;
        target = null;
        chosen = null;
        nextChoice = 0;
    }
}