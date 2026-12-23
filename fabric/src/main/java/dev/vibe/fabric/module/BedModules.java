package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import dev.vibe.inventory.ItemSwitching;
import dev.vibe.movement.OrbitSteering;
import java.util.ArrayList;
import java.util.Map;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.vibe.fabric.module.BedDefenseLayout.Material;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's BedAuraModule and BedDefenderModule. */
public final class BedModules {
    private static final String OWNER_BEDAURA = "bedaura";
    private static final String OWNER_DEFENDER = "beddefender";

    // BedAura
    public final ItemSwitching bedAuraSwitching;
    public final Option baMode = Option.choice("Mode", "Raycast", "Raycast", "Vanilla", "Hypixel");
    public final Option baRange = Option.decimal("Range", 5.0, 2.0, 8.0, 0.1);
    public final Option baFov = Option.number("FOV", 180, 30, 360, 1);
    public final Option baScanRate = Option.number("Scan Rate (ms)", 250, 50, 2000, 25);
    public final Option baSwitchBack = Option.toggle("Switch Back", true);
    public final Option baOwnBed = Option.toggle("Own Bed", true);
    public final Option baRenderTarget = Option.toggle("Render Target", true);
    public final Option baTargetColor = Option.color("Target Color", "#FF4F6D").when(baRenderTarget::on);
    public final Module bedAura;

    // Bed Defender
    public final Option manager = Option.toggle("Open Layout Manager", false);
    public final Option bdPreset = Option.choice("Preset", "Wool", java.util.stream.Stream.concat(
            BedDefenseLayout.PRESETS.stream(), java.util.stream.Stream.of("Custom")).toArray(String[]::new)).when(() -> false);
    public final Option mirrorX = Option.toggle("Mirror Horizontally", false).when(() -> false);
    public final Option mirrorZ = Option.toggle("Mirror Vertically", false).when(() -> false);
    private final dev.vibe.setting.JsonSetting customLayout = new dev.vibe.setting.JsonSetting("Custom Layout");
    private final dev.vibe.setting.JsonSetting savedPresets = new dev.vibe.setting.JsonSetting("Saved Presets");
    private BlockPos defenseBed;
    private ClientLevel defenseWorld;
    private long nextFind;
    private Map<BlockPos, Material> layout;
    private String layoutKey;
    private Vec3 defenseApproach;
    private long nextApproachScan;
    public final Option bdOnlyOwnBed = Option.toggle("Only Own Bed", true);
    public final Option bdMoveToIt = Option.toggle("Move to It", false);
    public final Option bdRotSpeed = Option.range("Rotation Speed", 45, 70, 5, 180, 1);
    public final Option bdPlaceDelay = Option.number("Place Delay (ms)", 125, 0, 1000, 5);
    public final Option bdRaycast = Option.toggle("Raycast", true);
    public final ItemSwitching bdSwitching;
    public final Module bedDefender;

    private BlockPos bedPos;
    private BlockPos miningTarget;

    public float breakProgress(Minecraft client) {
        if (!bedAura.active() || miningTarget == null || client.gameMode == null || !client.gameMode.isDestroying()) return -1;
        var destroy = (dev.vibe.fabric.mixin.DestroyProgressAccess) client.gameMode;
        return miningTarget.equals(destroy.vibe$destroyBlockPos()) ? destroy.vibe$progress() : -1;
    }

    public boolean ownsMining(Minecraft client) {
        return bedAura.active() && miningTarget != null && client.player != null && client.level != null
                && client.gui.screen() == null && !client.player.isUsingItem()
                && !client.options.keyAttack.isDown();
    }
    private long nextBedScanMs;
    private HotbarSwitches.Lease bedToolLease;
    private long nextDefendMs;

    public BedModules() {
        List<Option> baOpts = new ArrayList<>();
        bedAuraSwitching = new ItemSwitching(s -> baOpts.add(Option.legacy(s)), "Basic");
        baOpts.addAll(List.of(baMode, baRange, baFov, baScanRate, baSwitchBack, baOwnBed, baRenderTarget, baTargetColor));
        bedAura = Modules.toggle("BedAura", "World",
                "Mines beds directly or clears their defences", false,
                baOpts.toArray(Option[]::new));

        List<Option> bdOpts = new ArrayList<>(List.of(manager, bdPreset, bdOnlyOwnBed, bdMoveToIt, bdRotSpeed, bdPlaceDelay, bdRaycast,
                mirrorX, mirrorZ, Option.legacy(customLayout), Option.legacy(savedPresets)));
        bdSwitching = new ItemSwitching(s -> bdOpts.add(Option.legacy(s)), "Basic");
        bedDefender = Modules.toggle("Bed Defender", "World",
                "Build your selected defense around a nearby bed", false,
                bdOpts.toArray(Option[]::new));
    }

    public void tick(Minecraft client) {
        tickBedAura(client);
        tickBedDefender(client);
    }

    public void render() {
        if (bedAura.active() && baRenderTarget.on() && miningTarget != null) {
            int base = baTargetColor.argb();
            int outline = 0xDD000000 | (base & 0x00FFFFFF);
            int fill = 0x44000000 | (base & 0x00FFFFFF);
            Gizmos.cuboid(miningTarget, GizmoStyle.strokeAndFill(outline, 2.0f, fill));
        }
    }

    private void tickBedAura(Minecraft client) {
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (!bedAura.active() || !MovementSupport.controlling(client) || client.gameMode == null
                || p.isUsingItem() || client.options.keyAttack.isDown()) {
            resetBedAura();
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (baOwnBed.on() && client.hasSingleplayerServer() && now >= nextSpawnCheck) {
            refreshSpawn(client);
            nextSpawnCheck = now + 250;
        }
        if (baOwnBed.on() && client.hasSingleplayerServer() && spawnWorld != level) {
            resetBedAura();
            return;
        }
        if (bedPos == null || !(level.getBlockState(bedPos).getBlock() instanceof BedBlock)
                || protectedBed(level, p, bedPos)
                || p.getEyePosition().distanceToSqr(Vec3.atCenterOf(bedPos)) > baRange.decimal() * baRange.decimal()) {
            bedPos = null;
            if (now >= nextBedScanMs) {
                bedPos = findNearestBed(level, p, baRange.decimal());
                nextBedScanMs = now + baScanRate.number();
            }
        }
        if (bedPos == null) {
            resetBedAura();
            return;
        }
        BlockPos breakPos = selectBreakTarget(level, p, bedPos);
        if (breakPos == null || protectedBed(level, p, breakPos)) {
            resetBedAura();
            return;
        }
        miningTarget = breakPos;
        Vec3 center = Vec3.atCenterOf(breakPos);
        float[] rot = CombatSupport.rotationsTo(p.getEyePosition(), center);
        if (Math.abs(RotationMath.difference(rot[0], p.getYRot())) > baFov.number() * 0.5f) {
            resetBedAura();
            return;
        }
        if (!MoveFix.request(p, OWNER_BEDAURA, 32, rot[0], rot[1])) {
            resetBedAura();
            return;
        }
        int tool = VibeFabric.MODULES.world.autoToolAndWater.bestToolForBlock(p, level.getBlockState(breakPos));
        if (bedToolLease == null || bedToolLease.slot() != tool || !bedToolLease.valid()) {
            if (bedToolLease != null) bedToolLease.close();
            bedToolLease = HotbarSwitches.acquire(client, bedAuraSwitching, tool);
        }
        Direction face = Direction.getApproximateNearest(p.getEyePosition().subtract(center));
        if (bedToolLease != null && bedToolLease.valid()) {
            bedToolLease.perform(() -> {
                if (!client.gameMode.isDestroying()) client.gameMode.startDestroyBlock(breakPos, face);
                else client.gameMode.continueDestroyBlock(breakPos, face);
                p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                return null;
            });
        }
    }

    private void resetBedAura() {
        var client = Minecraft.getInstance();
        if (miningTarget != null && client.gameMode != null && !client.options.keyAttack.isDown())
            client.gameMode.stopDestroyBlock();
        miningTarget = null;
        MoveFix.release(OWNER_BEDAURA);
        if (bedToolLease != null) {
            bedToolLease.close();
            bedToolLease = null;
        }
    }

    public Map<BlockPos, Material> readLayout(String name) {
        return BedDefenseLayout.CUSTOM.equals(name) ? BedDefenseLayout.decode(customLayout.getValue()) : BedDefenseLayout.preset(name);
    }

    public String activePreset() { return bdPreset.value(); }

    public Map<BlockPos, Material> defensePreview(ClientLevel level) {
        if (!bedDefender.active() || level == null || level != defenseWorld || layout == null || !validDefenseBed(level, defenseBed)) return Map.of();
        var facing = level.getBlockState(defenseBed).getValue(BedBlock.FACING);
        var remaining = new java.util.LinkedHashMap<BlockPos, Material>();
        layout.forEach((cell, material) -> {
            var position = BedDefenseLayout.toWorld(defenseBed, facing, cell);
            if (fillable(level, position, material)) remaining.put(position, material);
        });
        return remaining;
    }

    public void applyLayout(String name, Map<BlockPos, Material> blocks) {
        if (BedDefenseLayout.CUSTOM.equals(name)) customLayout.setValue(BedDefenseLayout.encode(blocks));
        bdPreset.set(name);
    }

    public List<String> savedPresetNames() {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : savedPresets.getValue().entrySet()) {
            if (entry.getValue().isJsonObject()) names.add(entry.getKey());
        }
        return names;
    }

    public Map<BlockPos, Material> readSavedPreset(String name) {
        return BedDefenseLayout.decode(savedPresets.getValue().getAsJsonObject(name));
    }

    public boolean savePreset(String name, Map<BlockPos, Material> blocks) {
        String key = name.trim();
        if (key.isEmpty() || key.length() > 32) return false;
        JsonObject presets = savedPresets.getValue();
        for (String saved : savedPresetNames()) {
            if (saved.equalsIgnoreCase(key)) {
                key = saved;
                break;
            }
        }
        if (!presets.has(key) && presets.entrySet().size() >= 16) return false;
        JsonObject updated = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : presets.entrySet()) updated.add(entry.getKey(), entry.getValue());
        updated.add(key, BedDefenseLayout.encode(blocks));
        savedPresets.setValue(updated);
        return true;
    }

    private boolean sneakForBed;
    private BlockPos spawnBed;
    private ClientLevel spawnWorld;
    private boolean readingSpawn;
    private long nextSpawnCheck;

    public void input(LocalPlayer player) {
        if (!sneakForBed || !bedDefender.active() || defenseWorld != player.level()) return;
        var keys = player.input.keyPresses;
        player.input.keyPresses = new net.minecraft.world.entity.player.Input(keys.forward(), keys.backward(),
                keys.left(), keys.right(), keys.jump(), true, keys.sprint());
    }

    private void refreshSpawn(Minecraft client) {
        var server = client.getSingleplayerServer();
        var level = client.level;
        if (server == null || readingSpawn) return;
        var uuid = client.player.getUUID();
        readingSpawn = true;
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(uuid);
            var spawn = player == null ? null : player.getRespawnConfig();
            client.execute(() -> {
                readingSpawn = false;
                if (level != client.level) return;
                spawnWorld = level;
                spawnBed = spawn != null && spawn.respawnData().dimension().equals(level.dimension())
                        ? spawn.respawnData().pos() : null;
            });
        });
    }

    private record DefenseCell(BlockPos cell, BlockPos position, Material material, int slot) { }
    private record DefensePlacement(DefenseCell cell, BlockHitResult hit) { }

    private static boolean fillable(ClientLevel level, BlockPos pos, Material material) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        return state.canBeReplaced() && (material != Material.WATER || !state.getFluidState().isSource()
                && !level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos));
    }

    private BlockHitResult support(ClientLevel level, LocalPlayer player, Vec3 eyes, DefenseCell cell) {
        double reach = cell.material() == Material.WATER ? Math.min(player.blockInteractionRange(), 5) : player.blockInteractionRange();
        double nearest = reach * reach;
        BlockHitResult best = null;
        for (Direction face : Direction.values()) {
            var anchor = cell.position().relative(face.getOpposite());
            if (!level.hasChunkAt(anchor)) continue;
            var state = level.getBlockState(anchor);
            if (state.canBeReplaced() || state.getMenuProvider(level, anchor) != null) continue;
            if (state.getBlock() instanceof BedBlock && (face != Direction.UP || !BedDefenseLayout.roof(cell.cell()))) continue;
            var shape = state.getCollisionShape(level, anchor);
            if (shape.isEmpty()) continue;
            var bounds = shape.bounds().move(anchor);
            var center = bounds.getCenter();
            var point = center.add(face.getStepX() * bounds.getXsize() * .49, face.getStepY() * bounds.getYsize() * .49,
                    face.getStepZ() * bounds.getZsize() * .49);
            double distance = point.distanceToSqr(eyes);
            if (distance > nearest) continue;
            var trace = bdRaycast.on() || cell.material() == Material.WATER
                    ? level.clip(new ClipContext(eyes, point, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player))
                    : shape.clip(eyes, point, anchor);
            if (trace != null && trace.getType() == HitResult.Type.BLOCK && trace.getBlockPos().equals(anchor) && trace.getDirection() == face) {
                nearest = distance;
                best = trace;
            }
        }
        return best;
    }

    private List<DefenseCell> missingDefense(ClientLevel level, LocalPlayer player, Direction facing) {
        var inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        var slots = new java.util.EnumMap<Material, Integer>(Material.class);
        for (var material : Material.values()) {
            if (material.matches(inventory.getItem(selected))) slots.put(material, selected);
            else for (int slot = 0; slot < 9; slot++) {
                if (!material.matches(inventory.getItem(slot))) continue;
                slots.put(material, slot);
                break;
            }
        }
        var missing = new ArrayList<DefenseCell>();
        layout.forEach((cell, material) -> {
            Integer slot = slots.get(material);
            if (slot == null) return;
            BlockPos pos = BedDefenseLayout.toWorld(defenseBed, facing, cell);
            if (fillable(level, pos, material)) missing.add(new DefenseCell(cell, pos, material, slot));
        });
        return missing;
    }

    private DefensePlacement planDefense(ClientLevel level, LocalPlayer player, Vec3 eyes, AABB body,
                                         List<DefenseCell> missing, boolean first) {
        DefensePlacement best = null;
        double bestCost = Double.POSITIVE_INFINITY;
        for (var cell : missing) {
            boolean water = cell.material() == Material.WATER;
            if (!water && body.intersects(new AABB(cell.position()))) continue;
            var hit = support(level, player, eyes, cell);
            if (hit == null) continue;
            double cost = eyes.distanceToSqr(hit.getLocation()) + 32 * cell.cell().getY() + (water ? 64 : 0);
            if (first) return new DefensePlacement(cell, hit);
            if (cost < bestCost) {
                bestCost = cost;
                best = new DefensePlacement(cell, hit);
            }
        }
        return best;
    }

    private static boolean safeDefenseStep(ClientLevel level, LocalPlayer player, AABB body) {
        return MovementSupport.loaded(level, body.inflate(0, .1, 0)) && level.noBlockCollision(player, body)
                && !level.noBlockCollision(player, body.move(0, -.10, 0)) && !level.containsAnyLiquid(body);
    }

    private Vec3 findDefenseApproach(ClientLevel level, LocalPlayer player, List<DefenseCell> missing) {
        var towardBed = Vec3.atCenterOf(defenseBed).subtract(player.position());
        double angle = Math.atan2(towardBed.z, towardBed.x);
        double closest = 8.5;
        Vec3 best = null;
        for (int direction = 0; direction < 12; direction++) {
            double heading = angle + direction * Math.PI / 6;
            for (double distance = .25; distance < closest; distance += .25) {
                var step = new Vec3(Math.cos(heading) * distance, 0, Math.sin(heading) * distance);
                var body = player.getBoundingBox().move(step);
                if (!safeDefenseStep(level, player, body)) break;
                if (distance % .5 != 0 || planDefense(level, player, player.getEyePosition().add(step), body, missing, true) == null) continue;
                closest = distance;
                best = player.position().add(step);
                break;
            }
        }
        return best;
    }

    private static boolean validDefenseBed(ClientLevel level, BlockPos foot) {
        if (foot == null || !level.hasChunkAt(foot)) return false;
        var state = level.getBlockState(foot);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.FOOT) return false;
        Direction facing = state.getValue(BedBlock.FACING);
        var head = foot.relative(facing);
        if (!level.hasChunkAt(head)) return false;
        var headState = level.getBlockState(head);
        return headState.getBlock() == state.getBlock() && headState.getValue(BedBlock.PART) == BedPart.HEAD
                && headState.getValue(BedBlock.FACING) == facing;
    }

    private BlockPos findDefenseBed(Minecraft client) {
        var p = client.player;
        var level = client.level;
        double reach = p.blockInteractionRange();
        double range = reach + BedDefenseLayout.RADIUS + 1;
        int radius = (int)Math.ceil(range), vertical = (int)Math.ceil(reach) + 2;
        int team = 0;
        if (bdOnlyOwnBed.on() && client.hasSingleplayerServer()) {
            refreshSpawn(client);
            if (spawnWorld != level) return null;
        }
        if (bdOnlyOwnBed.on() && !client.hasSingleplayerServer()) {
            team = BedColors.closest(VibeFabric.MODULES.targets.teamColor(p));
            if (team == 0) return null;
        }
        var origin = BlockPos.containing(p.getEyePosition());
        double nearest = range * range;
        BlockPos result = null;
        for (var pos : BlockPos.betweenClosed(origin.offset(-radius, -vertical, -radius), origin.offset(radius, vertical, radius))) {
            if (!validDefenseBed(level, pos)) continue;
            var state = level.getBlockState(pos);
            if (bdOnlyOwnBed.on() && spawnWorld == level && spawnBed != null && !spawnBed.equals(pos)
                    && !spawnBed.equals(pos.relative(state.getValue(BedBlock.FACING)))) continue;
            double d = p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
            if (d >= nearest || team != 0 && team != BedColors.nearest(level, pos)) continue;
            nearest = d;
            result = pos.immutable();
        }
        return result;
    }

    private void tickBedDefender(Minecraft client) {
        sneakForBed = false;
        MoveFix.clearForcedMovement(OWNER_DEFENDER);
        if (manager.on()) {
            manager.set("Off");
            client.gui.setScreen(new dev.vibe.fabric.screen.DefenseScreen(client.gui.screen(), this));
        }
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (!bedDefender.active() || !MovementSupport.controlling(client) || client.gameMode == null || client.gui.screen() != null) {
            MoveFix.release(OWNER_DEFENDER);
            defenseBed = null;
            defenseApproach = null;
            if (level != spawnWorld) { spawnBed = null; spawnWorld = null; }
            nextFind = nextDefendMs = nextApproachScan = 0;
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (defenseWorld != level || now >= nextFind) {
            var oldBed = defenseBed;
            defenseWorld = level;
            defenseBed = findDefenseBed(client);
            nextFind = now + 350;
            if (!java.util.Objects.equals(oldBed, defenseBed)) {
                defenseApproach = null;
                nextApproachScan = 0;
            }
        }
        if (!validDefenseBed(level, defenseBed)) {
            MoveFix.release(OWNER_DEFENDER);
            return;
        }
        var facing = level.getBlockState(defenseBed).getValue(BedBlock.FACING);
        String key = activePreset() + customLayout.getValue();
        if (!key.equals(layoutKey)) {
            layout = readLayout(activePreset());
            layoutKey = key;
            defenseApproach = null;
            nextApproachScan = 0;
        }
        if (now < nextDefendMs || p.isUsingItem() || client.gameMode.isDestroying() || client.options.keyAttack.isDown()
                || client.options.keyUse.isDown() || p.isSpectator() || p.isSleeping() || MoveFix.hasForcedMovement()
                || MoveFix.hasOtherRotationOwner(OWNER_DEFENDER) || VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.active()) {
            defenseApproach = null;
            MoveFix.release(OWNER_DEFENDER);
            return;
        }
        var missing = missingDefense(level, p, facing);
        var plan = planDefense(level, p, p.getEyePosition(), p.getBoundingBox(), missing, false);
        if (plan == null) {
            MoveFix.release(OWNER_DEFENDER);
            var options = client.options;
            if (bdMoveToIt.on() && !missing.isEmpty() && p.onGround() && !options.keyUp.isDown() && !options.keyDown.isDown()
                    && !options.keyLeft.isDown() && !options.keyRight.isDown() && !options.keyJump.isDown() && !options.keyShift.isDown())
                steerDefense(level, p, missing, now);
            else defenseApproach = null;
            return;
        }
        defenseApproach = null;
        var hit = plan.hit();
        float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), hit.getLocation());
        var cur = MoveFix.angles(p);
        float maxTurn = (float)(bdRotSpeed.lower() + Math.random() * (bdRotSpeed.upper() - bdRotSpeed.lower()));
        float dy = RotationMath.difference(wanted[0], cur.yaw()), dp = wanted[1] - cur.pitch();
        float yaw = cur.yaw() + RotationMath.clamp(dy, -maxTurn, maxTurn);
        float pitch = cur.pitch() + RotationMath.clamp(dp, -maxTurn, maxTurn);
        if (!MoveFix.request(p, OWNER_DEFENDER, 31, yaw, pitch)) return;
        sneakForBed = BedDefenseLayout.roof(plan.cell().cell()) && level.getBlockState(hit.getBlockPos()).getBlock() instanceof BedBlock;
        if (Math.abs(dy) > 2 || Math.abs(dp) > 2 || sneakForBed && !p.isShiftKeyDown()) return;
        try (var lease = HotbarSwitches.acquire(client, bdSwitching, plan.cell().slot())) {
            if (lease == null || !lease.valid()) return;
            var result = lease.perform(() -> plan.cell().material() == Material.WATER
                    ? useDefenseWater(client, p, yaw, pitch)
                    : client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit));
            if (result.consumesAction()) p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            nextDefendMs = now + bdPlaceDelay.number();
        }
    }

    private static net.minecraft.world.InteractionResult useDefenseWater(Minecraft client, LocalPlayer player,
                                                                         float yaw, float pitch) {
        float currentYaw = player.getYRot(), currentPitch = player.getXRot();
        try {
            player.setYRot(yaw);
            player.setXRot(pitch);
            return client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        } finally {
            player.setYRot(currentYaw);
            player.setXRot(currentPitch);
        }
    }

    private void steerDefense(ClientLevel level, LocalPlayer player, List<DefenseCell> missing, long now) {
        if (now >= nextApproachScan) {
            defenseApproach = findDefenseApproach(level, player, missing);
            nextApproachScan = now + 250;
        }
        if (defenseApproach == null) return;
        var offset = defenseApproach.subtract(player.position());
        double distance = Math.hypot(offset.x, offset.z);
        if (distance < .09 || Math.abs(offset.y) > .10) {
            defenseApproach = null;
            return;
        }
        var step = offset.multiply(1, 0, 1).scale(Math.min(1, .42 / distance));
        if (!safeDefenseStep(level, player, player.getBoundingBox().move(step))) {
            defenseApproach = null;
            return;
        }
        var keys = OrbitSteering.analogKeys(step.x * 1.8, step.z * 1.8, player.getYRot());
        MoveFix.setForcedMovement(OWNER_DEFENDER, keys[0], keys[1], false);
    }

    private BlockPos selectBreakTarget(ClientLevel level, LocalPlayer p, BlockPos bed) {
        if (!baMode.value().equals("Raycast")) return bed;
        HitResult hit = level.clip(new ClipContext(p.getEyePosition(), Vec3.atCenterOf(bed),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (hit instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockState st = level.getBlockState(bhr.getBlockPos());
            if (!st.isAir() && st.getDestroySpeed(level, bhr.getBlockPos()) >= 0f) {
                return bhr.getBlockPos();
            }
        }
        return bed;
    }

    private boolean protectedBed(ClientLevel level, LocalPlayer player, BlockPos pos) {
        if (!baOwnBed.on()) return false;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock bed)) return false;
        var foot = state.getValue(BedBlock.PART) == BedPart.HEAD
                ? pos.relative(state.getValue(BedBlock.FACING).getOpposite()) : pos;
        if (spawnWorld == level && spawnBed != null
                && (spawnBed.equals(foot) || spawnBed.equals(foot.relative(state.getValue(BedBlock.FACING))))) return true;
        boolean legacy = ViaFabricProtocols.usesLegacyMelee(player.connection.getConnection());
        int teamColor = player.getTeam() == null ? 0
                : player.getTeam().getColor().map(color -> 0xFF000000 | color.rgb()).orElse(0);
        if (teamColor == 0) teamColor = VibeFabric.MODULES.targets.teamColor(player);
        int team = legacy ? BedColors.fromLegacyNameColor(teamColor) : BedColors.closest(teamColor);
        if (team == 0) return false;
        int wool = BedColors.nearest(level, foot);
        // Legacy servers encode the team in nearby wool. Modern beds also carry their own color.
        return team == wool || !legacy && team == BedColors.of(bed.getColor());
    }

    private BlockPos findNearestBed(ClientLevel level, LocalPlayer p, double range) {
        int r = (int) Math.ceil(range);
        BlockPos origin = p.blockPosition();
        BlockPos best = null;
        double bestDist = range * range;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
            if (level.getBlockState(pos).getBlock() instanceof BedBlock && !protectedBed(level, p, pos)) {
                double d = p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
                if (d < bestDist) {
                    bestDist = d;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }
}
