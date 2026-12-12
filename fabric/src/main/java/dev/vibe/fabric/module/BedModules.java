package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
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
    public final Option bdPreset = Option.choice("Preset", "Wool", "Wool", "Butterfly", "Layered");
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

        List<Option> bdOpts = new ArrayList<>(List.of(bdPreset, bdOnlyOwnBed, bdMoveToIt, bdRotSpeed, bdPlaceDelay, bdRaycast));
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

    private void tickBedDefender(Minecraft client) {
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (!bedDefender.active() || !MovementSupport.controlling(client) || client.gameMode == null) {
            MoveFix.release(OWNER_DEFENDER);
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (now < nextDefendMs) return;
        BlockPos bed = findNearestBed(level, p, 5.0);
        if (bed == null) {
            MoveFix.release(OWNER_DEFENDER);
            return;
        }
        int slot = VibeFabric.MODULES.world.scaffoldAndBlockIn.selectBlockSlot(p);
        if (slot < 0) return;

        // Place shell around both halves of the bed
        List<BlockPos> shell = new ArrayList<>();
        shell.add(bed.above());
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos side = bed.relative(dir);
            if (level.getBlockState(side).getBlock() instanceof BedBlock) {
                shell.add(side.above());
                for (Direction d2 : Direction.Plane.HORIZONTAL) {
                    BlockPos outer = side.relative(d2);
                    if (!outer.equals(bed)) shell.add(outer);
                }
            } else {
                shell.add(side);
            }
        }
        for (BlockPos target : shell) {
            if (!level.getBlockState(target).canBeReplaced()) continue;
            BlockHitResult hit = ScaffoldAndBlockIn.findSupport(level, p, target);
            if (hit == null) continue;
            float[] wanted = CombatSupport.rotationsTo(p.getEyePosition(), hit.getLocation());
            MoveFix.Angles cur = MoveFix.angles(p);
            float maxTurn = (float) bdRotSpeed.upper();
            float yaw = cur.yaw() + RotationMath.clamp(RotationMath.difference(wanted[0], cur.yaw()), -maxTurn, maxTurn);
            float pitch = cur.pitch() + RotationMath.clamp(wanted[1] - cur.pitch(), -maxTurn, maxTurn);
            MoveFix.request(p, OWNER_DEFENDER, 31, yaw, pitch);
            try (var lease = HotbarSwitches.acquire(client, bdSwitching, slot)) {
                if (lease != null && lease.valid()) {
                    lease.perform(() -> client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit));
                    p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                    nextDefendMs = now + bdPlaceDelay.number();
                    return;
                }
            }
        }
        MoveFix.release(OWNER_DEFENDER);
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
