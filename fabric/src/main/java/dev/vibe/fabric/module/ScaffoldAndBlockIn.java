package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.ScaffoldPreview;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
    private static final double TOWER_WINDOW = .00153598;
    private static final double TOWER_LIFT = .41998;

    // Scaffold
    private final ScaffoldSettings s = new ScaffoldSettings();
    private final ScaffoldBlocks blocks = new ScaffoldBlocks();
    private ScaffoldBridge bridge;
    private ScaffoldBridge towerBridge;
    private HotbarSwitches.Lease basicLease;
    private LocalPlayer owner;
    private ClientLevel world;
    private int selected = -1, airTicks;
    private long releaseSneak, towerBlockedUntil, nextClick, cornerSince;
    private int cornerX, cornerZ;
    private float countBar;
    private boolean starting = true, atEdge, cornerHold;
    private boolean towerJump;
    private ScaffoldPreview preview;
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

    public ScaffoldPreview preview() {
        return scaffold.active() && s.prediction.isEnabled() && Minecraft.getInstance().level == world ? preview : null;
    }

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
        if (!scaffold.active() || player != owner) return;
        Input keys = player.input.keyPresses;
        boolean moving = MovementSupport.moving(player);
        boolean sprint = s.sprint.is("Always") ? moving : s.sprint.is("Legit") && moving && keys.forward()
                && Math.abs(RotationMath.difference(player.getYRot(), MoveFix.angles(player).yaw())) < 66.5f;
        // The Novoline tower sets its own lift, a vanilla jump would add the sprint boost on top.
        boolean jump = !(towerJump && s.tower.is("RewoundNovoline"))
                && (keys.jump() || s.autoJump() && player.onGround() && moving);
        boolean sneak = keys.shift() || starting && s.startOptions.isSelected("Sneak");
        boolean walking = moving && player.onGround() && !jump;
        float travel = player.getYRot() - (float)Math.toDegrees(Math.atan2(player.input.getMoveVector().x, player.input.getMoveVector().y));
        if (walking && s.mode.is("Normal") && s.sneak.isEnabled()) sneak |= edgeSneak(player, travel);
        else clearEdge();
        if (walking && !s.sneak.isEnabled() && s.sneakOnFail.isEnabled()) {
            double distance = Math.max(.12, MovementSupport.horizontalSpeed(player));
            double radians = Math.toRadians(travel);
            var feet = player.getBoundingBox().deflate(.05, 0, .05)
                    .move(-Math.sin(radians) * distance, -.08, Math.cos(radians) * distance);
            sneak |= !player.level().getBlockCollisions(player, feet).iterator().hasNext();
        }
        player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), jump, sneak, sprint);
    }

    public boolean shouldSafeWalk(LocalPlayer player) {
        return scaffold.active() && player == owner && s.mode.is("Normal") && s.safeWalk.isEnabled()
                && player.onGround() && !player.input.keyPresses.jump()
                && MovementSupport.controlling(Minecraft.getInstance());
    }

    /** Vanilla can cancel sprint between input sampling and travel, especially after a turn. */
    public void beforeTravel(LocalPlayer player) {
        if (!scaffold.active() || player != owner) return;
        Input input = player.input.keyPresses;
        boolean allowed = input.sprint() && !input.shift() && !player.isUsingItem()
                && (player.getAbilities().mayfly || player.getFoodData().getFoodLevel() > 6);
        if (!allowed || s.sprint.is("Always")) player.setSprinting(allowed);
    }

    private boolean edgeSneak(LocalPlayer player, float travel) {
        long time = now();
        var motion = player.getDeltaMovement();
        double angle = Math.toRadians(travel);
        double x = player.getX() + motion.x - Math.sin(angle) * s.blockEndDistance.getDouble();
        double z = player.getZ() + motion.z + Math.cos(angle) * s.blockEndDistance.getDouble();
        boolean diagonal = ScaffoldBridge.diagonal(travel, 10);
        if (!ScaffoldBridge.supports(player, x, (int)Math.floor(player.getY() - .01), z)) {
            if (!atEdge && s.preventDoubleSneak.isEnabled() && diagonal) {
                cornerHold = true;
                cornerX = player.getBlockX();
                cornerZ = player.getBlockZ();
                cornerSince = time;
            }
            atEdge = true;
            releaseSneak = 0;
            return true;
        }
        if (!atEdge) return false;
        if (cornerHold && (player.getBlockX() == cornerX || player.getBlockZ() == cornerZ)
                && diagonal && s.preventDoubleSneak.isEnabled() && time - cornerSince < 1500) return true;
        cornerHold = false;
        if (releaseSneak == 0) releaseSneak = time + (s.randomizeUnsneak.isEnabled()
                ? sample(s.unsneakRange) : s.unsneakDelay.getInt());
        if (time < releaseSneak) return true;
        clearEdge();
        return false;
    }

    private void clearEdge() {
        atEdge = cornerHold = false;
        releaseSneak = 0;
    }

    public void hud(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (!scaffold.active() || !s.renderCount.isEnabled() || client.player == null) {
            countBar = 0;
            return;
        }
        int total = 0;
        ItemStack icon = ItemStack.EMPTY;
        for (int i = 0; i < 36; i++) {
            var stack = client.player.getInventory().getItem(i);
            int count = ScaffoldBlocks.count(stack);
            total += count;
            if (i < 9 && (icon.isEmpty() || selected == i) && count > 0) icon = stack;
        }
        countBar += (Math.min(1, total / 64f) * 85 - countBar) * .2f;
        VibeFabric.HUD.drawScaffoldCount(graphics, icon, total, Math.round(countBar));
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

    private void releaseBasic() {
        if (basicLease != null) {
            basicLease.close();
            basicLease = null;
        }
    }

    private void reset() {
        releaseBasic();
        blocks.reset();
        bridge = null;
        towerBridge = null;
        startY = Integer.MIN_VALUE;
        owner = null;
        world = null;
        starting = true;
        selected = -1;
        airTicks = 0;
        nextClick = towerBlockedUntil = 0;
        towerJump = false;
        clearEdge();
        placedLine.clear();
        MoveFix.release(OWNER_SCAFFOLD);
        VibeFabric.MODULES.world.clearTimerOverride("scaffold_tower");
    }

    private void tickScaffold(Minecraft client) {
        preview = null;
        LocalPlayer p = client.player;
        if (!scaffold.active() || !MovementSupport.controlling(client) || client.gameMode == null || p.isSpectator()) {
            if (owner != null) reset();
            return;
        }
        boolean useBridge = !s.hypixelRotations();
        if (owner != p || world != client.level || useBridge != (bridge != null)) {
            reset();
            owner = p;
            world = client.level;
            if (useBridge) bridge = new ScaffoldBridge(s, p);
            else towerBridge = new ScaffoldBridge(s, p);
        }
        if (!s.line.isEnabled()) placedLine.clear();
        selected = blocks.select(s, slot -> ScaffoldBlocks.count(p.getInventory().getItem(slot)));
        boolean towerActive = selected >= 0 && !p.isUsingItem() && !client.gameMode.isDestroying()
                && !s.tower.is("None") && client.options.keyJump.isDown()
                && !p.isInWater() && !p.isInLava() && !p.onClimbable() && !p.getAbilities().flying;
        handleTower(p, towerActive);
        if (basicLease != null && (!basicLease.valid() || selected != basicLease.slot())) releaseBasic();
        if (selected < 0 || p.isUsingItem() || client.gameMode.isDestroying()) {
            releaseBasic();
            MoveFix.release(OWNER_SCAFFOLD);
            return;
        }
        var keys = client.options;
        var controller = bridge == null ? towerBridge : bridge;
        boolean verticalTower = towerActive && ((!keys.keyUp.isDown() && !keys.keyDown.isDown()
                && !keys.keyLeft.isDown() && !keys.keyRight.isDown()) || controller.canTower(p));
        if (bridge == null && !towerActive) {
            tickHypixelProfile(client, p);
            return;
        }
        if (!s.switching.silent() && basicLease == null) basicLease = HotbarSwitches.acquire(client, s.switching, selected);
        var hit = controller.update(client, p, OWNER_SCAFFOLD, verticalTower);
        starting = controller.starting();
        if (hit != null) {
            if (place(client, p, hit, false)) {
                if (verticalTower) continueTower(p, hit.getBlockPos().above());
            } else if (s.dragClick.isEnabled() && s.mode.is("Normal")
                    && p.onGround() && !client.options.keyShift.isDown() && ThreadLocalRandom.current().nextBoolean())
                place(client, p, hit, true);
        }
        predict(client, p, controller.height(), controller.support(), !verticalTower && s.holdHeight(keys.keyJump.isDown()));
    }

    private void predict(Minecraft client, LocalPlayer p, int floor, BlockPos support, boolean holdHeight) {
        if (!s.prediction.isEnabled()) return;
        // Count after the placement, including the partial stacks that selection eventually revisits.
        int available = 0;
        for (int i = 0; i < 9; i++) available += ScaffoldBlocks.count(p.getInventory().getItem(i));
        if (available == 0) return;
        float jump = jumpPower(p, (float)(p.getAttributeValue(Attributes.JUMP_STRENGTH) + p.getJumpBoostPower()));
        var path = ScaffoldPrediction.predict(client, s, floor, support, holdHeight, jump, available);
        if (!path.isEmpty()) preview = new ScaffoldPreview(path, s.predictionColor.getArgb(),
                s.predictionFill.getFloat() / 100, s.predictionGlow.isEnabled());
    }

    private void tickHypixelProfile(Minecraft client, LocalPlayer p) {
        boolean jumping = client.options.keyJump.isDown();
        boolean telly = s.hypixelTelly.is("Long") && (!s.hypixelTellyOnJump.isEnabled() || jumping);
        boolean keep = s.hypixelKeepMode.is("Telly B") && (!s.hypixelKeepRmb.isEnabled() || client.options.keyUse.isDown())
                && !(s.hypixelDisableJumpPotion.isEnabled() && p.hasEffect(net.minecraft.world.effect.MobEffects.JUMP_BOOST));
        if (p.onGround() || startY == Integer.MIN_VALUE || !keep || jumping && !telly || p.getY() < startY)
            startY = p.getBlockY() - 1;
        tickHypixelPlacement(client, p, telly);
        if (s.hypixelClickSpeed.getDouble() > 0) predict(client, p, startY, null, keep && (!jumping || telly));
    }

    private void tickHypixelPlacement(Minecraft client, LocalPlayer p, boolean telly) {
        if (p.onGround()) airTicks = 0;
        else airTicks++;
        if (telly && airTicks > 0 && airTicks <= 3) {
            MoveFix.release(OWNER_SCAFFOLD);
            return;
        }
        if (now() < nextClick || s.hypixelClickSpeed.getDouble() <= 0
                || s.hypixelIceThreshold.getDouble() > -.595 && !p.onGround()
                && p.getDeltaMovement().y >= s.hypixelIceThreshold.getDouble()) return;
        int count = s.hypixelMultiPlace.is("Disabled") ? 1 : Integer.parseInt(s.hypixelMultiPlace.getValue());
        var velocity = p.getDeltaMovement().multiply(1, 0, 1).normalize();
        BlockPos target = BlockPos.containing(p.getX(), startY, p.getZ());
        for (int i = 0; i < count; i++) {
            var hit = findSupport(client.level, p, target);
            if (hit == null) break;
            float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), hit.getLocation());
            var cur = MoveFix.angles(p);
            if (s.lessMicro.isEnabled() && Math.abs(RotationMath.difference(wanted[0], cur.yaw())) < 2
                    && Math.abs(wanted[1] - cur.pitch()) < 2) {
                wanted[0] = cur.yaw();
                wanted[1] = cur.pitch();
            }
            if (!MoveFix.request(p, OWNER_SCAFFOLD, 35, wanted[0], wanted[1]) || !place(client, p, hit, false)) {
                if (s.dragClick.isEnabled() && p.onGround() && !telly)
                    p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                break;
            }
            starting = false;
            nextClick = now() + Math.round(1000 / s.hypixelClickSpeed.getDouble());
            if (!blocks.canSpend(ScaffoldBlocks.count(p.getInventory().getItem(selected))) || velocity.lengthSqr() == 0) break;
            target = BlockPos.containing(Vec3.atCenterOf(target).add(velocity));
        }
    }

    private boolean place(Minecraft client, LocalPlayer p, BlockHitResult hit, boolean drag) {
        if (!blocks.canSpend(ScaffoldBlocks.count(p.getInventory().getItem(selected)))) return false;
        try (var temporary = basicLease == null ? HotbarSwitches.acquire(client, s.switching, selected) : null) {
            var lease = basicLease == null ? temporary : basicLease;
            if (lease == null || !lease.valid()) return false;
            var result = lease.perform(() -> client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit));
            if (!result.consumesAction()) return false;
            if (s.swing.isEnabled() || drag) p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            if (s.line.isEnabled()) placedLine.add(hit.getBlockPos().relative(hit.getDirection()));
            return true;
        }
    }

    private void continueTower(LocalPlayer p, BlockPos placed) {
        if (!s.tower.is("NCP") || MovementSupport.moving(p) || now() < towerBlockedUntil) return;
        // Restart only on a successfully placed floor. Without snapping, the small
        // overshoot accumulates and the second jump misses Legacy's restart window.
        double floor = placed.getY() + 1;
        var velocity = p.getDeltaMovement();
        if (velocity.y <= 0 || p.getY() < floor || p.getY() - floor > TOWER_WINDOW
                || !p.level().getBlockState(placed).isCollisionShapeFullBlock(p.level(), placed)) return;
        p.setPos(p.getX(), floor, p.getZ());
        p.setDeltaMovement(velocity.x, TOWER_LIFT, velocity.z);
    }

    public float jumpPower(LocalPlayer player, float vanilla) {
        return towerJump && owner == player && scaffold.active() && s.tower.is("Intave") ? .41f : vanilla;
    }

    private void handleTower(LocalPlayer p, boolean active) {
        towerJump = active;
        var world = VibeFabric.MODULES.world;
        if (active && s.tower.is("Timer")) world.setTimerOverride("scaffold_tower", 1.25);
        else world.clearTimerOverride("scaffold_tower");
        if (!active) return;
        var v = p.getDeltaMovement();
        switch (s.tower.getValue()) {
            case "NCP" -> {
                if (!MovementSupport.moving(p) && now() >= towerBlockedUntil && p.onGround()
                        && p.getY() - Math.floor(p.getY()) <= TOWER_WINDOW) p.setDeltaMovement(v.x, TOWER_LIFT, v.z);
            }
            case "RewoundNovoline" -> {
                if (!MovementSupport.moving(p)) v = new Vec3(0, v.y, 0);
                double top = Math.round(p.getY());
                if (groundBelow(p, .0001)) p.setDeltaMovement(v.x * .9, .41999998688698, v.z * .9);
                else if (v.y > .23 && v.y < .25 && groundBelow(p, .76) && !groundBelow(p, .75))
                    p.setDeltaMovement(v.x, top - p.getY(), v.z);
                else if (Math.abs(p.getY() - top) <= .0001 && !p.isShiftKeyDown()) {
                    // Wait at block height until the next floor is placed.
                    p.setPos(p.getX(), top, p.getZ());
                    p.setDeltaMovement(v.x, 0, v.z);
                }
            }
        }
    }

    private static boolean groundBelow(LocalPlayer p, double distance) {
        return !p.level().noCollision(p, p.getBoundingBox().move(0, -distance, 0));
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
        List<Integer> valid = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (isSolidBlock(stack)) valid.add(i);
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
