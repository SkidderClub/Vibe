package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's SpeedModule: Legit, GroundStrafe, Custom, AAC modes, and Rewound. */
public final class SpeedModule {
    public final Option mode = Option.choice("Mode", "Legit",
            "Legit", "GroundStrafe", "Custom", "AACYSpoof", "AACHop3.3.13", "AACHop3.5.0", "AACHop4", "AACHop5", "Rewound");
    public final Option rewoundTimer = Option.toggle("Use timer", true).when(() -> mode.value().equals("Rewound"));
    public final Option rewoundFastFall = Option.choice("Fast fall", "Off", "Off", "Snap", "Push")
            .when(() -> mode.value().equals("Rewound"));
    public final Option customY = Option.decimal("Custom Y", 0.42, 0.0, 4.0, 0.01).when(() -> mode.value().equals("Custom"));
    public final Option customGroundStrafe = Option.decimal("Ground Strafe", 1.6, 0.0, 2.0, 0.01).when(() -> mode.value().equals("Custom"));
    public final Option customAirStrafe = Option.decimal("Air Strafe", 0.0, 0.0, 2.0, 0.01).when(() -> mode.value().equals("Custom"));
    public final Option customGroundTimer = Option.decimal("Ground Timer", 1.0, 0.1, 2.0, 0.01).when(() -> mode.value().equals("Custom"));
    public final Option customAirTimerTick = Option.number("Air Timer Tick", 5, 1, 20, 1).when(() -> mode.value().equals("Custom"));
    public final Option customAirTimer = Option.decimal("Air Timer", 1.0, 0.1, 2.0, 0.01).when(() -> mode.value().equals("Custom"));
    public final Option resetXZ = Option.toggle("Reset XZ", false).when(() -> mode.value().equals("Custom"));
    public final Option resetY = Option.toggle("Reset Y", false).when(() -> mode.value().equals("Custom"));
    public final Option notOnConsuming = Option.toggle("Not On Consuming", false).when(() -> mode.value().equals("Custom"));
    public final Option notOnFalling = Option.toggle("Not On Falling", false).when(() -> mode.value().equals("Custom"));
    public final Option notOnVoid = Option.toggle("Not On Void", true).when(() -> mode.value().equals("Custom"));

    public final Module module = Modules.toggle("Speed", "Movement",
            "Controls hop, AAC and Rewound movement speed", false,
            mode, rewoundTimer, rewoundFastFall, customY, customGroundStrafe, customAirStrafe,
            customGroundTimer, customAirTimerTick, customAirTimer, resetXZ, resetY,
            notOnConsuming, notOnFalling, notOnVoid);

    private int aacYSpoofStage;
    private boolean aacYSpoofReset;
    private boolean wasEnabled;
    private LocalPlayer waterPlayer;
    private ClientLevel waterWorld;
    private boolean wasLiquid;
    private int resumeAfterWater = Integer.MIN_VALUE;
    private int rewoundStage;
    private boolean rewoundCollided, rewoundLessSlow, rewoundShouldSlow;
    private double rewoundLess, rewoundStair;
    private long rewoundSetback = System.nanoTime() / 1_000_000L;
    private String previousMode = "";

    public void tick(Minecraft client) {
        if (!module.active()) {
            if (wasEnabled) reset();
            return;
        }
        if (!wasEnabled) {
            wasEnabled = true;
            onEnable(client);
        }
        if (!previousMode.equals(mode.value())) {
            previousMode = mode.value();
            resetRewound(client.player);
        }
        if (waterPause(client) || VibeFabric.MODULES.movement.fly.flying()
                || client.player == null || !VibeFabric.MODULES.guiMove.permitsMovement(client.gui.screen()) || !client.player.isAlive()) {
            releaseTimer();
            aacYSpoofStage = 0;
            aacYSpoofReset = false;
            return;
        }
        LocalPlayer p = client.player;
        String m = mode.value();
        if ("Rewound".equals(m)) {
            return;
        }
        if ("Custom".equals(m)) {
            tickCustom(p);
            return;
        }
        if ("AACYSpoof".equals(m)) {
            tickAacYSpoof(p);
            return;
        }
        if ("Legit".equals(m) || "GroundStrafe".equals(m)) {
            releaseTimer();
            if (!p.onGround() || MovementSupport.inLiquid(p) || p.onClimbable() || !MovementSupport.moving(p)) return;
            p.jumpFromGround();
            if ("GroundStrafe".equals(m)) {
                p.setSprinting(true);
                MovementSupport.strafe(p, 0.28);
            }
            return;
        }
        if ("AACHop3.3.13".equals(m)) tickAac3313(p);
        else if ("AACHop3.5.0".equals(m)) tickAac350(p);
        else if ("AACHop4".equals(m)) tickAac4(p);
        else tickAac5(p);
    }

    private void onEnable(Minecraft client) {
        aacYSpoofStage = 0;
        aacYSpoofReset = false;
        resetRewound(client.player);
        LocalPlayer p = client.player;
        if (p == null || waterPause(client) || VibeFabric.MODULES.movement.fly.flying()) return;
        if (mode.value().equals("Custom")) {
            if (resetXZ.on()) MovementSupport.stopXZ(p);
            if (resetY.on()) MovementSupport.stopY(p);
        } else if (mode.value().equals("AACHop3.5.0") && p.onGround()) {
            MovementSupport.stopXZ(p);
        }
    }

    public Vec3 move(LocalPlayer p, Vec3 original) {
        var client = Minecraft.getInstance();
        if (!module.active() || !mode.value().equals("Rewound") || !wasEnabled || p != client.player
                || !VibeFabric.MODULES.guiMove.permitsMovement(client.gui.screen()) || VibeFabric.MODULES.movement.fly.flying()
                || waterPause(client) || p.onClimbable() || p.isPassenger()) return original;
        if (rewoundTimer.on()) VibeFabric.MODULES.world.setTimerOverride("speed", 1.2);
        else releaseTimer();
        if (p.horizontalCollision) rewoundCollided = true;
        if (rewoundCollided) VibeFabric.MODULES.world.setTimerOverride("speed", 1.0);
        if (rewoundCollided) rewoundStage = -1;
        rewoundStair = Math.max(0, rewoundStair - .25);
        rewoundLess = Math.max(0, rewoundLess - (rewoundLess > 1 ? .12 : .11));
        double y = original.y;
        boolean moving = MovementSupport.moving(p);
        boolean support = !p.level().noBlockCollision(p, p.getBoundingBox().move(0, -.01, 0));
        if (support && moving) {
            rewoundCollided = p.horizontalCollision;
            if (rewoundStage >= 0 || rewoundCollided) {
                rewoundStage = 0;
                if (rewoundStair == 0) {
                    p.jumpFromGround();
                    y = .407 + p.getJumpBoostPower();
                    Vec3 velocity = p.getDeltaMovement();
                    p.setDeltaMovement(velocity.x, y, velocity.z);
                }
                rewoundLess += 1;
                rewoundLessSlow = rewoundLess > 1 && !rewoundLessSlow;
                rewoundLess = Math.min(rewoundLess, 1.12);
            }
        }
        if (rewoundStage == 5 && !p.onGround()) {
            if (rewoundFastFall.value().equals("Snap")) y = -.18517061160392762;
            else if (rewoundFastFall.value().equals("Push")) y -= .18999;
            Vec3 velocity = p.getDeltaMovement();
            p.setDeltaMovement(velocity.x, y, velocity.z);
        }
        int boost = p.hasEffect(MobEffects.SPEED) ? p.getEffect(MobEffects.SPEED).getAmplifier() + 1 : 0;
        double base = .2873 * (1 + .2 * boost);
        double speed = (stageSpeed(boost, base) + .0331) * .91;
        if (rewoundStair > 0) speed *= .7 - boost * .1;
        if (rewoundStage < 0) speed = base;
        if (rewoundLessSlow) speed *= .95;
        double x = original.x, z = original.z;
        if (moving) {
            double[] orbit = VibeFabric.MODULES.movement.targetStrafe.speedDirection();
            if (orbit != null) { x = orbit[0] * speed; z = orbit[1] * speed; }
            else {
                double yaw = Math.toRadians(MovementSupport.directionYaw(p));
                x = -Math.sin(yaw) * speed;
                z = Math.cos(yaw) * speed;
            }
            rewoundStage++;
        }
        return new Vec3(x, y, z);
    }

    private double stageSpeed(int boost, double base) {
        long since = System.nanoTime() / 1_000_000L - rewoundSetback;
        double value = base + .028 * boost + boost / 15.0;
        if (rewoundStage == 0) {
            rewoundShouldSlow = since < 500;
            value = .64 + (boost + .028 * boost) * .134;
        } else if (rewoundStage == 1) value = .4145 + boost / 12.5;
        else if (rewoundStage >= 2) value = .4145 + boost / 12.5 - rewoundStage / 250.0;
        if (rewoundShouldSlow || since < 500 || rewoundCollided) value = rewoundStage == 0 ? 0 : .2;
        return Math.max(value, rewoundShouldSlow ? value : base + .028 * boost);
    }

    public void afterMove(LocalPlayer p, Vec3 requested, double beforeY) {
        if (!module.active() || !mode.value().equals("Rewound") || p.noPhysics) return;
        double rise = p.getBoundingBox().minY - beforeY;
        if (p.verticalCollision && rise > Math.max(0, requested.y) + 1e-7) {
            if (rise > .7) rewoundLess = 0;
            if (Math.abs(rise - .5) < 1e-5) rewoundStair = .75;
        }
    }

    public void correction() {
        rewoundStage = -4;
        rewoundSetback = System.nanoTime() / 1_000_000L;
    }

    private void resetRewound(LocalPlayer p) {
        rewoundStage = 2;
        rewoundLess = rewoundStair = 0;
        rewoundCollided = p != null && p.horizontalCollision;
        rewoundLessSlow = rewoundShouldSlow = false;
    }

    private void tickAac3313(LocalPlayer p) {
        releaseTimer();
        if (!MovementSupport.moving(p) || MovementSupport.inLiquid(p) || p.onClimbable() || p.isPassenger() || p.hurtTime > 0) return;
        if (p.onGround() && p.verticalCollision) {
            double yaw = Math.toRadians(MovementSupport.directionYaw(p));
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x - Math.sin(yaw) * 0.202, 0.405, v.z + Math.cos(yaw) * 0.202);
            MovementSupport.strafe(p, MovementSupport.horizontalSpeed(p));
        } else if (p.fallDistance < 0.31) {
            if (MovementSupport.onCarpet(p)) return;
            Vec3 v = p.getDeltaMovement();
            double y = p.horizontalCollision ? v.y : v.y - 0.014999993;
            p.setDeltaMovement(v.x * 1.001, y, v.z * 1.001);
        }
    }

    private void tickAac350(LocalPlayer p) {
        releaseTimer();
        if (!MovementSupport.moving(p) || MovementSupport.inLiquid(p) || p.isShiftKeyDown()) return;
        if (p.fallDistance <= 1.0) {
            if (p.onGround()) {
                p.jumpFromGround();
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x * 1.0118, v.y, v.z * 1.0118);
            } else {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x * 1.00138, v.y - 0.0147, v.z * 1.00138);
            }
        }
    }

    private void tickAac4(LocalPlayer p) {
        VibeFabric.MODULES.world.setTimerOverride("speed", 1.0);
        if (!MovementSupport.moving(p) || MovementSupport.inLiquid(p) || p.onClimbable() || p.isPassenger()) return;
        if (p.onGround()) p.jumpFromGround();
        else if (p.fallDistance <= 0.1) VibeFabric.MODULES.world.setTimerOverride("speed", 1.5);
        else if (p.fallDistance < 1.3) VibeFabric.MODULES.world.setTimerOverride("speed", 0.7);
    }

    private void tickAac5(LocalPlayer p) {
        if (!MovementSupport.moving(p) || MovementSupport.inLiquid(p) || p.onClimbable() || p.isPassenger()) return;
        if (p.onGround()) {
            p.jumpFromGround();
            VibeFabric.MODULES.world.setTimerOverride("speed", 0.9385);
        }
        if (p.fallDistance < 2.5 && p.fallDistance > 0.7) {
            if (p.tickCount % 3 == 0) VibeFabric.MODULES.world.setTimerOverride("speed", 1.925);
            else if (p.fallDistance < 1.25) VibeFabric.MODULES.world.setTimerOverride("speed", 1.7975);
        }
    }

    private void tickAacYSpoof(LocalPlayer p) {
        releaseTimer();
        if (!MovementSupport.moving(p) || MovementSupport.inLiquid(p)
                || p.onClimbable() || MovementSupport.inWeb(p) || p.horizontalCollision) {
            aacYSpoofStage = 0;
            return;
        }
        if (p.onGround()) {
            aacYSpoofReset = true;
            double yaw = Math.toRadians(MovementSupport.directionYaw(p));
            Vec3 v = p.getDeltaMovement();
            double x = v.x - Math.sin(yaw) * 0.2;
            double z = v.z + Math.cos(yaw) * 0.2;
            aacYSpoofStage++;
            if (aacYSpoofStage > 3) {
                x *= 1.01;
                z *= 1.01;
            }
            p.setDeltaMovement(x, 0.42, z);
            return;
        }
        Vec3 v = p.getDeltaMovement();
        double x = aacYSpoofStage > 3 ? v.x * 1.025 : v.x;
        double z = aacYSpoofStage > 3 ? v.z * 1.025 : v.z;
        double y;
        if (aacYSpoofReset) {
            y = -0.21;
            aacYSpoofReset = false;
        } else {
            y = v.y - 0.013;
        }
        p.setDeltaMovement(x, y, z);
    }

    private void tickCustom(LocalPlayer p) {
        ItemStack using = p.getUseItem();
        boolean consuming = p.isUsingItem() && !using.isEmpty()
                && (using.has(DataComponents.CONSUMABLE) || using.has(DataComponents.FOOD));
        boolean blocked = notOnVoid.on() && !MovementSupport.hasCollisionWithin(p, 500)
                || notOnFalling.on() && p.fallDistance > 2.5
                || notOnConsuming.on() && consuming;
        if (blocked) {
            if (p.onGround()) p.jumpFromGround();
            releaseTimer();
            return;
        }
        if (!MovementSupport.moving(p)) return;
        if (p.onGround()) {
            if (customGroundStrafe.decimal() > 0.0) MovementSupport.strafe(p, customGroundStrafe.decimal());
            VibeFabric.MODULES.world.setTimerOverride("speed", customGroundTimer.decimal());
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, customY.decimal(), v.z);
        } else {
            if (customAirStrafe.decimal() > 0.0) MovementSupport.strafe(p, customAirStrafe.decimal());
            double t = p.tickCount % Math.max(1, customAirTimerTick.number()) == 0 ? customAirTimer.decimal() : 1.0;
            VibeFabric.MODULES.world.setTimerOverride("speed", t);
        }
    }

    private boolean waterPause(Minecraft client) {
        LocalPlayer p = client.player;
        if (p != waterPlayer || client.level != waterWorld) {
            waterPlayer = p;
            waterWorld = client.level;
            wasLiquid = false;
            resumeAfterWater = Integer.MIN_VALUE;
        }
        if (p == null) return false;
        if (MovementSupport.inLiquid(p) || VibeFabric.MODULES.movement.jesus.supportsFeet(p)) {
            wasLiquid = true;
            return true;
        }
        if (wasLiquid) {
            wasLiquid = false;
            resumeAfterWater = p.tickCount + 4;
        }
        return p.tickCount < resumeAfterWater;
    }

    private static void releaseTimer() {
        VibeFabric.MODULES.world.clearTimerOverride("speed");
    }

    public void reset() {
        wasEnabled = false;
        aacYSpoofStage = 0;
        aacYSpoofReset = false;
        resetRewound(Minecraft.getInstance().player);
        releaseTimer();
    }
}
