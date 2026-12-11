package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.input.ClickDeadline;
import dev.vibe.input.ClickStats;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Port of Legacy's AutoClickerModule (LeftClicker) using shared ClickDeadline. */
public final class LeftClickerModule {
    public final Option cps = Option.range("CPS Range", 6.0, 13.0, 1.0, 20.0, 0.1);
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
    public final Option randomize = Option.toggle("Randomize CPS", true);
    public final Option randomization = Option.choice("Randomization", "Extra", "Normal", "Extra", "Extra+")
            .when(randomize::on);
    public final Option jitter = Option.toggle("Jitter", false);
    public final Option jitterAmount = Option.decimal("Jitter Amount", 0.45, 0.05, 2.0, 0.05).when(jitter::on);
    public final Option forceFirstHit = Option.toggle("Force First Hit", false);

    public final Module module = Modules.toggle("LeftClicker", "Combat", "Assist held left-click attacks", false,
            cps, requireHold, triggerMode, limitItems, itemWhitelist, breakBlocks, breakBlocksDelay,
            breakBlocksWhitelist, blockBreakItems, randomize, randomization, jitter, jitterAmount, forceFirstHit);

    private final Random random = new Random();
    private final ClickDeadline schedule = new ClickDeadline();
    private long nextDrift;
    private double driftingCps;
    private Entity lastForceTarget;

    public void tick(Minecraft client) {
        if (!module.active() || client.player == null || client.level == null || client.gameMode == null
                || client.gui.screen() != null || !client.mouseHandler.isMouseGrabbed()
                || VibeFabric.MODULES.combat.killauraActive()) {
            schedule.reset();
            lastForceTarget = null;
            return;
        }
        if (requireHold.on() && !client.options.keyAttack.isDown()) {
            schedule.reset();
            lastForceTarget = null;
            return;
        }
        if (limitItems.on() && !CombatSupport.matchesItemFilter(client.player.getMainHandItem(), itemWhitelist)) {
            schedule.reset();
            lastForceTarget = null;
            return;
        }
        if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.BLOCK) {
            if (!breakBlocks.on() || breakBlocksWhitelist.on()
                    && !CombatSupport.matchesItemFilter(client.player.getMainHandItem(), blockBreakItems)) {
                schedule.reset();
                lastForceTarget = null;
                return;
            }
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
        if (forceFirstHit.on() && pointed != null && pointed != lastForceTarget) {
            schedule.reset();
        }
        lastForceTarget = pointed;
        long now = System.nanoTime() / 1_000_000L;
        int clicks = schedule.poll(now, () -> delay(now));
        for (int i = 0; i < clicks; i++) {
            client.missTime = 0;
            if (pointed != null && pointed.isAlive()) {
                client.gameMode.attack(client.player, pointed);
            }
            client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            ClickStats.recordLeft();
        }
        if (clicks > 0 && jitter.on()) {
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
