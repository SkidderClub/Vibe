package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Port of Legacy's TickBase and TimerRange combat timing modules. */
public final class CombatNetworkModules {
    // TickBase
    public final Option tbMode = Option.choice("Mode", "Screenshot", "Screenshot", "Burst");
    public final Option tbRange = Option.range("Range", 3.0, 4.0, 0.5, 7.0, 0.1);
    public final Option tbRegen = Option.decimal("Balance Regen", 1.0, 0.0, 2.0, 0.1);
    public final Option tbMaxBalance = Option.number("Max Balance", 20, 0, 200, 1);
    public final Option tbMaxSkips = Option.number("Max Skips At Once", 4, 1, 20, 1);
    public final Option tbPause = Option.number("Pause After Skip", 0, 0, 20, 1);
    public final Option tbCooldown = Option.number("Skip Cooldown", 0, 0, 100, 1);
    public final Option tbGround = Option.toggle("Require Ground", false);
    public final Option tbOnlyKillaura = Option.toggle("Only With KillAura", true);
    public final Module tickBase = Modules.toggle("TickBase", "Combat",
            "Accumulate tick balance to close combat distance in bursts", false,
            tbMode, tbRange, tbRegen, tbMaxBalance, tbMaxSkips, tbPause, tbCooldown, tbGround, tbOnlyKillaura);

    // TimerRange
    public final Option trOnlyKillaura = Option.toggle("Only Kill Aura", true);
    public final Option trMode = Option.choice("Mode", "Pre", "Pre", "Post");
    public final Option trRange = Option.decimal("Range", 4.0, 3.3, 8.0, 0.1);
    public final Option trChargeTimer = Option.decimal("Charge Timer", 0.0, 0.0, 1.0, 0.01);
    public final Option trDelay = Option.number("Delay", 200, 0, 3000, 50);
    public final Option trGround = Option.toggle("Only On Ground", true);
    public final Option trDebug = Option.toggle("Debug", false);
    public final Module timerRange = Modules.toggle("TimerRange", "Combat",
            "Charge and release local timer speed to close combat distance", false,
            trOnlyKillaura, trMode, trRange, trChargeTimer, trDelay, trGround, trDebug);

    private double tickBalance;
    private int tbCooldownTicks;
    private volatile long screenshotUntil;
    private int trBurstTicks;
    private long trLastMs;

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        long now = System.nanoTime() / 1_000_000L;

        // Screenshot holds presentation briefly. Client ticks continue normally.
        if (!tickBase.active() || p == null || !p.isAlive() || client.gui.screen() != null) {
            tickBalance = 0;
            tbCooldownTicks = 0;
            screenshotUntil = 0;
            VibeFabric.MODULES.world.clearTimerOverride("tickbase");
        } else {
            tickBalance = Math.min(tbMaxBalance.number(), tickBalance + tbRegen.decimal());
            if (tbCooldownTicks > 0) {
                tbCooldownTicks--;
                VibeFabric.MODULES.world.clearTimerOverride("tickbase");
            } else if ((!tbOnlyKillaura.on() || VibeFabric.MODULES.combat.killauraActive())
                    && (!tbGround.on() || p.onGround())) {
                LivingEntity target = CombatSupport.nearestTarget(client, tbRange.upper() + 1.0);
                double dist = target == null ? Double.MAX_VALUE : CombatSupport.distanceToBox(p, target);
                if (target != null && dist >= tbRange.lower() && dist <= tbRange.upper() && tickBalance >= tbMaxSkips.number()) {
                    if (tbMode.selected("Screenshot")) {
                        int ticks = Math.min(5, tbMaxSkips.number());
                        tickBalance -= ticks;
                        screenshotUntil = System.nanoTime() + ticks * 50_000_000L;
                        tbCooldownTicks = ticks + Math.max(5, tbCooldown.number());
                        VibeFabric.MODULES.world.clearTimerOverride("tickbase");
                    } else {
                        tickBalance -= tbMaxSkips.number();
                        tbCooldownTicks = Math.max(2, tbCooldown.number() + tbPause.number());
                        VibeFabric.MODULES.world.setTimerOverride("tickbase", 1.8);
                    }
                } else {
                    VibeFabric.MODULES.world.clearTimerOverride("tickbase");
                }
            }
        }

        // TimerRange burst
        if (!timerRange.active() || p == null || !p.isAlive() || client.gui.screen() != null) {
            trBurstTicks = 0;
            VibeFabric.MODULES.world.clearTimerOverride("timerrange");
        } else if (trBurstTicks > 0) {
            trBurstTicks--;
            VibeFabric.MODULES.world.setTimerOverride("timerrange", 2.0);
            if (trBurstTicks == 0) VibeFabric.MODULES.world.clearTimerOverride("timerrange");
        } else {
            VibeFabric.MODULES.world.clearTimerOverride("timerrange");
            if ((!trOnlyKillaura.on() || VibeFabric.MODULES.combat.killauraActive())
                    && (!trGround.on() || p.onGround()) && now - trLastMs >= trDelay.number()) {
                LivingEntity target = CombatSupport.nearestTarget(client, trRange.decimal() + 1.0);
                if (target != null) {
                    double dist = CombatSupport.distanceToBox(p, target);
                    if (dist > 3.0 && dist <= trRange.decimal()) {
                        trBurstTicks = 2;
                        trLastMs = now;
                        VibeFabric.MODULES.world.setTimerOverride("timerrange", 2.0);
                    }
                }
            }
        }
    }

    public boolean holdingScreenshotFrame(Minecraft client) {
        return screenshotUntil > System.nanoTime() && tickBase.active() && tbMode.selected("Screenshot")
                && client.level != null && client.gui.screen() == null;
    }
}
