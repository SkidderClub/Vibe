package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's AimAssistModule with identical settings and target scoring. */
public final class AimAssistModule {
    public final Option modes = Option.multi("Modes", List.of("Aim", "Boost"), List.of("Aim"));
    public final Option mode = Option.choice("Mode", "Simple", "Simple", "Adaptive").when(() -> modes.selected("Aim"));
    public final Option requireMouseDown = Option.toggle("Require Mouse Down", true);
    public final Option aimVertically = Option.toggle("Aim Vertically", false);
    public final Option boostTowards = Option.decimal("Boost Towards", 1.5, 1.0, 3.0, 0.05).when(() -> modes.selected("Boost"));
    public final Option slowAway = Option.decimal("Slow Away", 0.45, 0.0, 1.0, 0.05).when(() -> modes.selected("Boost"));
    public final Option strafeIncrease = Option.toggle("Strafe Increase", false);
    public final Option checkBlockBreak = Option.toggle("Check Block Break", false);
    public final Option breakBlocksWhitelist = Option.toggle("Break Blocks Whitelist", false).when(checkBlockBreak::on);
    public final Option breakBlockItems = Option.multi("Break Block Items",
            List.of("Pickaxes", "Shovels", "Axes"), List.of("Pickaxes", "Shovels"))
            .when(() -> checkBlockBreak.on() && breakBlocksWhitelist.on());
    public final Option limitToItems = Option.toggle("Limit To Items", false);
    public final Option allowedItems = Option.multi("Allowed Items",
            List.of("Swords", "Axes", "Tools", "Bows"), List.of("Swords")).when(limitToItems::on);
    public final Option verticalSpeed = Option.decimal("Vertical Speed", 5.0, 1.0, 10.0, 0.1).when(aimVertically::on);
    public final Option horizontalSpeed = Option.decimal("Horizontal Speed", 5.0, 1.0, 10.0, 0.1);
    public final Option maxAngle = Option.number("Max Angle", 180, 1, 360, 1);
    public final Option yawDeadzone = Option.decimal("Yaw Deadzone", 0.35, 0.0, 12.0, 0.05);
    public final Option pitchDeadzone = Option.decimal("Pitch Deadzone", 0.25, 0.0, 12.0, 0.05).when(aimVertically::on);
    public final Option distance = Option.decimal("Distance", 5.0, 1.0, 8.0, 0.1);
    public final Option throughWalls = Option.toggle("Through Walls", true);
    public final Option targetArea = Option.choice("Target Area", "Center", "Center", "Closest");
    public final Option targetMode = Option.choice("Target Mode", "Yaw", "Yaw", "Distance", "Armor", "Threat", "Health");

    public final Module module = Modules.toggle("AimAssist", "Combat", "Smoothly aims at the best Vibe target", false,
            modes, mode, requireMouseDown, aimVertically, boostTowards, slowAway, strafeIncrease,
            checkBlockBreak, breakBlocksWhitelist, breakBlockItems, limitToItems, allowedItems,
            verticalSpeed, horizontalSpeed, maxAngle, yawDeadzone, pitchDeadzone, distance,
            throughWalls, targetArea, targetMode);

    private LivingEntity target;
    private float previousYaw, previousPitch;
    private boolean hasPreviousYaw;

    public LivingEntity target() { return target; }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        if (!module.active() || !modes.selected("Aim") && !modes.selected("Boost") || p == null || client.level == null || client.gui.screen() != null
                || (requireMouseDown.on() && !client.options.keyAttack.isDown()) || !canAim(client, p)) {
            target = null;
            hasPreviousYaw = false;
            return;
        }
        target = findBestTarget(client, p);
        if (target == null) { hasPreviousYaw = false; return; }
        boolean closest = targetArea.value().equals("Closest");
        float[] rot = CombatSupport.rotationsTo(p.getEyePosition(), CombatSupport.aimPoint(p, target, closest, closest));
        float yawDelta = RotationMath.difference(rot[0], p.getYRot());
        float pitchDelta = rot[1] - p.getXRot();
        if (Math.abs(yawDelta) <= yawDeadzone.decimal()) yawDelta = 0f;
        if (Math.abs(pitchDelta) <= pitchDeadzone.decimal()) pitchDelta = 0f;
        float multiplier = strafeIncrease.on() && Math.abs(p.input.getMoveVector().x) > .01f ? 1.6f : 1;
        p.setYRot(p.getYRot() + correction(yawDelta, RotationMath.difference(p.getYRot(), previousYaw),
                (float)horizontalSpeed.decimal(), multiplier));
        if (aimVertically.on()) p.setXRot(RotationMath.clamp(p.getXRot() + correction(pitchDelta,
                p.getXRot() - previousPitch, (float)verticalSpeed.decimal(), 1), -90f, 90f));
        previousPitch = p.getXRot();
        previousYaw = p.getYRot();
        hasPreviousYaw = true;
    }

    private float correction(float error, float motion, float configured, float multiplier) {
        if (error == 0) return 0;
        float step = modes.selected("Aim") ? speed(configured, Math.abs(error)) * multiplier : 0;
        float adjustment = RotationMath.clamp(error, -step, step);
        if (modes.selected("Boost") && hasPreviousYaw && Math.abs(motion) < 90) {
            double factor = Math.signum(error) == Math.signum(motion) ? boostTowards.decimal() : slowAway.decimal();
            adjustment += motion * (float)(factor - 1);
        }
        return RotationMath.clamp(adjustment, Math.min(0, error), Math.max(0, error));
    }

    private boolean canAim(Minecraft client, LocalPlayer p) {
        if (limitToItems.on() && !CombatSupport.matchesItemFilter(p.getMainHandItem(), allowedItems)) return false;
        if (!checkBlockBreak.on()) return true;
        if (client.hitResult == null || client.hitResult.getType() != HitResult.Type.BLOCK) return true;
        return breakBlocksWhitelist.on() && !CombatSupport.matchesItemFilter(p.getMainHandItem(), breakBlockItems);
    }

    private LivingEntity findBestTarget(Minecraft client, LocalPlayer p) {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        boolean closest = targetArea.value().equals("Closest");
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity candidate) || !VibeFabric.MODULES.targets.canTarget(candidate)) continue;
            if (p.distanceTo(candidate) > distance.decimal()) continue;
            Vec3 aim = CombatSupport.aimPoint(p, candidate, closest, closest);
            if (!throughWalls.on() && !CombatSupport.hasLineOfSight(client.level, p, aim)) continue;
            float yawDiff = Math.abs(RotationMath.difference(CombatSupport.rotationsTo(p.getEyePosition(), aim)[0], p.getYRot()));
            if (yawDiff > maxAngle.number() * 0.5f) continue;
            double score = score(p, candidate, yawDiff);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private double score(LocalPlayer p, LivingEntity candidate, float yawDiff) {
        return switch (targetMode.value()) {
            case "Distance" -> p.distanceTo(candidate);
            case "Armor" -> candidate.getArmorValue() * 100.0 + p.distanceTo(candidate);
            case "Threat" -> -candidate.getArmorValue() * 100.0 + p.distanceTo(candidate);
            case "Health" -> VibeFabric.MODULES.targets.health(candidate) * 100.0 + p.distanceTo(candidate);
            default -> yawDiff;
        };
    }

    private float speed(float configured, float error) {
        if (mode.value().equals("Simple")) return configured;
        float strength = Math.min(1f, error / 35f);
        return configured * (0.35f + strength * 0.65f);
    }
}
