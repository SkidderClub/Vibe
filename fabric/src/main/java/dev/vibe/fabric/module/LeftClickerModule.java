package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.AttackInputAccess;
import dev.vibe.fabric.mixin.AttackStrengthAccess;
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
    public final Option cooldown = Option.range("Cooldown Min/Max", 1, 1, .6, 1.2, .01).when(() -> !cpsMode());
    public final Option cooldownFirstHit = Option.toggle("Force First Hit In Cooldown Mode", false).when(() -> !cpsMode());
    public final Option requireHold = Option.toggle("Hold To Click", true);
    public final Option triggerMode = Option.toggle("Trigger Mode", false);
    public final Option limitItems = Option.toggle("Limit Items", false);
    public final Option itemWhitelist = Option.multi("Item Whitelist",
            List.of("Swords", "Axes", "Pickaxes", "Shovels", "Hoes"), List.of("Swords"))
            .when(limitItems::on);
    public final Option breakBlocks = Option.toggle("Break Blocks", false);
    public final Option breakBlocksDelay = Option.range("Break Blocks Delay", 0.0, 10.0, 0.0, 2000.0, 1.0)
            .when(breakBlocks::on);
    public final Option breakBlocksWhitelist = Option.toggle("Break Blocks Item Filter", false)
            .when(breakBlocks::on);
    public final Option blockBreakItems = Option.multi("Break Blocks Items",
            List.of("Pickaxes", "Shovels", "Axes"), List.of("Pickaxes", "Shovels"))
            .when(() -> breakBlocks.on() && breakBlocksWhitelist.on());
    public final Option randomize = Option.toggle("Randomize CPS", true).when(this::cpsMode);
    public final Option randomization = Option.choice("Randomization", "Extra", "Normal", "Extra", "Extra+")
            .when(() -> cpsMode() && randomize.on());
    public final Option jitter = Option.toggle("Jitter", false).when(this::cpsMode);
    public final Option jitterAmount = Option.decimal("Jitter Amount", 0.45, 0.05, 2.0, 0.05).when(() -> cpsMode() && jitter.on());
    public final Option forceFirstHit = Option.toggle("Force First Hit", false).when(this::cpsMode);

    public final Module module = Modules.toggle("LeftClicker", "Combat", "Assist held left-click attacks", false,
            mode, cps, cooldown, cooldownFirstHit, requireHold, triggerMode, limitItems, itemWhitelist, breakBlocks, breakBlocksDelay,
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

    private boolean cpsMode() { return mode.value().equals("CPS"); }

    public void recordAttack(Minecraft client) {
        if (!module.active() || client.player == null) return;
        lastPlayer = client.player;
        lastAttackTick = client.player.tickCount;
    }

    public void resetInput() {
        schedule.reset();
        lastForceTarget = null;
        threshold = Double.NaN;
        mining = null;
    }

    private boolean canAssist(Minecraft client) {
        return module.active() && client.player != null && client.level != null && client.gameMode != null
                && client.gui.screen() == null && client.mouseHandler.isMouseGrabbed()
                && !client.player.isSpectator() && !VibeFabric.MODULES.combat.killauraActive()
                && (!limitItems.on() || CombatSupport.matchesItemFilter(client.player.getMainHandItem(), itemWhitelist));
    }

    public boolean continueMining(Minecraft client, boolean manual) {
        if (manual) {
            mining = null;
            return true;
        }
        if (!canAssist(client) || requireHold.on() || !breakBlocks.on()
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
        if (triggerMode.on() && pointed == null) {
            schedule.reset();
            return;
        }
        if (pointed != null && !pointed.isAlive()) {
            resetInput();
            return;
        }
        boolean entered = pointed != null && pointed != lastForceTarget;
        lastForceTarget = pointed;
        if (client.player == lastPlayer && client.player.tickCount == lastAttackTick) {
            if (!cpsMode()) threshold = Double.NaN;
            return;
        }
        long now = System.nanoTime() / 1_000_000L;
        boolean click;
        if (cpsMode()) {
            threshold = Double.NaN;
            if (forceFirstHit.on() && entered) schedule.reset();
            click = schedule.poll(now, () -> delay(now)) > 0;
        } else {
            schedule.reset();
            if (pointed == null) return;
            if (!(threshold >= cooldown.lower() && threshold <= cooldown.upper()))
                threshold = cooldown.lower() + random.nextDouble() * (cooldown.upper() - cooldown.lower());
            int ticks = ((AttackStrengthAccess)client.player).vibe$attackTicks();
            double progress = ticks / (double)client.player.getCurrentItemAttackStrengthDelay();
            click = progress >= threshold || entered && cooldownFirstHit.on();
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
