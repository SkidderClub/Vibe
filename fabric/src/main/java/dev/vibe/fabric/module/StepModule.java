package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;

/** Port of Legacy's StepModule: Vanilla, Jump, Rewound, RewoundNovoline, RewoundAdjust. */
public final class StepModule {
    public final Option mode = Option.choice("Mode", "Vanilla", "Vanilla", "Jump", "Rewound", "RewoundNovoline", "AdjustRewound", "RewoundAdjust");
    public final Option height = Option.decimal("Height", 1.0, 0.6, 2.5, 0.1)
            .when(() -> mode.value().equals("Vanilla") || mode.value().equals("Jump"));
    public final Option adjustHeight = Option.decimal("Adjust Height", 2.5, 1.0, 2.5, 0.5)
            .when(this::adjustMode);
    public final Option timer = Option.toggle("Timer", false).when(() -> mode.value().equals("Rewound"));
    public final Option delay = Option.number("Delay", 150, 0, 500, 50).when(() -> mode.value().equals("Rewound"));
    public final Option speedCheck = Option.toggle("Speed check", false).when(() -> mode.value().equals("Rewound"));
    public final Module module = Modules.toggle("Step", "Movement",
            "Controls collision stepping, normal jumps and Rewound stepping", false,
            mode, height, adjustHeight, timer, delay, speedCheck);

    private long lastStepMs;
    private double preStepY;
    private boolean stepped;
    private int timerResetTicks;
    private final AdjustStep adjust = new AdjustStep();

    private boolean adjustMode() { return mode.value().equals("AdjustRewound") || mode.value().equals("RewoundAdjust"); }

    public void tick(Minecraft client) {
        if (timerResetTicks > 0 && --timerResetTicks == 0) {
            VibeFabric.MODULES.world.clearTimerOverride("step");
        }
        if (!module.active() || !MovementSupport.playing(client)) {
            reset();
        } else if (adjustMode()) adjust.tick(client.player);
        else adjust.reset();
    }

    public void input(LocalPlayer player, boolean controlling) {
        if (!module.active() || !controlling || MovementSupport.inLiquid(player) || player.onClimbable()) return;
        if (!mode.value().equals("Jump")) return;
        var move = player.input.getMoveVector();
        if (!player.onGround() || !player.horizontalCollision || (move.x == 0f && move.y == 0f)) return;
        double yaw = Math.toRadians(player.getYRot());
        double dx = -Math.sin(yaw) * move.y + Math.cos(yaw) * move.x;
        double dz = Math.cos(yaw) * move.y + Math.sin(yaw) * move.x;
        double len = Math.hypot(dx, dz);
        if (len < 1e-4) return;
        AABB ahead = player.getBoundingBox().move(dx / len * 0.45, 0, dz / len * 0.45);
        if (!(player.level() instanceof ClientLevel level) || !MovementSupport.loaded(level, ahead)) return;
        double obstacle = 0.0;
        for (var shape : level.getBlockCollisions(player, ahead)) {
            for (AABB box : shape.toAabbs()) obstacle = Math.max(obstacle, box.maxY - ahead.minY);
        }
        if (obstacle > 0.01 && obstacle <= Math.min(1.25, height.decimal()) + 0.001
                && level.noBlockCollision(player, ahead.move(0, 1.25, 0))) {
            Input keys = player.input.keyPresses;
            player.input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(),
                    true, keys.shift(), keys.sprint());
        }
    }

    public float stepHeight(LocalPlayer player, float vanilla) {
        if (!module.active() || player == null || !player.isAlive() || player.isSpectator()
                || player.isPassenger() || MovementSupport.inLiquid(player) || player.onClimbable()) {
            return vanilla;
        }
        String m = mode.value();
        if ("Vanilla".equals(m)) return (float) height.decimal();
        if ("Jump".equals(m)) return vanilla;
        if (!player.onGround()) return vanilla;
        if ("Rewound".equals(m)) {
            if (speedCheck.on() && VibeFabric.MODULES.movement.speed.module.active()) return vanilla;
            long now = System.nanoTime() / 1_000_000L;
            if (now - lastStepMs < delay.number()) return vanilla;
            return 1.0f;
        }
        if ("RewoundNovoline".equals(m)) return 1.0f;
        if (adjustMode()) return adjust.height();
        return vanilla;
    }

    public void beforeMove(LocalPlayer player, net.minecraft.world.phys.Vec3 movement) {
        stepped = false;
        if (module.active() && adjustMode()) adjust.prepare(player, movement, (float)adjustHeight.decimal());
        if (module.active() && player != null && player.onGround()) {
            preStepY = player.getY();
            stepped = true;
        }
    }

    public void afterMove(LocalPlayer player) {
        if (module.active() && adjustMode()) {
            adjust.confirm(player);
            stepped = false;
            return;
        }
        if (!stepped || !module.active() || player == null || player.connection == null) {
            stepped = false;
            return;
        }
        stepped = false;
        String m = mode.value();
        if ("Vanilla".equals(m) || "Jump".equals(m)) return;
        double delta = player.getY() - preStepY;
        if (delta <= 0.601 || delta > 2.6 || !player.onGround()) return;
        // Minecraft 26.4 disconnects on >1 position packet per tick; track cooldown & optional timer only.
        lastStepMs = System.nanoTime() / 1_000_000L;
        if ("Rewound".equals(m) && timer.on()) {
            VibeFabric.MODULES.world.setTimerOverride("step", 0.5);
            timerResetTicks = 2;
        }
    }

    public void reset() {
        adjust.reset();
        stepped = false;
        timerResetTicks = 0;
        VibeFabric.MODULES.world.clearTimerOverride("step");
    }

    public void correction() { adjust.reset(); }
}
