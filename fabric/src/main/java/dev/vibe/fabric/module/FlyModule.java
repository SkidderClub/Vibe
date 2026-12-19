package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.world.phys.Vec3;

/** Legacy flight modes and LiquidBounce's Creative flight, activated with native double jump.
 * Creative adaptation copyright (c) 2015–2026 CCBlueX, GPL-3.0-or-later.
 * See LICENSES/LIQUIDBOUNCE-CUBECRAFT-FLY.md. */
public final class FlyModule {
    public final Option mode = Option.choice("Mode", "Basic",
            "Basic", "Creative", "GroundSpoof", "Rewound", "AAC1.9.10", "AAC3.0.5", "AAC3.1.6-Gomme", "AAC3.3.12", "AAC3.3.12-Glide", "AAC3.3.13");
    public final Option horizontalSpeed = Option.decimal("Horizontal Speed", 0.8, 0.1, 3.0, 0.1).when(() -> !creative());
    public final Option verticalSpeed = Option.decimal("Vertical Speed", 0.35, 0.1, 2.0, 0.05).when(() -> !creative());
    public final Option creativeSpeed = Option.decimal("Speed", .1, .1, 5, .01).when(this::creative);
    public final Option creativeSprint = Option.toggle("Sprint Speed", true).when(this::creative);
    public final Option creativeSprintSpeed = Option.decimal("Sprint Speed Value", .1, .1, 5, .01).when(() -> creative() && creativeSprint.on());
    public final Option creativeMaxVelocity = Option.decimal("Max Velocity", 4, 1, 20, .1).when(this::creative);
    public final Option creativeBypass = Option.toggle("Bypass Vanilla Check", true).when(this::creative);
    public final Option aacSpeed = Option.decimal("AAC1.9.10-Speed", 0.3, 0.0, 1.0, 0.01).when(() -> mode.value().equals("AAC1.9.10"));
    public final Option aacFast = Option.toggle("AAC3.0.5-Fast", true).when(() -> mode.value().equals("AAC3.0.5"));
    public final Option aacMotion = Option.decimal("AAC3.3.12-Motion", 10.0, 0.1, 10.0, 0.1).when(() -> mode.value().equals("AAC3.3.12"));
    public final Option aacMotion2 = Option.decimal("AAC3.3.13-Motion", 10.0, 0.1, 10.0, 0.1).when(() -> mode.value().equals("AAC3.3.13"));
    public final Option rewoundSpeed = Option.decimal("Rewound Speed", 1.0, 0.5, 5.0, 0.05).when(() -> mode.value().equals("Rewound"));
    public final Option rewoundDamage = Option.choice("Rewound Damage", "Normal", "Normal", "Wait", "None")
            .when(() -> mode.value().equals("Rewound"));
    public final Option rewoundTimer = Option.toggle("Rewound Timer", true).when(() -> mode.value().equals("Rewound"));
    public final Option rewoundTimerSpeed = Option.decimal("Rewound Timer Speed", 2.0, 0.5, 10.0, 0.05)
            .when(() -> mode.value().equals("Rewound") && rewoundTimer.on());
    public final Option rewoundTimerTime = Option.number("Rewound Timer Time", 500, 5, 2000, 5)
            .when(() -> mode.value().equals("Rewound") && rewoundTimer.on());

    public final Module module = Modules.toggle("Fly", "Movement", "Simple client flight", false,
            mode, horizontalSpeed, verticalSpeed, creativeSpeed, creativeSprint, creativeSprintSpeed, creativeMaxVelocity, creativeBypass,
            aacSpeed, aacFast, aacMotion, aacMotion2,
            rewoundSpeed, rewoundDamage, rewoundTimer, rewoundTimerSpeed, rewoundTimerTime);

    private boolean wasEnabled;
    private boolean wasFlying;
    private double startY;
    private double jump = 3.8;
    private int aacTick;
    private int glideTick;
    private boolean aacNoFlag;
    private boolean aacWasDead;
    private long rewoundStartMs;
    private LocalPlayer owner;
    private LocalPlayer creativeOwner;
    private boolean originalMayFly, originalFlying;
    private float originalFlyingSpeed;

    private boolean creative() { return mode.value().equals("Creative"); }

    /** Grants native flight permission before Minecraft evaluates its double-jump timer. */
    public void beforeInput(LocalPlayer player) {
        if (creativeOwner != null && (!module.active() || !creative() || creativeOwner != player || !player.isAlive())) restoreCreative();
        if (!module.active() || !creative() || player == null || !player.isAlive()) return;
        if (wasEnabled) onDisable(owner);
        if (creativeOwner == null) {
            creativeOwner = player;
            originalMayFly = player.getAbilities().mayfly;
            originalFlying = player.getAbilities().flying;
            originalFlyingSpeed = player.getAbilities().getFlyingSpeed();
        }
        player.getAbilities().mayfly = true;
        var client = Minecraft.getInstance();
        player.getAbilities().setFlyingSpeed((float)(creativeSprint.on() && client.options.keySprint.isDown()
                ? creativeSprintSpeed.decimal() : creativeSpeed.decimal()));
    }

    public void serverAbilities(LocalPlayer player, ClientboundPlayerAbilitiesPacket packet) {
        if (player == null || creativeOwner != player) return;
        originalMayFly = packet.canFly();
        originalFlying = packet.isFlying();
        originalFlyingSpeed = packet.getFlyingSpeed();
        beforeInput(player);
    }

    private void restoreCreative() {
        if (creativeOwner == null) return;
        var abilities = creativeOwner.getAbilities();
        abilities.mayfly = originalMayFly;
        if (!originalMayFly) abilities.flying = originalFlying;
        abilities.setFlyingSpeed(originalFlyingSpeed);
        creativeOwner = null;
    }

    private boolean flyDown(LocalPlayer player) {
        return module.active() && creative() && player == creativeOwner && player.getAbilities().flying && creativeBypass.on()
                && player.tickCount % 40 == 0 && player.level().getBlockStates(player.getBoundingBox().move(0, -.55, 0)).allMatch(state -> state.isAir());
    }

    public Packet<?> outgoing(Minecraft client, Packet<?> packet) {
        if (!(packet instanceof ServerboundMovePlayerPacket move) || !move.hasPosition() || client.player == null
                || !client.isSameThread() || !flyDown(client.player)) return packet;
        var p = client.player;
        double x = move.getX(p.getX()), y = p.yo - .04, z = move.getZ(p.getZ());
        return move.hasRotation() ? new ServerboundMovePlayerPacket.PosRot(x, y, z, move.getYRot(p.getYRot()), move.getXRot(p.getXRot()),
                move.isOnGround(), move.horizontalCollision()) : new ServerboundMovePlayerPacket.Pos(x, y, z, move.isOnGround(), move.horizontalCollision());
    }

    public float rewoundTimerProgress(LocalPlayer player) {
        if (!module.active() || player == null || owner != player || !mode.value().equals("Rewound") || !rewoundTimer.on()) return -1;
        long elapsed = System.nanoTime() / 1_000_000L - rewoundStartMs;
        return elapsed >= 0 && elapsed < rewoundTimerTime.number() ? elapsed / (float) rewoundTimerTime.number() : -1;
    }

    public void tick(Minecraft client) {
        LocalPlayer p = client.player;
        beforeInput(p);
        if (module.active() && creative()) {
            if (p == null || !p.isAlive() || !p.getAbilities().flying) return;
            double maximum = creativeMaxVelocity.decimal();
            if (p.getDeltaMovement().lengthSqr() > maximum * maximum) p.setDeltaMovement(p.getDeltaMovement().normalize().scale(maximum));
            if (client.gui.screen() == null && flyDown(p)) p.connection.send(new ServerboundMovePlayerPacket.Pos(
                    p.getX(), p.getY(), p.getZ(), p.onGround(), p.horizontalCollision));
            return;
        }
        if (!module.active()) {
            if (wasEnabled) onDisable(p);
            return;
        }
        if (!wasEnabled || owner != p) {
            onEnable(p);
        }
        if (p == null || client.gui.screen() != null || !p.isAlive()) return;
        String m = mode.value();
        if (m.startsWith("AAC")) {
            tickAac(client, p, m);
            return;
        }
        if ("Rewound".equals(m)) {
            tickRewound(client, p);
            return;
        }
        p.getAbilities().flying = true;
        p.getAbilities().setFlyingSpeed(0.05f);
        double vy = 0.0;
        if (client.options.keyJump.isDown()) vy = verticalSpeed.decimal();
        else if (client.options.keyShift.isDown()) vy = -verticalSpeed.decimal();
        setHorizontal(p, horizontalSpeed.decimal(), vy);
        if ("GroundSpoof".equals(m)) p.setOnGround(true);
    }

    private void tickRewound(Minecraft client, LocalPlayer p) {
        long elapsed = (System.nanoTime() / 1_000_000L) - rewoundStartMs;
        if (rewoundTimer.on() && elapsed < rewoundTimerTime.number()) {
            VibeFabric.MODULES.world.setTimerOverride("fly", rewoundTimerSpeed.decimal());
        } else {
            VibeFabric.MODULES.world.clearTimerOverride("fly");
        }
        double vy = 0.0;
        if (client.options.keyJump.isDown()) vy = verticalSpeed.decimal();
        else if (client.options.keyShift.isDown()) vy = -verticalSpeed.decimal();
        setHorizontal(p, rewoundSpeed.decimal() * 0.45, vy);
        p.setOnGround(true);
    }

    private void tickAac(Minecraft client, LocalPlayer p, String m) {
        if ("AAC1.9.10".equals(m)) {
            if (client.options.keyJump.isDown()) jump += 0.2;
            if (client.options.keyShift.isDown()) jump -= 0.2;
            if (startY + jump > p.getY()) {
                if (p.connection != null) p.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, p.horizontalCollision));
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, 0.8, v.z);
                MovementSupport.strafe(p, aacSpeed.decimal());
            }
            MovementSupport.strafe(p, MovementSupport.horizontalSpeed(p));
            return;
        }
        if ("AAC3.0.5".equals(m)) {
            if (aacTick == 2) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, 0.1, v.z);
            } else if (aacTick > 2) {
                aacTick = 0;
            }
            if (aacFast.on() && p.input.getMoveVector().x == 0f) {
                MovementSupport.strafe(p, Math.max(MovementSupport.horizontalSpeed(p), 0.32));
            }
            aacTick++;
            return;
        }
        if ("AAC3.1.6-Gomme".equals(m)) {
            p.getAbilities().flying = true;
            Vec3 v = p.getDeltaMovement();
            if (aacTick == 2) p.setDeltaMovement(v.x, v.y + 0.05, v.z);
            else if (aacTick > 2) {
                p.setDeltaMovement(v.x, v.y - 0.05, v.z);
                aacTick = 0;
            }
            aacTick++;
            if (!aacNoFlag && p.connection != null) {
                p.connection.send(new ServerboundMovePlayerPacket.Pos(p.getX(), p.getY(), p.getZ(), p.onGround(), p.horizontalCollision));
            }
            if (p.getY() <= 0.0) aacNoFlag = true;
            return;
        }
        if ("AAC3.3.12".equals(m)) {
            if (p.getY() < -70.0) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, aacMotion.decimal(), v.z);
            }
            VibeFabric.MODULES.world.setTimerOverride("fly", InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) ? 0.2 : 1.0);
            return;
        }
        if ("AAC3.3.12-Glide".equals(m)) {
            if (!p.onGround()) glideTick++;
            if (glideTick == 2) VibeFabric.MODULES.world.setTimerOverride("fly", 1.0);
            else if (glideTick == 12) VibeFabric.MODULES.world.setTimerOverride("fly", 0.1);
            else if (glideTick >= 12 && !p.onGround()) {
                glideTick = 0;
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, 0.015, v.z);
            }
            return;
        }
        // AAC3.3.13
        if (!p.isAlive()) aacWasDead = true;
        if (aacWasDead || p.onGround()) {
            aacWasDead = false;
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, aacMotion2.decimal(), v.z);
            p.setOnGround(false);
        }
        VibeFabric.MODULES.world.setTimerOverride("fly", InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) ? 0.2 : 1.0);
    }

    private void setHorizontal(LocalPlayer p, double speed, double vy) {
        double[] orbit = VibeFabric.MODULES.movement.targetStrafe.speedDirection();
        if (orbit != null) {
            p.setDeltaMovement(orbit[0] * speed, vy, orbit[1] * speed);
            return;
        }
        var move = p.input.getMoveVector();
        double forward = move.y, strafe = move.x;
        double len = Math.hypot(forward, strafe);
        if (len < 0.001) {
            p.setDeltaMovement(0.0, vy, 0.0);
            return;
        }
        forward /= len;
        strafe /= len;
        double yaw = Math.toRadians(MoveFix.angles(p).yaw());
        p.setDeltaMovement((-Math.sin(yaw) * forward + Math.cos(yaw) * strafe) * speed,
                vy, (Math.cos(yaw) * forward + Math.sin(yaw) * strafe) * speed);
    }

    private void onEnable(LocalPlayer p) {
        wasEnabled = true;
        owner = p;
        wasFlying = p != null && p.getAbilities().flying;
        startY = p != null ? p.getY() : 0.0;
        jump = 3.8;
        aacTick = 0;
        glideTick = 0;
        aacNoFlag = false;
        aacWasDead = false;
        rewoundStartMs = System.nanoTime() / 1_000_000L;
    }

    public void onDisable(LocalPlayer p) {
        restoreCreative();
        wasEnabled = false;
        VibeFabric.MODULES.world.clearTimerOverride("fly");
        LocalPlayer target = p != null ? p : owner;
        owner = null;
        if (target != null) {
            target.getAbilities().flying = wasFlying;
            target.setDeltaMovement(0.0, 0.0, 0.0);
        }
        aacNoFlag = false;
        aacWasDead = false;
        aacTick = 0;
        glideTick = 0;
    }
}
