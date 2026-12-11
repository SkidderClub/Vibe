package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's LongJumpModule: Custom, AACv1, AACv2, AACv3, and RewoundDiablo. */
public final class LongJumpModule {
    public final Option mode = Option.choice("Mode", "Custom", "Custom", "AACv1", "AACv2", "AACv3", "RewoundDiablo");
    public final Option customMotionY = Option.decimal("Custom Motion Y", 0.05999, 0.0, 1.0, 0.005)
            .when(() -> mode.value().equals("Custom"));
    public final Option customSpeed = Option.decimal("Custom Speed", 1.08, 0.1, 3.0, 0.01)
            .when(() -> mode.value().equals("Custom"));
    public final Option customAirControl = Option.decimal("Custom Air Control", 0.08, 0.0, 1.0, 0.01)
            .when(() -> mode.value().equals("Custom"));
    public final Option autoJump = Option.toggle("Auto Jump", true)
            .when(() -> !mode.value().equals("RewoundDiablo"));

    public final Module module = Modules.toggle("LongJump", "Movement",
            "Custom, legacy AAC and RewoundDiablo long-jump modes", false,
            mode, customMotionY, customSpeed, customAirControl, autoJump);

    private boolean jumped;
    private boolean teleported;
    private int diabloTicks;

    public void tick(Minecraft client) {
        if (!module.active() || client.player == null || client.gui.screen() != null || !client.player.isAlive()) {
            if (!module.active()) reset();
            return;
        }
        LocalPlayer p = client.player;
        String m = mode.value();
        if ("RewoundDiablo".equals(m)) {
            if (p.onGround()) {
                if (diabloTicks == 0) {
                    p.jumpFromGround();
                    MovementSupport.strafe(p, 0.48 * MovementSupport.speedPotionMultiplier(p));
                    diabloTicks = 1;
                } else {
                    module.enabled().set("Off");
                    reset();
                }
            } else if (diabloTicks > 0) {
                diabloTicks++;
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, v.y + 0.028, v.z);
                MovementSupport.strafe(p, Math.max(MovementSupport.horizontalSpeed(p), 0.42 * MovementSupport.speedPotionMultiplier(p)));
            }
            return;
        }
        diabloTicks = 0;
        if (jumped) {
            if (p.onGround() || p.getAbilities().flying) {
                jumped = false;
                return;
            }
            if ("AACv1".equals(m)) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, v.y + 0.05999, v.z);
                MovementSupport.strafe(p, MovementSupport.horizontalSpeed(p) * 1.08);
            } else if ("AACv2".equals(m)) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, v.y + 0.01321, v.z);
                MovementSupport.strafe(p, MovementSupport.horizontalSpeed(p));
            } else if ("AACv3".equals(m)) {
                if (p.fallDistance > 0.5 && !teleported) {
                    double value = 3.0, x = 0.0, z = 0.0;
                    Direction facing = p.getDirection();
                    if (facing == Direction.NORTH) z = -value;
                    else if (facing == Direction.EAST) x = value;
                    else if (facing == Direction.SOUTH) z = value;
                    else if (facing == Direction.WEST) x = -value;
                    p.setPos(p.getX() + x, p.getY(), p.getZ() + z);
                    teleported = true;
                }
            } else {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, v.y + customMotionY.decimal(), v.z);
                if (customAirControl.decimal() > 0.0) {
                    MovementSupport.strafe(p, Math.max(MovementSupport.horizontalSpeed(p), customSpeed.decimal()));
                }
            }
            return;
        }
        if (autoJump.on() && p.onGround() && MovementSupport.moving(p)) {
            jumped = true;
            teleported = false;
            p.jumpFromGround();
        }
    }

    public void reset() {
        jumped = false;
        teleported = false;
        diabloTicks = 0;
    }
}
