package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ViaFabricProtocols;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's ScaffoldModule and BlockInModule using MoveFix and HotbarSwitches. */
public final class ScaffoldAndBlockIn {
    private static final String OWNER_SCAFFOLD = "scaffold";
    private static final String OWNER_BLOCK_IN = "blockin";

    // Scaffold
    private final ScaffoldSettings s = new ScaffoldSettings();
    private int airTicks, tellyDelay, reserve, selected = -1;
    private long releaseSneak, towerBlockedUntil, nextClick;
    private boolean starting = true, failed, atEdge;
    private float turn;
    private LocalPlayer owner;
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
        scaffold = Modules.toggle("Scaffold", "World", "Place blocks beneath you while bridging and towering",
                false, s.options.toArray(Option[]::new));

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

    private static long now() { return System.nanoTime() / 1_000_000L; }

    private static int sample(dev.vibe.setting.RangeSetting range) {
        return ThreadLocalRandom.current().nextInt(range.getMinInt(), range.getMaxInt() + 1);
    }

    public void onCorrection() {
        if (scaffold.active() && s.tower.is("NCP") && s.stopTowerOnFlag.isEnabled()) towerBlockedUntil = now() + 3000;
    }

    public void input(LocalPlayer player) {
        if (!scaffold.active()) return;
        Input keys = player.input.keyPresses;
        boolean moving = MovementSupport.moving(player);
        boolean sprint = s.sprint.is("Always") ? moving : !s.sprint.is("Off") && keys.sprint();
        if (s.sprint.is("Off")) player.setSprinting(false);
        boolean autoJump = s.mode.is("Telly") || (s.hypixelRotations() ? s.hypixelTelly.is("Long")
                && !s.hypixelTellyOnJump.isEnabled() : s.jump.isEnabled());
        boolean jump = keys.jump() || autoJump && player.onGround() && moving;
        boolean sneak = keys.shift() || starting && s.startOptions.isSelected("Sneak")
                || failed && !s.sneak.isEnabled() && s.sneakOnFail.isEnabled();
        if (s.mode.is("Normal") && s.sneak.isEnabled() && player.onGround()) {
            double d = s.blockEndDistance.getDouble();
            Vec3 check = player.position().add(player.getDeltaMovement().multiply(1, 0, 1).normalize().scale(d));
            boolean edge = player.level().getBlockState(BlockPos.containing(check.add(0, -.1, 0))).canBeReplaced();
            if (atEdge && !edge && (!s.preventDoubleSneak.isEnabled() || now() >= releaseSneak))
                releaseSneak = now() + (s.randomizeUnsneak.isEnabled() ? sample(s.unsneakRange) : s.unsneakDelay.getInt());
            atEdge = edge;
            sneak |= edge || now() < releaseSneak;
        }
        player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), jump, sneak, sprint);
    }

    public boolean shouldSafeWalk(LocalPlayer player) {
        return scaffold.active() && s.mode.is("Normal") && s.safeWalk.isEnabled()
                && player.onGround() && !player.input.keyPresses.jump();
    }

    public void hud(GuiGraphicsExtractor graphics) {
        if (!scaffold.active() || !s.renderCount.isEnabled()) return;
        var client = Minecraft.getInstance();
        if (client.player == null) return;
        int total = 0;
        ItemStack icon = ItemStack.EMPTY;
        for (int i = 0; i < 9; i++) {
            var stack = client.player.getInventory().getItem(i);
            if (!isSolidBlock(stack)) continue;
            total += stack.getCount();
            if (icon.isEmpty() || selected == i) icon = stack;
        }
        String text = Integer.toString(total);
        int x = (graphics.guiWidth() - client.font.width(text) - 18) / 2, y = graphics.guiHeight() / 2 + 13;
        if (!icon.isEmpty()) graphics.item(icon, x, y);
        graphics.text(client.font, text, x + 18, y + 4, total == 0 ? 0xffff5555 : -1, true);
    }

    public void render() {
        if (!scaffold.active() || !s.line.isEnabled() || placedLine.isEmpty()) return;
        var c = s.lineColor;
        float[] hsb = java.awt.Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        long phase = now();
        Vec3 last = null;
        for (var pos : placedLine) {
            Vec3 current = Vec3.atCenterOf(pos).add(0, .51, 0);
            float light = 1 - Math.abs((float)Math.sin(phase % 6000 / 6000.0 * Math.PI * 2) * .6f);
            int rgb = java.awt.Color.HSBtoRGB(hsb[0], hsb[1], light);
            if (last != null) Gizmos.line(last, current, c.getAlpha() << 24 | rgb & 0xffffff, 2);
            phase -= 300;
            last = current;
        }
    }

    private void reset() {
        startY = Integer.MIN_VALUE;
        owner = null;
        starting = true;
        selected = -1;
        airTicks = reserve = 0;
        turn = 0;
        nextClick = releaseSneak = towerBlockedUntil = 0;
        failed = atEdge = false;
        placedLine.clear();
        MoveFix.release(OWNER_SCAFFOLD);
        VibeFabric.MODULES.world.clearTimerOverride("scaffold_tower");
    }

    private void tickScaffold(Minecraft client) {
        LocalPlayer p = client.player;
        if (!scaffold.active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            if (owner != null) reset();
            return;
        }
        if (owner != p) {
            reset();
            owner = p;
            reserve = sample(s.keepBlocks);
        }
        boolean hyp = s.hypixelRotations(), jumping = client.options.keyJump.isDown();
        boolean telly = s.mode.is("Telly") || hyp && s.hypixelTelly.is("Long")
                && (!s.hypixelTellyOnJump.isEnabled() || jumping);
        boolean keep = hyp ? s.hypixelKeepMode.is("Telly B")
                && (!s.hypixelKeepRmb.isEnabled() || client.options.keyUse.isDown())
                && !(s.hypixelDisableJumpPotion.isEnabled() && p.hasEffect(net.minecraft.world.effect.MobEffects.JUMP_BOOST))
                : s.keepY.isEnabled();
        if (p.onGround() || startY == Integer.MIN_VALUE || !keep || jumping && !telly || p.getY() < startY)
            startY = (int)Math.floor(p.getY()) - 1;
        if (s.tower.is("Vanilla") || s.tower.is("None") && s.mode.is("Normal") && s.rotations.is("Normal")
                && ViaFabricProtocols.isLegacyJavaConnection(p.connection.getConnection())) {
            tickVanillaPlacement(client, p, jumping);
            return;
        }
        if (p.onGround()) airTicks = 0;
        else if (++airTicks == 1) tellyDelay = hyp ? 3 : sample(s.tellyTicks);
        if (selected < 0 || !isSolidBlock(p.getInventory().getItem(selected))
                || p.getInventory().getItem(selected).getCount() <= reserve) {
            if (selected >= 0) reserve = sample(s.keepBlocks);
            selected = selectBlockSlot(p);
        }
        handleTower(client, p);
        if (selected < 0 || telly && airTicks > 0 && airTicks <= tellyDelay) {
            failed = selected < 0;
            MoveFix.release(OWNER_SCAFFOLD);
            return;
        }
        if (hyp && (now() < nextClick || s.hypixelClickSpeed.getDouble() <= 0
                || s.hypixelIceThreshold.getDouble() > -.595 && !p.onGround()
                && p.getDeltaMovement().y >= s.hypixelIceThreshold.getDouble())) return;
        int count = hyp && !s.hypixelMultiPlace.is("Disabled") ? Integer.parseInt(s.hypixelMultiPlace.getValue()) : 1;
        var velocity = p.getDeltaMovement().multiply(1, 0, 1).normalize();
        BlockPos target = BlockPos.containing(p.getX(), startY, p.getZ());
        failed = false;
        for (int i = 0; i < count; i++) {
            if (!p.level().getBlockState(target).canBeReplaced()) break;
            var hit = findSupport(client.level, p, target);
            if (hit == null || !place(client, p, hit)) {
                failed = true;
                if (hit != null && s.dragClick.isEnabled() && p.onGround() && !telly)
                    p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                break;
            }
            starting = false;
            if (hyp) nextClick = now() + Math.round(1000 / s.hypixelClickSpeed.getDouble());
            rememberPlacement(target);
            if (p.getInventory().getItem(selected).getCount() <= reserve || velocity.lengthSqr() == 0) break;
            target = BlockPos.containing(Vec3.atCenterOf(target).add(velocity));
        }
    }

    private void tickVanillaPlacement(Minecraft client, LocalPlayer player, boolean jumping) {
        MoveFix.release(OWNER_SCAFFOLD);
        VibeFabric.MODULES.world.clearTimerOverride("scaffold_tower");
        selected = player.getInventory().getSelectedSlot();
        var held = player.getMainHandItem();
        failed = false;
        if (!isSolidBlock(held) || held.getCount() <= reserve || player.isUsingItem() || client.gameMode.isDestroying()) return;

        boolean tower = s.tower.is("Vanilla") && jumping && !MovementSupport.moving(player);
        if (tower && (player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable())) return;
        int y = tower ? (int)Math.floor(player.getBoundingBox().minY) - 1 : startY;
        var target = BlockPos.containing(player.getX(), y, player.getZ());
        if (!player.level().getBlockState(target).canBeReplaced() || player.getBoundingBox().intersects(new AABB(target))) return;

        ((AttackInputAccess)client).vibe$pick(1);
        if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getBlockPos().relative(hit.getDirection()).equals(target)
                || tower && (hit.getDirection() != Direction.UP || !hit.getBlockPos().equals(target.below()))) {
            failed = true;
            return;
        }
        var result = client.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        if (!result.consumesAction()) {
            failed = true;
            return;
        }
        if (s.swing.isEnabled()) player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        starting = false;
        rememberPlacement(target);
    }

    private void rememberPlacement(BlockPos target) {
        if (!s.line.isEnabled()) return;
        placedLine.add(target);
        while (placedLine.size() > 64) placedLine.remove(placedLine.iterator().next());
    }

    private boolean place(Minecraft client, LocalPlayer p, BlockHitResult hit) {
        float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), hit.getLocation());
        MoveFix.Angles cur = MoveFix.angles(p);
        boolean normal = s.mode.is("Normal") && !s.hypixelRotations();
        if (normal && s.rotations.is("GodBridge")) wanted[0] = 45 + 90 * Math.round((wanted[0] - 45) / 90);
        else if (normal && s.sideways.isEnabled()) wanted[0] = 45 * Math.round(wanted[0] / 45);
        var speed = s.rotationMode.is("Acceleration") ? s.rotationAcceleration : s.rotationSpeed;
        float delta = (float)(speed.getMin() + ThreadLocalRandom.current().nextDouble() * (speed.getMax() - speed.getMin()));
        turn = !normal ? 180 : s.rotationMode.is("Acceleration") ? Math.min(180, turn + delta) : delta;
        float limit = turn * (starting && s.startOptions.isSelected("Faster Rotate") ? s.startRotateSpeed.getFloat() : 1);
        float dy = RotationMath.difference(wanted[0], cur.yaw()), dx = wanted[1] - cur.pitch();
        float yaw = cur.yaw() + RotationMath.clamp(dy, -limit, limit);
        float pitch = cur.pitch() + RotationMath.clamp(dx, -limit, limit);
        if (s.lessMicro.isEnabled() && Math.abs(dy) < 2 && Math.abs(dx) < 2) {
            yaw = cur.yaw();
            pitch = cur.pitch();
        }
        if (!normal || s.movementFix.isEnabled()) MoveFix.request(p, OWNER_SCAFFOLD, 35, yaw, pitch);
        else {
            MoveFix.release(OWNER_SCAFFOLD);
            p.setYRot(yaw);
            p.setXRot(pitch);
        }
        if (Math.abs(dy) > limit + 4 || Math.abs(dx) > limit + 4) return false;
        try (var lease = HotbarSwitches.acquire(client, s.switching, selected)) {
            if (lease == null || !lease.valid()) return false;
            var result = lease.perform(() -> client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit));
            if (!result.consumesAction()) return false;
            if (s.swing.isEnabled()) p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            return true;
        }
    }

    private void handleTower(Minecraft client, LocalPlayer p) {
        var world = VibeFabric.MODULES.world;
        boolean active = selected >= 0 && client.options.keyJump.isDown() && !p.isInWater() && !p.isInLava() && !p.onClimbable();
        if (active && s.tower.is("Timer")) world.setTimerOverride("scaffold_tower", 1.35);
        else world.clearTimerOverride("scaffold_tower");
        if (!active) return;
        var v = p.getDeltaMovement();
        switch (s.tower.getValue()) {
            case "NCP" -> {
                if (!MovementSupport.moving(p) && now() >= towerBlockedUntil && (p.onGround() || v.y > 0)
                        && p.getY() - Math.floor(p.getY()) <= .00153598) p.setDeltaMovement(v.x, .41998, v.z);
            }
            case "Timer" -> { if (p.onGround()) p.jumpFromGround(); }
            case "Intave" -> { if (p.onGround()) p.setDeltaMovement(v.x, .41, v.z); }
            case "RewoundNovoline" -> {
                if (p.onGround()) p.setDeltaMovement(v.x * .9, .41999998688698, v.z * .9);
                else if (v.y > .23 && v.y < .25 && !p.level().noCollision(p, p.getBoundingBox().move(0, -.76, 0))
                        && p.level().noCollision(p, p.getBoundingBox().move(0, -.75, 0)))
                    p.setDeltaMovement(v.x, Math.round(p.getY()) - p.getY(), v.z);
            }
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
        int minKeep = scaffold.active() ? reserve : 0;
        List<Integer> valid = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (isSolidBlock(stack) && stack.getCount() > minKeep) valid.add(i);
        }
        if (valid.isEmpty()) return -1;
        return switch (s.blockSelection.getValue()) {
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
