package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's Backtrack, LagRange, TickBase, and TimerRange combat timing modules. */
public final class CombatNetworkModules {
    // Backtrack
    public final Option btMode = Option.choice("Mode", "Modern", "Modern", "Legacy");
    public final Option btLatency = Option.range("Latency (ms)", 50, 100, 0, 500, 1);
    public final Option btTrackingTime = Option.number("Tracking Time (ms)", 950, 100, 2500, 25);
    public final Option btSafeDistance = Option.decimal("Safe Server Distance", 2.85, 1.0, 3.0, 0.05)
            .when(() -> btMode.value().equals("Modern"));
    public final Option btPauseOnHurt = Option.toggle("Pause On Hurt", true)
            .when(() -> btMode.value().equals("Modern"));
    public final Option btRender = Option.toggle("Render Server Position", true);
    public final Option btColor = Option.color("Server Position Color", "#058669").when(btRender::on);
    public final Module backtrack = Modules.toggle("Backtrack", "Combat",
            "Safely buffers target movement updates", false,
            btMode, btLatency, btTrackingTime, btSafeDistance, btPauseOnHurt, btRender, btColor);

    // LagRange
    public final Option lrReleaseMode = Option.choice("Release Mode", "Smart", "Smart", "Delay", "Full");
    public final Option lrOnlyKillaura = Option.toggle("Only Kill Aura", true);
    public final Option lrDelay = Option.number("Delay", 150, 50, 1000, 50).when(() -> lrReleaseMode.value().equals("Delay"));
    public final Option lrLag = Option.number("Lag", 150, 50, 1000, 50).when(() -> lrReleaseMode.value().equals("Full"));
    public final Option lrReleaseDist = Option.decimal("Release Distance", 3.0, 0.0, 3.0, 0.05)
            .when(() -> lrReleaseMode.value().equals("Smart"));
    public final Option lrSafeDist = Option.decimal("Safe Distance", 5.0, 3.0, 10.0, 0.05)
            .when(() -> lrReleaseMode.value().equals("Smart"));
    public final Option lrDebug = Option.toggle("Debug", false);
    public final Module lagRange = Modules.toggle("LagRange", "Combat",
            "Blink to give you reach and move you out of target reach", false,
            lrReleaseMode, lrOnlyKillaura, lrDelay, lrLag, lrReleaseDist, lrSafeDist, lrDebug);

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

    private int btTargetId = -1;
    private long btExpiresMs;
    private Vec3 btServerPos;
    private double tickBalance;
    private int tbCooldownTicks;
    private volatile long screenshotUntil;
    private int trBurstTicks;
    private long trLastMs;

    public void onAttack(Entity target) {
        if (!backtrack.active() || !(target instanceof LivingEntity living)) return;
        btTargetId = living.getId();
        btExpiresMs = System.nanoTime() / 1_000_000L + btTrackingTime.number();
        btServerPos = living.position();
    }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        long now = System.nanoTime() / 1_000_000L;

        // Backtrack tracking
        if (!backtrack.active() || client.level == null || btTargetId < 0 || now > btExpiresMs) {
            btTargetId = -1;
            btServerPos = null;
        } else {
            Entity e = client.level.getEntity(btTargetId);
            if (!(e instanceof LivingEntity living) || !living.isAlive()
                    || btPauseOnHurt.on() && living.hurtTime > 0) {
                btTargetId = -1;
                btServerPos = null;
            } else {
                btServerPos = living.position();
            }
        }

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

    public void render(Minecraft client) {
        if (!backtrack.active() || !btRender.on() || btTargetId < 0 || btServerPos == null || client.level == null) return;
        Entity e = client.level.getEntity(btTargetId);
        if (e == null) return;
        double hw = e.getBbWidth() * 0.5;
        AABB box = new AABB(btServerPos.x - hw, btServerPos.y, btServerPos.z - hw,
                btServerPos.x + hw, btServerPos.y + e.getBbHeight(), btServerPos.z + hw);
        int base = btColor.argb();
        int outline = 0xCC000000 | (base & 0x00FFFFFF);
        int fill = 0x40000000 | (base & 0x00FFFFFF);
        Gizmos.cuboid(box, GizmoStyle.strokeAndFill(outline, 1.5f, fill));
    }
}
