package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's ScaffoldModule and BlockInModule using MoveFix and HotbarSwitches. */
public final class ScaffoldAndBlockIn {
    private static final String OWNER_SCAFFOLD = "scaffold";
    private static final String OWNER_BLOCK_IN = "blockin";

    // Scaffold
    public final Option scafMode = Option.choice("Mode", "Normal", "Normal", "Telly");
    public final Option scafRotations = Option.choice("Rotations", "Normal", "Normal", "GodBridge", "Hypixel")
            .when(() -> scafMode.value().equals("Normal"));
    public final Option scafRotMode = Option.choice("Rotation Mode", "Normal", "Normal", "Acceleration");
    public final Option scafRotSpeed = Option.range("Rotation Speed", 45, 60, 1, 180, 0.5)
            .when(() -> scafRotMode.value().equals("Normal"));
    public final Option scafRotAccel = Option.range("Rotation Acceleration", 5, 10, 0.25, 40, 0.25)
            .when(() -> scafRotMode.value().equals("Acceleration"));
    public final Option scafSideways = Option.toggle("Sideways", false);
    public final Option scafSprint = Option.choice("Sprint", "Always", "Always", "Off", "Legit");
    public final Option scafTower = Option.choice("Tower", "None", "None", "NCP", "Timer", "Intave", "RewoundNovoline");
    public final Option scafKeepY = Option.toggle("Keep Y", true);
    public final Option scafSneak = Option.toggle("Sneak", false);
    public final Option scafSafeWalk = Option.toggle("Safe Walk", true);
    public final Option scafMoveFix = Option.toggle("Move Fix", true);
    public final Option scafSelection = Option.choice("Selection Mode", "Lowest",
            "Random", "Left", "Right", "Highest", "Lowest");
    public final Option scafKeepBlocks = Option.range("Keep Blocks", 0, 0, 0, 5, 1);
    public final ItemSwitching scafSwitching;
    public final Option scafSwing = Option.toggle("Swing", false);
    public final Option scafJump = Option.toggle("Jump", false);
    public final Option scafRenderCount = Option.toggle("Render Count", false);
    public final Option scafLine = Option.toggle("Line", false);
    public final Option scafLineColor = Option.color("Line Color", "#00AAFF").when(scafLine::on);
    public final Module scaffold;

    // Block In
    public final Option biRotSpeed = Option.number("Rotation Speed", 60, 5, 180, 1);
    public final Option biDelay = Option.number("Delay (ms)", 100, 0, 1000, 10);
    public final Option biCenter = Option.toggle("Center", true);
    public final ItemSwitching biSwitching;
    public final Module blockIn;

    private final Set<BlockPos> placedLine = new LinkedHashSet<>();
    private int startY = Integer.MIN_VALUE;
    private long nextBlockInMs;

    public ScaffoldAndBlockIn() {
        List<Option> scafOpts = new ArrayList<>(List.of(scafMode, scafRotations, scafRotMode, scafRotSpeed,
                scafRotAccel, scafSideways, scafSprint, scafTower, scafKeepY, scafSneak, scafSafeWalk,
                scafMoveFix, scafSelection, scafKeepBlocks));
        scafSwitching = new ItemSwitching(s -> scafOpts.add(Option.legacy(s)), "Silent");
        scafOpts.addAll(List.of(scafSwing, scafJump, scafRenderCount, scafLine, scafLineColor));
        scaffold = Modules.toggle("Scaffold", "World",
                "Place blocks beneath you while bridging and towering", false,
                scafOpts.toArray(Option[]::new));

        List<Option> biOpts = new ArrayList<>(List.of(biRotSpeed, biDelay, biCenter));
        biSwitching = new ItemSwitching(s -> biOpts.add(Option.legacy(s)), "Basic");
        blockIn = Modules.toggle("Block In", "World",
                "Build walls and a roof around yourself using hotbar blocks", false,
                biOpts.toArray(Option[]::new));
    }

    public boolean scaffoldActive() { return scaffold.active(); }

    public void tick(Minecraft client) {
        tickScaffold(client);
        tickBlockIn(client);
    }

    public void input(LocalPlayer player) {
        if (!scaffold.active()) return;
        Input keys = player.input.keyPresses;
        boolean sneak = keys.shift();
        boolean jump = keys.jump();
        if (scafSprint.value().equals("Off")) player.setSprinting(false);
        if (scafJump.on() && player.onGround() && MovementSupport.moving(player)) jump = true;
        if (scafSneak.on() && player.onGround()) {
            BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ());
            if (player.level().getBlockState(below).canBeReplaced()) sneak = true;
        }
        if (sneak != keys.shift() || jump != keys.jump()) {
            player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(),
                    jump, sneak, keys.sprint());
        }
    }

    public boolean shouldSafeWalk(LocalPlayer player) {
        return scaffold.active() && scafSafeWalk.on() && player.onGround() && !player.input.keyPresses.jump();
    }

    public void render() {
        if (!scaffold.active() || !scafLine.on() || placedLine.isEmpty()) return;
        int color = 0xAA000000 | (scafLineColor.argb() & 0x00FFFFFF);
        for (BlockPos pos : placedLine) {
            Gizmos.cuboid(pos, GizmoStyle.stroke(color, 1.4f));
        }
    }

    private void tickScaffold(Minecraft client) {
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (!scaffold.active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            startY = Integer.MIN_VALUE;
            placedLine.clear();
            MoveFix.release(OWNER_SCAFFOLD);
            VibeFabric.MODULES.world.clearTimerOverride("scaffold_tower");
            return;
        }
        if (p.onGround() || startY == Integer.MIN_VALUE || !scafKeepY.on() || client.options.keyJump.isDown()) {
            startY = (int) Math.floor(p.getY()) - 1;
        }
        int blockSlot = selectBlockSlot(p);
        if (blockSlot < 0) {
            MoveFix.release(OWNER_SCAFFOLD);
            return;
        }
        BlockPos target = new BlockPos((int) Math.floor(p.getX()), startY, (int) Math.floor(p.getZ()));
        if (!level.getBlockState(target).canBeReplaced()) {
            handleTower(client, p);
            return;
        }
        BlockHitResult placement = findSupport(level, p, target);
        if (placement == null) return;
        float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), placement.getLocation());
        MoveFix.Angles cur = MoveFix.angles(p);
        float maxTurn = (float) (scafRotSpeed.lower()
                + ThreadLocalRandom.current().nextDouble() * Math.max(0.0, scafRotSpeed.upper() - scafRotSpeed.lower()));
        float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(wanted[0], cur.yaw()), -maxTurn, maxTurn);
        float pitch = cur.pitch() + RotationMath.clamp(wanted[1] - cur.pitch(), -maxTurn, maxTurn);
        MoveFix.request(p, OWNER_SCAFFOLD, 35, yaw, pitch);

        try (var lease = HotbarSwitches.acquire(client, scafSwitching, blockSlot)) {
            if (lease != null && lease.valid()) {
                var result = lease.perform(() -> client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, placement));
                if (result.consumesAction()) {
                    if (scafSwing.on()) p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                    if (scafLine.on()) {
                        placedLine.add(target.immutable());
                        while (placedLine.size() > 64) placedLine.remove(placedLine.iterator().next());
                    }
                    handleTower(client, p);
                }
            }
        }
    }

    private void handleTower(Minecraft client, LocalPlayer p) {
        String t = scafTower.value();
        if ("None".equals(t) || !client.options.keyJump.isDown() || MovementSupport.moving(p)) {
            VibeFabric.MODULES.world.clearTimerOverride("scaffold_tower");
            return;
        }
        if ("Timer".equals(t)) {
            VibeFabric.MODULES.world.setTimerOverride("scaffold_tower", 1.35);
            if (p.onGround()) p.jumpFromGround();
        } else {
            VibeFabric.MODULES.world.clearTimerOverride("scaffold_tower");
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, 0.42, v.z);
        }
    }

    private void tickBlockIn(Minecraft client) {
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (!blockIn.active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            MoveFix.release(OWNER_BLOCK_IN);
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (now < nextBlockInMs) return;
        int slot = selectBlockSlot(p);
        if (slot < 0) {
            MoveFix.release(OWNER_BLOCK_IN);
            return;
        }
        BlockPos base = p.blockPosition();
        if (biCenter.on() && p.onGround()) {
            double cx = base.getX() + 0.5, cz = base.getZ() + 0.5;
            if (Math.hypot(p.getX() - cx, p.getZ() - cz) > 0.15) {
                p.setDeltaMovement((cx - p.getX()) * 0.3, p.getDeltaMovement().y, (cz - p.getZ()) * 0.3);
            }
        }
        BlockPos needed = nextBlockInPos(level, base);
        if (needed == null) {
            MoveFix.release(OWNER_BLOCK_IN);
            blockIn.enabled().set("Off");
            return;
        }
        BlockHitResult hit = findSupport(level, p, needed);
        if (hit == null) return;
        float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), hit.getLocation());
        MoveFix.Angles cur = MoveFix.angles(p);
        float maxTurn = biRotSpeed.number();
        float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(wanted[0], cur.yaw()), -maxTurn, maxTurn);
        float pitch = cur.pitch() + RotationMath.clamp(wanted[1] - cur.pitch(), -maxTurn, maxTurn);
        MoveFix.request(p, OWNER_BLOCK_IN, 34, yaw, pitch);
        if (Math.abs(RotationMath.difference(wanted[0], yaw)) <= 4f && Math.abs(wanted[1] - pitch) <= 4f) {
            try (var lease = HotbarSwitches.acquire(client, biSwitching, slot)) {
                if (lease != null && lease.valid()) {
                    lease.perform(() -> client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit));
                    p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                    nextBlockInMs = now + biDelay.number();
                }
            }
        }
    }

    private static BlockPos nextBlockInPos(ClientLevel level, BlockPos base) {
        for (int y = 0; y <= 1; y++) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos wall = base.above(y).relative(dir);
                if (level.getBlockState(wall).canBeReplaced()) return wall;
            }
        }
        BlockPos roof = base.above(2);
        return level.getBlockState(roof).canBeReplaced() ? roof : null;
    }

    public static BlockHitResult findSupport(ClientLevel level, LocalPlayer player, BlockPos target) {
        if (!level.getBlockState(target).canBeReplaced()) return null;
        AABB blockBox = new AABB(target);
        if (player.getBoundingBox().intersects(blockBox)) return null;
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = target.relative(dir);
            if (level.getBlockState(neighbor).canBeReplaced()) continue;
            if (level.getBlockState(neighbor).getCollisionShape(level, neighbor).isEmpty()) continue;
            Direction face = dir.getOpposite();
            Vec3 hitVec = Vec3.atCenterOf(neighbor).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
            if (player.getEyePosition().distanceToSqr(hitVec) > 20.25) continue;
            return new BlockHitResult(hitVec, face, neighbor, false);
        }
        return null;
    }

    public int selectBlockSlot(LocalPlayer p) {
        int minKeep = (int) scafKeepBlocks.lower();
        List<Integer> valid = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (isSolidBlock(stack) && stack.getCount() > minKeep) valid.add(i);
        }
        if (valid.isEmpty()) return -1;
        return switch (scafSelection.value()) {
            case "Left" -> valid.getFirst();
            case "Right" -> valid.getLast();
            case "Random" -> valid.get(ThreadLocalRandom.current().nextInt(valid.size()));
            case "Highest" -> valid.stream().max((a, b) -> Integer.compare(
                    p.getInventory().getItem(a).getCount(), p.getInventory().getItem(b).getCount())).orElse(valid.getFirst());
            default -> valid.stream().min((a, b) -> Integer.compare(
                    p.getInventory().getItem(a).getCount(), p.getInventory().getItem(b).getCount())).orElse(valid.getFirst());
        };
    }

    public static boolean isSolidBlock(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) return false;
        Block b = item.getBlock();
        return !(b instanceof FallingBlock) && b != Blocks.TNT && b != Blocks.CHEST
                && b != Blocks.ENDER_CHEST && b != Blocks.CRAFTING_TABLE && b != Blocks.FURNACE;
    }
}
