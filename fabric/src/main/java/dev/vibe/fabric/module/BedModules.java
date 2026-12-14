package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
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
    public final Option baOwnBed = Option.toggle("Own Bed", false);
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
        if (bedPos == null || !(level.getBlockState(bedPos).getBlock() instanceof BedBlock)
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
        if (breakPos == null) {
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
        MoveFix.request(p, OWNER_BEDAURA, 32, rot[0], rot[1]);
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

    private BlockHitResult support(ClientLevel level, LocalPlayer player, BlockPos target) {
        var eyes = player.getEyePosition();
        for (Direction side : Direction.values()) {
            var anchor = target.relative(side);
            var state = level.getBlockState(anchor);
            if (state.canBeReplaced()) continue;
            var shape = state.getShape(level, anchor);
            if (shape.isEmpty()) continue;
            var face = side.getOpposite();
            var bounds = shape.bounds().move(anchor);
            var center = bounds.getCenter();
            var point = center.add(face.getStepX() * bounds.getXsize() * .5, face.getStepY() * bounds.getYsize() * .5,
                    face.getStepZ() * bounds.getZsize() * .5);
            if (point.distanceTo(eyes) > player.blockInteractionRange()) continue;
            if (!bdRaycast.on()) return new BlockHitResult(point, face, anchor, false);
            var trace = level.clip(new ClipContext(eyes, point.lerp(center, .01), ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE, player));
            if (trace.getType() == HitResult.Type.BLOCK && trace.getBlockPos().equals(anchor) && trace.getDirection() == face)
                return trace;
        }
        return null;
    }

    private BlockPos findDefenseBed(Minecraft client) {
        var p = client.player;
        var level = client.level;
        int range = bdMoveToIt.on() ? 12 : 7;
        int team = 0;
        if (bdOnlyOwnBed.on() && client.hasSingleplayerServer()) {
            refreshSpawn(client);
            if (spawnWorld != level) return null;
        }
        if (bdOnlyOwnBed.on() && !client.hasSingleplayerServer()) {
            team = BedColors.closest(VibeFabric.MODULES.targets.teamColor(p));
            if (team == 0) return null;
        }
        var origin = p.blockPosition();
        double nearest = range * range;
        BlockPos result = null;
        for (var pos : BlockPos.betweenClosed(origin.offset(-range, -5, -range), origin.offset(range, 5, range))) {
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BedBlock)
                    || state.getValue(BedBlock.PART) != net.minecraft.world.level.block.state.properties.BedPart.FOOT) continue;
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
            if (level != spawnWorld) { spawnBed = null; spawnWorld = null; }
            nextFind = 0;
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (now < nextDefendMs) return;
        if (defenseWorld != level || now >= nextFind) {
            defenseWorld = level;
            defenseBed = findDefenseBed(client);
            nextFind = now + 300;
        }
        if (defenseBed == null || !(level.getBlockState(defenseBed).getBlock() instanceof BedBlock)) {
            MoveFix.release(OWNER_DEFENDER);
            return;
        }
        var facing = level.getBlockState(defenseBed).getValue(BedBlock.FACING);
        String key = activePreset() + customLayout.getValue();
        if (!key.equals(layoutKey)) {
            layout = readLayout(activePreset());
            layoutKey = key;
        }
        Vec3 approach = null;
        for (var entry : layout.entrySet()) {
            BlockPos target = BedDefenseLayout.toWorld(defenseBed, facing, entry.getKey());
            Material material = entry.getValue();
            if (!level.getBlockState(target).canBeReplaced() || material.matches(level.getBlockState(target).getBlock())) continue;
            int slot = p.getInventory().getSelectedSlot();
            if (!material.matches(p.getInventory().getItem(slot))) {
                slot = 0;
                while (slot < 9 && !material.matches(p.getInventory().getItem(slot))) slot++;
                if (slot == 9) continue;
            }
            if (p.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(target))) continue;
            Vec3 center = Vec3.atCenterOf(target);
            if (center.distanceTo(p.getEyePosition()) > p.blockInteractionRange()) {
                if (approach == null || center.distanceToSqr(p.position()) < approach.distanceToSqr(p.position())) approach = center;
                continue;
            }
            BlockHitResult hit = support(level, p, target);
            if (hit == null) continue;
            sneakForBed = level.getBlockState(hit.getBlockPos()).getBlock() instanceof BedBlock;
            if (sneakForBed && !p.isShiftKeyDown()) return;
            float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), hit.getLocation());
            var cur = MoveFix.angles(p);
            float maxTurn = (float)(bdRotSpeed.lower() + Math.random() * (bdRotSpeed.upper() - bdRotSpeed.lower()));
            float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(wanted[0], cur.yaw()), -maxTurn, maxTurn);
            float pitch = cur.pitch() + RotationMath.clamp(wanted[1] - cur.pitch(), -maxTurn, maxTurn);
            if (!MoveFix.request(p, OWNER_DEFENDER, 31, yaw, pitch)
                    || Math.abs(RotationMath.difference(wanted[0], cur.yaw())) > 2 || Math.abs(wanted[1] - cur.pitch()) > 2) return;
            try (var lease = HotbarSwitches.acquire(client, bdSwitching, slot)) {
                if (lease == null || !lease.valid()) return;
                var result = lease.perform(() -> material == Material.WATER
                        ? client.gameMode.useItem(p, InteractionHand.MAIN_HAND)
                        : client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit));
                if (result.consumesAction()) p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                nextDefendMs = now + bdPlaceDelay.number();
                return;
            }
        }
        MoveFix.release(OWNER_DEFENDER);
        if (bdMoveToIt.on() && approach != null) {
            Vec3 delta = approach.subtract(p.position()).multiply(1, 0, 1).normalize();
            var step = p.getBoundingBox().move(delta.scale(.45));
            if (!level.noBlockCollision(p, step.move(0, -.55, 0)) && level.noBlockCollision(p, step)) {
                double radians = Math.toRadians(CombatSupport.rotationsTo(p.position(), approach)[0] - p.getYRot());
                MoveFix.setForcedMovement(OWNER_DEFENDER, (float)Math.cos(radians), (float)-Math.sin(radians), false);
            }
        }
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

    private static BlockPos findNearestBed(ClientLevel level, LocalPlayer p, double range) {
        int r = (int) Math.ceil(range);
        BlockPos origin = p.blockPosition();
        BlockPos best = null;
        double bestDist = range * range;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
            if (level.getBlockState(pos).getBlock() instanceof BedBlock) {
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
