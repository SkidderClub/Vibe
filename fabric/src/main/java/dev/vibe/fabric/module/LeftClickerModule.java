package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.input.ClickDeadline;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Port of Legacy's AutoClickerModule (LeftClicker) using shared ClickDeadline. */
public final class LeftClickerModule {
    public final Option mode = Option.choice("Mode", "CPS", "CPS", "Cooldown");
    public final Option cps = Option.range("CPS Range", 6.0, 13.0, 1.0, 20.0, 0.1).when(this::cpsMode);
    public final Option cooldownMode = Option.choice("Cooldown Mode", "Basic", "Basic", "Advanced").when(() -> !cpsMode());
    public final Option notBlocking = Option.toggle("Not While Blocking", true);
    public final Option critical = Option.choice("Wait For Critical", "None", "None", "Always", "Smart").when(() -> !cpsMode());
    public final Option criticalChance = Option.number("Wait For Critical Chance", 100, 0, 100, 1)
            .when(() -> advanced() && !critical.value().equals("None"));
    public final Option stationaryCritical = Option.toggle("Stationary Crits 100%", true)
            .when(() -> advanced() && critical.value().equals("Smart"));
    public final Option reachMedian = Option.decimal("HitReach Median", 3, 0, 6, .01).when(this::advanced);
    public final Option reachVariance = Option.decimal("HitReach Variance", .01, 0, 2, .001).when(this::advanced);
    public final Option cooldownMedian = Option.decimal("Cooldown Median", 1, .6, 1.2, .01).when(this::advanced);
    public final Option cooldownVariance = Option.decimal("Cooldown Variance", .001, 0, .1, .001).when(this::advanced);
    public final Option delayMedian = Option.number("Delay Median (ms)", 30, 0, 1500, 1).when(this::advanced);
    public final Option delayVariance = Option.number("Delay Variance (ms²)", 100, 0, 40000, 1).when(this::advanced);
    public final Option smartFail = Option.toggle("SmartFail", false).when(this::advanced);
    public final Option cooldown = Option.range("Cooldown Min/Max", 1, 1, .6, 1.2, .01).when(() -> !cpsMode() && !advanced());
    public final Option cooldownFirstHit = Option.toggle("Force First Hit In Cooldown Mode", false).when(() -> !cpsMode());
    public final Option requireHold = Option.toggle("Hold To Click", true);
    public final Option triggerMode = Option.toggle("Trigger Mode", false);
    public final Option limitItems = Option.toggle("Limit Items", false);
    public final Option itemWhitelist = Option.multi("Item Whitelist",
            List.of("Swords", "Axes", "Pickaxes", "Shovels", "Hoes"), List.of("Swords"))
            .when(limitItems::on);
    public final Option breakBlocks = Option.toggle("Break Blocks", false).when(this::cpsMode);
    public final Option breakBlocksDelay = Option.range("Break Blocks Delay", 0.0, 10.0, 0.0, 2000.0, 1.0)
            .when(() -> cpsMode() && breakBlocks.on());
    public final Option breakBlocksWhitelist = Option.toggle("Break Blocks Item Filter", false)
            .when(() -> cpsMode() && breakBlocks.on());
    public final Option blockBreakItems = Option.multi("Break Blocks Items",
            List.of("Pickaxes", "Shovels", "Axes"), List.of("Pickaxes", "Shovels"))
            .when(() -> cpsMode() && breakBlocks.on() && breakBlocksWhitelist.on());
    public final Option randomize = Option.toggle("Randomize CPS", true).when(this::cpsMode);
    public final Option randomization = Option.choice("Randomization", "Extra", "Normal", "Extra", "Extra+")
            .when(() -> cpsMode() && randomize.on());
    public final Option jitter = Option.toggle("Jitter", false).when(this::cpsMode);
    public final Option jitterAmount = Option.decimal("Jitter Amount", 0.45, 0.05, 2.0, 0.05).when(() -> cpsMode() && jitter.on());
    public final Option forceFirstHit = Option.toggle("Force First Hit", false).when(this::cpsMode);

    public final Module module = Modules.toggle("LeftClicker", "Combat", "Assist attacks using CPS or attack cooldown timing.", false,
            mode, cps, cooldownMode, cooldown, reachMedian, reachVariance, cooldownMedian, cooldownVariance,
            delayMedian, delayVariance, smartFail, critical, criticalChance, stationaryCritical, cooldownFirstHit, notBlocking, requireHold, triggerMode, limitItems, itemWhitelist, breakBlocks, breakBlocksDelay,
            breakBlocksWhitelist, blockBreakItems, randomize, randomization, jitter, jitterAmount, forceFirstHit);

    private final Random random = new Random();
    private final ClickDeadline schedule = new ClickDeadline();
    private long nextDrift;
    private double driftingCps;
    private Entity lastForceTarget;
    private net.minecraft.client.player.LocalPlayer lastPlayer;
    private int lastAttackTick = Integer.MIN_VALUE;
    private double threshold = Double.NaN;
    private BlockPos mining;
    private long mineAfter;

    private double clickRange;
    private long reachRetryAt;
    private long readyAt;
    private Entity sampleTarget;
    private boolean waitForCrit, sampledAdvanced, missed;
    private boolean advanced() { return !cpsMode() && cooldownMode.value().equals("Advanced"); }

    double normal(double median, double variance, double min, double max) {
        return Math.clamp(median + random.nextGaussian() * Math.sqrt(variance), min, max);
    }

    private void sampleClick(long now) {
        sampledAdvanced = advanced();
        if (sampledAdvanced) sampleReach(now);
        threshold = sampledAdvanced ? normal(cooldownMedian.decimal(), cooldownVariance.decimal(), .6, 1.2)
                : cooldown.lower() + random.nextDouble() * (cooldown.upper() - cooldown.lower());
        waitForCrit = !sampledAdvanced || random.nextInt(100) < criticalChance.number();
    }

    private void sampleReach(long now) {
        clickRange = normal(reachMedian.decimal(), reachVariance.decimal(), 0, 6);
        reachRetryAt = now + 250;
    }

    private boolean withinSampledReach(double distance, long now) {
        if (distance <= clickRange) return true;
        // A short random roll must not hold the next attempt indefinitely.
        if (reachVariance.decimal() > 0 && now >= reachRetryAt) sampleReach(now);
        return distance <= clickRange;
    }

    boolean criticalWaitSelected(boolean movementPressed) {
        return !critical.value().equals("None") && (waitForCrit || advanced() && critical.value().equals("Smart")
                && stationaryCritical.on() && !movementPressed);
    }

    private boolean waiting(Minecraft client) {
        var keys = client.options;
        boolean movementPressed = keys.keyUp.isDown() || keys.keyDown.isDown() || keys.keyLeft.isDown() || keys.keyRight.isDown();
        if (!criticalWaitSelected(movementPressed)) return false;
        var p = client.player;
        boolean eligible = !p.isInWater() && !p.onClimbable() && !p.isPassenger()
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
        if (eligible && !p.onGround() && p.fallDistance > 0 && !p.isSprinting()
                && p.getAttackStrengthScale(0) > .9f) return false;
        return critical.value().equals("Always") || eligible && !p.onGround() && p.getDeltaMovement().y > 0;
    }

    private boolean cpsMode() { return mode.value().equals("CPS"); }

    public void recordAttack(Minecraft client) {
        if (!module.active() || client.player == null) return;
        if (lastPlayer != client.player) readyAt = 0;
        if (advanced()) readyAt = System.nanoTime() / 1_000_000L
                + Math.round(normal(delayMedian.number(), delayVariance.number(), 0, 1500));
        threshold = Double.NaN;
        lastForceTarget = client.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
        lastPlayer = client.player;
        lastAttackTick = client.player.tickCount;
    }

    public void resetInput() {
        schedule.reset();
        lastForceTarget = null;
        threshold = Double.NaN;
        mining = null;
        sampleTarget = null;
        missed = false;
    }

    private boolean canAssist(Minecraft client) {
        return module.active() && client.player != null && client.level != null && client.gameMode != null
                && client.gui.screen() == null && client.mouseHandler.isMouseGrabbed()
                && !(notBlocking.on() && client.player.isUsingItem() && client.player.getUseItem().is(net.minecraft.world.item.Items.SHIELD))
                && !client.player.isSpectator() && !VibeFabric.MODULES.combat.auraHasTarget()
                && (!limitItems.on() || CombatSupport.matchesItemFilter(client.player.getMainHandItem(), itemWhitelist));
    }

    public boolean continueMining(Minecraft client, boolean manual) {
        if (manual) {
            mining = null;
            return true;
        }
        if (!canAssist(client) || requireHold.on() || !cpsMode() || !breakBlocks.on()
                || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || breakBlocksWhitelist.on() && !CombatSupport.matchesItemFilter(client.player.getMainHandItem(), blockBreakItems)) {
            mining = null;
            return false;
        }
        long now = System.nanoTime() / 1_000_000L;
        if (!hit.getBlockPos().equals(mining)) {
            mining = hit.getBlockPos();
            double min = breakBlocksDelay.lower(), max = breakBlocksDelay.upper();
            mineAfter = now + Math.round(min + random.nextDouble() * (max - min));
        }
        return now >= mineAfter;
    }

    public void tick(Minecraft client) {
        if (!canAssist(client) || requireHold.on() && !client.options.keyAttack.isDown()) {
            resetInput();
            return;
        }
        if (!cpsMode() && client.getCameraEntity() == client.player) ((AttackInputAccess)client).vibe$pick(1);
        if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK) {
            schedule.reset();
            lastForceTarget = null;
            threshold = Double.NaN;
            return;
        }
        Entity pointed = client.hitResult instanceof EntityHitResult ehr ? ehr.getEntity() : null;
        if (pointed != null && !VibeFabric.MODULES.targets.inTargetArea(pointed.getX(), pointed.getY(), pointed.getZ())) {
            schedule.reset();
            return;
        }
        if (sampleTarget != pointed) {
            sampleTarget = pointed;
            threshold = Double.NaN;
        }
        var targets = VibeFabric.MODULES.targets;
        long now = System.nanoTime() / 1_000_000L;
        if (advanced() && smartFail.on() && client.hitResult != null
                && client.hitResult.getType() == HitResult.Type.MISS && !missed
                && !VibeFabric.MODULES.combat.shieldBreaker.busy()) {
            if (Double.isNaN(threshold)) sampleClick(now);
            tryEarlySwing(client);
        }
        if (pointed != null) missed = false;
        if (targets.waitForShield(pointed) || VibeFabric.MODULES.combat.shieldBreaker.busy()
                || triggerMode.on() && (!(pointed instanceof net.minecraft.world.entity.LivingEntity living)
                || !targets.canTarget(living))) {
            lastForceTarget = null;
            schedule.reset();
            return;
        }
        if (pointed != null && !CombatSupport.hasCurrentAttackTarget(client, pointed)) {
            resetInput();
            return;
        }
        boolean entered = pointed != null && pointed != lastForceTarget;
        if (pointed == null || cpsMode()) lastForceTarget = pointed;
        if (client.player == lastPlayer && client.player.tickCount == lastAttackTick) {
            if (!cpsMode()) threshold = Double.NaN;
            return;
        }
        boolean click;
        if (cpsMode()) {
            threshold = Double.NaN;
            if (forceFirstHit.on() && entered) schedule.reset();
            click = schedule.poll(now, () -> delay(now)) > 0;
        } else {
            schedule.reset();
            if (pointed == null && (client.hitResult == null || client.getCameraEntity() != client.player)) return;
            if (Double.isNaN(threshold) || sampledAdvanced != advanced()) sampleClick(now);
            if (advanced() && (client.player == lastPlayer && now < readyAt
                    || pointed != null && !withinSampledReach(CombatSupport.distanceToBox(client.player, pointed), now))) return;
            if (waiting(client) || client.player.isHandsBusy()
                    || client.player.cannotAttackWithItem(client.player.getMainHandItem(), 0)) return;
            lastForceTarget = pointed;
            click = CombatSupport.attackChargeReady(client.player, threshold) || entered && cooldownFirstHit.on();
        }
        if (!click) return;
        client.missTime = 0;
        ((AttackInputAccess)client).vibe$startAttack();
        dev.vibe.input.ClickStats.recordLeft();
        threshold = Double.NaN;
        if (cpsMode() && jitter.on()) {
            float amt = (float) jitterAmount.decimal();
            client.player.setYRot(client.player.getYRot() + (random.nextFloat() - 0.5f) * amt * 2f);
            float pitch = client.player.getXRot() + (random.nextFloat() - 0.5f) * amt;
            client.player.setXRot(Math.max(-90f, Math.min(90f, pitch)));
        }
    }

    private void tryEarlySwing(Minecraft client) {
        var p = client.player;
        if (p.getAttackStrengthScale(0) < 1 || waiting(client) || System.nanoTime() / 1_000_000L < readyAt) return;
        var eyes = p.getEyePosition();
        double reach = p.entityInteractionRange();
        var end = eyes.add(p.getLookAngle().scale(6));
        for (var e : client.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(eyes, end).inflate(1))) {
            if (!VibeFabric.MODULES.targets.canTarget(e) || VibeFabric.MODULES.targets.waitForShield(e)
                    || e.getBoundingBox().clip(eyes, end).isEmpty() || !p.hasLineOfSight(e)) continue;
            var axis = e.position().subtract(p.position()).normalize();
            var velocity = e.position().subtract(e.xo, e.yo, e.zo);
            double closing = p.getDeltaMovement().subtract(velocity).dot(axis);
            double gap = CombatSupport.distanceToBox(p, e) - reach;
            if (velocity.dot(axis) < -.01 || gap <= .25 + Math.max(.1, closing) * p.getCurrentItemAttackStrengthDelay()) continue;
            // A vanilla miss can swing only. Never substitute a distant entity into the hit result.
            ((AttackInputAccess)client).vibe$startAttack();
            missed = true;
            return;
        }
    }

    private long delay(long now) {
        double minimum = cps.lower(), maximum = cps.upper();
        if (!randomize.on() || randomization.value().equals("Normal")) {
            double selected = randomize.on() ? minimum + random.nextDouble() * (maximum - minimum) : maximum;
            return Math.max(1L, Math.round(1000.0 / Math.max(selected, 0.1)));
        }
        if (randomization.value().equals("Extra")) {
            double avg = (random.nextDouble() + random.nextDouble() + random.nextDouble()) / 3.0;
            double selected = minimum + avg * (maximum - minimum);
            return Math.max(1L, Math.round(1000.0 / Math.max(selected, 0.1)) + random.nextInt(25) - 12);
        }
        if (driftingCps == 0.0 || now >= nextDrift) {
            double target = minimum + random.nextDouble() * (maximum - minimum);
            driftingCps = driftingCps == 0.0 ? target : driftingCps + (target - driftingCps) * 0.45;
            nextDrift = now + 1200L + random.nextInt(2001);
        }
        double selected = Math.max(minimum, Math.min(maximum, driftingCps + (random.nextDouble() - 0.5) * 0.8));
        return Math.max(1L, Math.round(1000.0 / Math.max(selected, 0.1)) + random.nextInt(17) - 8);
    }
}
