package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.mixin.AttackStrengthAccess;
import dev.vibe.fabric.mixin.HotbarControllerMixin;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.ServerTickRate;
import dev.vibe.input.ClickDeadline;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Port of Legacy's AutoClickerModule (LeftClicker) using shared ClickDeadline. */
public final class LeftClickerModule {
    public final Option mode = Option.choice("Mode", "CPS", "CPS", "Cooldown");
    public final Option cps = Option.range("CPS Range", 6.0, 13.0, 1.0, 20.0, 0.1).when(this::cpsMode);
    public final Option cooldownMode = Option.choice("Cooldown Mode", "Basic", "Basic", "Advanced").when(() -> !cpsMode());
    public final Option notBlocking = Option.toggle("Not While Blocking", true);
    public final Option critical = Option.choice("Wait For Critical", "None", "None", "Always", "Smart").when(() -> !cpsMode());
    public final Option criticalChance = Option.number("Wait For Critical Chance (%)", 100, 0, 100, 1)
            .when(() -> !cpsMode() && !critical.selected("None"));
    public final Option reachMedian = Option.decimal("HitReach Median", 3, 0, 6, .01).when(this::advanced);
    public final Option reachVariance = Option.decimal("HitReach Variance", .01, 0, 2, .001).when(this::advanced);
    public final Option cooldownMedian = Option.decimal("Cooldown Median", 1, .75, 1.2, .01).when(this::advanced);
    public final Option cooldownVariance = Option.decimal("Cooldown Variance", .001, 0, .1, .001).when(this::advanced);
    public final Option delayMedian = Option.number("Delay Median (ms)", 30, 0, 1500, 1).when(this::advanced);
    public final Option delayVariance = Option.number("Delay Variance (ms²)", 100, 0, 40000, 1).when(this::advanced);
    public final Option smartFail = Option.toggle("SmartFail", false).when(this::advanced);
    public final Option cooldown = Option.range("Cooldown Min/Max", 1, 1, .75, 1.2, .01).when(() -> !cpsMode() && !advanced());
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
    public final Option localHitLogging = Option.toggle("Hit Debug Logging", false);

    public final Module module = Modules.toggle("LeftClicker", "Combat", "Assist attacks using CPS or attack cooldown timing.", false,
            mode, cps, cooldownMode, cooldown, reachMedian, reachVariance, cooldownMedian, cooldownVariance,
            delayMedian, delayVariance, smartFail, critical, criticalChance, cooldownFirstHit, notBlocking, requireHold, triggerMode, limitItems, itemWhitelist, breakBlocks, breakBlocksDelay,
            breakBlocksWhitelist, blockBreakItems, randomize, randomization, jitter, jitterAmount, forceFirstHit, localHitLogging);

    private static final boolean LAUNCH_HIT_LOGGING = Boolean.getBoolean("vibe.localHitDebug");
    public final LocalHitDebug hitDebug = new LocalHitDebug();
    private final Random random = new Random();
    private final ClickDeadline schedule = new ClickDeadline();
    private final AttackCooldown attackCooldown = new AttackCooldown();
    private long nextDrift;
    private double driftingCps;
    private Entity lastForceTarget;
    private Entity lastCooldownTarget;
    private LocalPlayer lastPlayer;
    private LocalPlayer clockPlayer;
    private ClientPacketListener clockConnection;
    private LocalPlayer releaseSprint;
    private boolean sentSprint;
    private int lastAttackTick = Integer.MIN_VALUE;
    private double threshold = Double.NaN;
    private int criticalRoll;
    private BlockPos mining;
    private long mineAfter;

    private double clickRange;
    private long reachRetryAt;
    private long readyAt;
    private boolean sampledAdvanced, missed;
    private boolean advanced() { return !cpsMode() && cooldownMode.value().equals("Advanced"); }

    double normal(double median, double variance, double min, double max) {
        return Math.clamp(median + random.nextGaussian() * Math.sqrt(variance), min, max);
    }

    private void sampleClick(long now) {
        sampledAdvanced = advanced();
        if (sampledAdvanced) sampleReach(now);
        threshold = sampledAdvanced ? normal(cooldownMedian.decimal(), cooldownVariance.decimal(), .75, 1.2)
                : cooldown.lower() + random.nextDouble() * (cooldown.upper() - cooldown.lower());
        // Keep the roll for this attack through all cooldown and critical waiting ticks.
        criticalRoll = random.nextInt(100);
    }

    String criticalModeFor(int roll) {
        return roll < criticalChance.number() ? critical.value() : "None";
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

    private boolean cpsMode() { return mode.value().equals("CPS"); }

    public void updateHitDebug(Minecraft client) {
        hitDebug.update(client, LAUNCH_HIT_LOGGING || localHitLogging.on());
    }

    public void recordAttack(Minecraft client, Entity target) {
        if (client.player != null && target instanceof LivingEntity living && hitDebug.tracingClientHit(client)) {
            long now = millis();
            double tps = serverRate(client, now);
            double estimate = attackCooldown.progress(now, tps, client.player.getCurrentItemAttackStrengthDelay());
            hitDebug.clientAttack(client.player, living, estimate, tps, client.missTime);
        }
        if (!module.active() || client.player == null) return;
        if (lastPlayer != client.player) readyAt = 0;
        if (advanced()) readyAt = System.nanoTime() / 1_000_000L
                + Math.round(normal(delayMedian.number(), delayVariance.number(), 0, 1500));
        threshold = Double.NaN;
        lastForceTarget = client.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
        lastCooldownTarget = target;
        lastPlayer = client.player;
        lastAttackTick = client.player.tickCount;
    }

    public void outgoing(Minecraft client, ClientPacketListener connection, Packet<?> packet) {
        if (!client.isSameThread() || client.player == null || connection != client.getConnection()) return;
        if (packet instanceof ServerboundAttackPacket || packet instanceof ServerboundPunchPacket
                || packet instanceof ServerboundSetCarriedItemPacket) {
            long now = millis();
            observeSession(client, now);
            attackCooldown.reset(now);
        } else if (packet instanceof ServerboundPlayerCommandPacket command && command.getId() == client.player.getId()) {
            observeSession(client, millis());
            switch (command.getAction()) {
                case START_SPRINTING -> sentSprint = true;
                case STOP_SPRINTING -> sentSprint = false;
                default -> { }
            }
        }
    }

    public void resetCooldown(Minecraft client) {
        resetCooldown(client, millis());
    }

    private void resetCooldown(Minecraft client, long now) {
        clockPlayer = client.player;
        clockConnection = client.getConnection();
        attackCooldown.reset(now);
        readyAt = 0;
        lastCooldownTarget = null;
        sentSprint = false;
        resetInput();
    }

    public void observeSession(Minecraft client) {
        observeSession(client, millis());
    }

    private void observeSession(Minecraft client, long now) {
        if (client.player == clockPlayer && client.getConnection() == clockConnection) return;
        resetCooldown(client, now);
    }

    public void beforeSendSprint(LocalPlayer player) {
        if (releaseSprint != player) return;
        releaseSprint = null;
        player.setSprinting(false);
    }

    /** What the server knows about the charge of the held weapon.
     *  @param remaining milliseconds until it is ready */
    record Charge(boolean ready, double progress, double remaining) { }

    /** Shared with Killaura, which waits for the same weapon. Returns null when the weapon has no attack speed. */
    Charge charge(Minecraft client, long now, double required) {
        observeSession(client);
        double tps = serverRate(client, now), delay = weaponDelay(client);
        if (!Double.isFinite(delay) || delay <= 0) return null;
        double local = (((AttackStrengthAccess)client.player).vibe$attackTicks() + .5) / delay;
        return new Charge(attackCooldown.ready(now, tps, delay, required) && local >= Math.max(.75, required),
                Math.min(local, attackCooldown.progress(now, tps, delay)), attackCooldown.millisUntilReady(now, tps, delay, required));
    }

    /** Falling with a sprint is no critical. Lets vanilla send the end of the sprint before the next attack. */
    boolean endSprint(Minecraft client, String criticalMode, double wait) {
        var p = client.player;
        if (criticalMode.equals("None") || !p.isSprinting() && !sentSprint || p.onGround()
                || p.fallDistance <= 0 && p.getDeltaMovement().y >= 0
                || wait > client.level.tickRateManager().millisecondsPerTick() || !ClickerCriticals.eligible(p)) return false;
        releaseSprint = p;
        return true;
    }

    public void resetInput() {
        schedule.reset();
        lastForceTarget = null;
        threshold = Double.NaN;
        mining = null;
        releaseSprint = null;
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
        releaseSprint = null;
        if (!canAssist(client) || requireHold.on() && !client.options.keyAttack.isDown()) {
            resetInput();
            return;
        }
        if ((!cpsMode() || VibeFabric.MODULES.combat.backtrack.buffering()) && client.getCameraEntity() == client.player)
            ((AttackInputAccess)client).vibe$pick(1);
        if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK) {
            schedule.reset();
            lastForceTarget = null;
            return;
        }
        Entity pointed = client.hitResult instanceof EntityHitResult ehr ? ehr.getEntity() : null;
        if (pointed != null && !VibeFabric.MODULES.targets.inTargetArea(pointed.getX(), pointed.getY(), pointed.getZ())) {
            schedule.reset();
            return;
        }
        var targets = VibeFabric.MODULES.targets;
        if (pointed != null) missed = false;
        if (targets.waitForShield(pointed) || VibeFabric.MODULES.combat.shieldBreaker.busy()) {
            lastForceTarget = null;
            schedule.reset();
            return;
        }
        if (!cpsMode()) {
            tickCooldown(client, pointed);
            return;
        }
        if (triggerMode.on() && (!(pointed instanceof LivingEntity living) || !targets.canTarget(living))) {
            lastForceTarget = null;
            schedule.reset();
            return;
        }
        if (pointed != null && !CombatSupport.hasCurrentAttackTarget(client, pointed)) {
            resetInput();
            return;
        }
        boolean entered = pointed != null && pointed != lastForceTarget;
        lastForceTarget = pointed;
        threshold = Double.NaN;
        if (client.player == lastPlayer && client.player.tickCount == lastAttackTick) return;
        if (forceFirstHit.on() && entered) schedule.reset();
        long now = millis();
        if (schedule.poll(now, () -> delay(now)) <= 0) return;
        client.missTime = 0;
        startAttack(client);
        dev.vibe.input.ClickStats.recordLeft();
        if (jitter.on()) {
            float amt = (float) jitterAmount.decimal();
            client.player.setYRot(client.player.getYRot() + (random.nextFloat() - 0.5f) * amt * 2f);
            float pitch = client.player.getXRot() + (random.nextFloat() - 0.5f) * amt;
            client.player.setXRot(Math.max(-90f, Math.min(90f, pitch)));
        }
    }

    private void tickCooldown(Minecraft client, Entity pointed) {
        schedule.reset();
        var p = client.player;
        if (client.getCameraEntity() != p || client.missTime > 0 || p.isHandsBusy() || client.gameMode.isDestroying()
                || client.level.tickRateManager().isFrozen()) return;
        if (p == lastPlayer && p.tickCount == lastAttackTick) return;
        if (pointed != null) {
            if (triggerMode.on() && (!(pointed instanceof LivingEntity living)
                    || !VibeFabric.MODULES.targets.canTarget(living))) return;
            if (!CombatSupport.hasCurrentAttackTarget(client, pointed)) return;
        } else if (!advanced() || !smartFail.on() || missed || client.hitResult == null
                || client.hitResult.getType() != HitResult.Type.MISS) return;

        observeSession(client);
        // A hotbar key can change the slot earlier in this same tick. Flush it before deciding
        // charge so the attack can't immediately follow a previously unsent slot change.
        ((HotbarControllerMixin)client.gameMode).vibe$syncSelectedSlot();
        long now = millis();
        if (advanced() && now < readyAt) return;
        if (Double.isNaN(threshold) || sampledAdvanced != advanced()) sampleClick(now);
        if (advanced() && pointed != null
                && !withinSampledReach(CombatSupport.distanceToBox(p, pointed), now)) return;

        double required = pointed != null && pointed != lastCooldownTarget && cooldownFirstHit.on() ? 1 : threshold;
        Charge charge = charge(client, now, required);
        if (charge == null) return;
        String criticalMode = criticalModeFor(criticalRoll);
        if (pointed instanceof LivingEntity && endSprint(client, criticalMode, charge.remaining) || !charge.ready) return;

        if (pointed == null) {
            if (tryEarlySwing(client)) missed = true;
            return;
        }

        if (pointed instanceof LivingEntity && !criticalMode.equals("None")) {
            if (ClickerCriticals.waiting(client, criticalMode, charge.progress, charge.remaining)) return;
        } else if (criticalMode.equals("Always")) {
            return;
        }
        var weapon = p.getInventory().getItem(HotbarSwitches.selectedSlot(client));
        if (p.cannotAttackWithItem(weapon, 0)) return;
        startAttack(client);
        dev.vibe.input.ClickStats.recordLeft();
    }

    private void startAttack(Minecraft client) {
        hitDebug.withInput(client, LocalHitDebug.Input.LEFT_CLICKER, ((AttackInputAccess)client)::vibe$startAttack);
    }

    private static double serverRate(Minecraft client, long now) {
        double nominal = client.level.tickRateManager().tickrate();
        double measured = ServerTickRate.value(client.getConnection(), now);
        return Double.isFinite(measured) ? Math.min(nominal, measured) : nominal;
    }

    private static double weaponDelay(Minecraft client) {
        var p = client.player;
        int slot = HotbarSwitches.selectedSlot(client);
        if (slot == p.getInventory().getSelectedSlot()) return p.getCurrentItemAttackStrengthDelay();
        var current = p.getAttribute(Attributes.ATTACK_SPEED);
        if (current == null) return p.getCurrentItemAttackStrengthDelay();
        var simulated = new AttributeInstance(Attributes.ATTACK_SPEED, ignored -> { });
        simulated.replaceFrom(current);
        p.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_SPEED)) simulated.removeModifier(modifier.id());
        });
        p.getInventory().getItem(slot).forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_SPEED)) simulated.addOrUpdateTransientModifier(modifier);
        });
        return 20 / simulated.getValue();
    }

    private boolean tryEarlySwing(Minecraft client) {
        var p = client.player;
        var eyes = p.getEyePosition();
        var end = eyes.add(p.getLookAngle().scale(6));
        for (var e : client.level.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(eyes, end).inflate(1))) {
            if (e.getBoundingBox().clip(eyes, end).isEmpty() || !closing(p, e, p.entityInteractionRange())) continue;
            // A miss still sends a punch. The outgoing hook starts a full recharge before the next hit.
            ((AttackInputAccess)client).vibe$startAttack();
            return true;
        }
        return false;
    }

    /** Whether a target that comes closer is far enough away for a missed swing to recharge in time. */
    static boolean closing(LocalPlayer p, LivingEntity e, double reach) {
        if (!VibeFabric.MODULES.targets.canTarget(e) || VibeFabric.MODULES.targets.waitForShield(e) || !p.hasLineOfSight(e)) return false;
        var axis = e.position().subtract(p.position()).normalize();
        var velocity = e.position().subtract(e.xo, e.yo, e.zo);
        double closing = p.getDeltaMovement().subtract(velocity).dot(axis);
        double gap = CombatSupport.distanceToBox(p, e) - reach;
        return velocity.dot(axis) >= -.01 && gap > .25 + Math.max(.1, closing) * p.getCurrentItemAttackStrengthDelay();
    }

    private static long millis() { return System.nanoTime() / 1_000_000L; }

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
