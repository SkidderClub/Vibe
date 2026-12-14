package dev.vibe.fabric.module;

import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.VisualRoute;
import dev.vibe.fabric.rotation.MoveFix;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Port of Legacy's AutoWalkModule: Forward walking, player following, and coordinate/patrol navigation. */
public final class AutoWalkModule {
    public final Option mode = Option.choice("Mode", "Forward", "Forward", "Path");
    public final Option pathMode = Option.choice("Path Mode", "Player", "Player", "Position")
            .when(() -> mode.value().equals("Path"));
    public final Option posX = Option.number("Position X", 0, -30000000, 30000000, 1).when(this::positionMode);
    public final Option posY = Option.number("Position Y", 64, -64, 320, 1).when(this::positionMode);
    public final Option posZ = Option.number("Position Z", 0, -30000000, 30000000, 1).when(this::positionMode);
    public final Option patrol = Option.toggle("Patrol", false).when(this::positionMode);
    public final Option patrolRadius = Option.decimal("Patrol Radius", 6.0, 1.0, 128.0, 0.5)
            .when(() -> positionMode() && patrol.on());
    public final Option autoJump = Option.toggle("Auto Jump", true);
    public final Option sprint = Option.toggle("Sprint", false);
    public final Option noRotate = Option.toggle("NoRotate", false).when(() -> mode.value().equals("Path"));
    public final Option yawSpeed = Option.number("Yaw Speed", 180, 20, 720, 10)
            .when(() -> mode.value().equals("Path") && !noRotate.on());
    public final Option rotatePitch = Option.toggle("Rotate Pitch", true)
            .when(() -> mode.value().equals("Path") && !noRotate.on());
    public final Option pitchSpeed = Option.number("Pitch Speed", 90, 10, 360, 5)
            .when(() -> mode.value().equals("Path") && !noRotate.on() && rotatePitch.on());
    public final Option showPath = Option.toggle("Show Path", true).when(() -> mode.value().equals("Path"));

    public final Module module = Modules.toggle("AutoWalk", "Movement",
            "Walk forward, follow a player or navigate to coordinates", false,
            mode, pathMode, posX, posY, posZ, patrol, patrolRadius, autoJump, sprint,
            noRotate, yawSpeed, rotatePitch, pitchSpeed, showPath);

    private boolean driving;
    private boolean jump;
    private float wantedYaw;
    private float wantedPitch;
    private List<Vec3> route = List.of();
    private int waypoint;
    private int repathTicks;
    private double patrolAngle;
    private ClientLevel world;

    private boolean positionMode() {
        return mode.value().equals("Path") && pathMode.value().equals("Position");
    }

    public void setPosition(BlockPos pos) {
        posX.set(Integer.toString(pos.getX()));
        posY.set(Integer.toString(pos.getY()));
        posZ.set(Integer.toString(pos.getZ()));
    }

    public boolean isDriving() {
        return driving;
    }

    public void tick(Minecraft client) {
        driving = false;
        jump = false;
        LocalPlayer p = client.player;
        ClientLevel level = client.level;
        if (world != level) {
            world = level;
            route = List.of();
            waypoint = 0;
        }
        if (!module.active() || p == null || level == null || !p.isAlive() || p.isPassenger()
                || VibeFabric.CAMERA.flying() || MoveFix.hasForcedMovement() || !guiAllowed(client)) {
            route = List.of();
            return;
        }
        if (mode.value().equals("Forward")) {
            route = List.of();
            driving = true;
            jump = p.isInWater() || shouldJumpObstacle(level, p, p.getYRot());
            return;
        }
        BlockPos goal = resolveGoal(level, p);
        if (goal == null) {
            route = List.of();
            return;
        }
        double distSq = p.position().distanceToSqr(goal.getX() + 0.5, p.getY(), goal.getZ() + 0.5);
        if (positionMode() && !patrol.on() && distSq <= 0.36 && Math.abs(goal.getY() - p.getY()) < 1.2) {
            route = List.of();
            return;
        }
        if (repathTicks-- <= 0 || route.isEmpty()) {
            int range = Math.max(24, VibeFabric.MODULES.visuals.navigation.range.getInt());
            route = VisualRoute.find(level, p, goal, range, true);
            waypoint = route.size() > 1 ? 1 : 0;
            repathTicks = 8;
        }
        Vec3 targetPos = Vec3.atBottomCenterOf(goal);
        if (!route.isEmpty()) {
            while (waypoint < route.size() - 1) {
                Vec3 node = route.get(waypoint);
                double dx = node.x - p.getX(), dz = node.z - p.getZ();
                if (dx * dx + dz * dz <= 0.85 && Math.abs(node.y - p.getY()) < 1.1) waypoint++;
                else break;
            }
            targetPos = route.get(Math.min(waypoint, route.size() - 1));
        }
        double dx = targetPos.x - p.getX();
        double dz = targetPos.z - p.getZ();
        double dy = targetPos.y - p.getY();
        wantedYaw = dx * dx + dz * dz < 1e-4 ? p.getYRot() : (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        wantedPitch = (float) Math.max(-35.0, Math.min(35.0, -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
        jump = p.isInWater() || (autoJump.on() && p.onGround()
                && (dy > p.maxUpStep() + 0.05 || shouldJumpObstacle(level, p, wantedYaw)));
        driving = true;
    }

    public void input(LocalPlayer p) {
        if (!module.active() || !driving) return;
        Input keys = p.input.keyPresses;
        boolean forward = true;
        boolean left = keys.left();
        boolean right = keys.right();
        boolean backward = keys.backward();
        if (mode.value().equals("Path")) {
            if (!noRotate.on()) {
                float dyaw = RotationMath.difference(wantedYaw, p.getYRot());
                float maxYaw = yawSpeed.number() / 20f;
                p.setYRot(p.getYRot() + RotationMath.clamp(dyaw, -maxYaw, maxYaw));
                if (rotatePitch.on()) {
                    float dpitch = wantedPitch - p.getXRot();
                    float maxPitch = pitchSpeed.number() / 20f;
                    p.setXRot(RotationMath.clamp(p.getXRot() + RotationMath.clamp(dpitch, -maxPitch, maxPitch), -90f, 90f));
                }
                float remaining = RotationMath.difference(wantedYaw, p.getYRot());
                if (Math.abs(remaining) > 25f) {
                    left = remaining < 0;
                    right = remaining > 0;
                }
            } else {
                double rel = Math.toRadians(RotationMath.difference(wantedYaw, p.getYRot()));
                forward = Math.cos(rel) > 0.35;
                backward = Math.cos(rel) < -0.35;
                left = -Math.sin(rel) > 0.35;
                right = -Math.sin(rel) < -0.35;
            }
        }
        boolean shouldJump = keys.jump() || jump;
        boolean shouldSprint = keys.sprint() || sprint.on();
        p.input.keyPresses = new Input(forward, backward, left, right, shouldJump, keys.shift(), shouldSprint);
        if (sprint.on() && forward && !keys.shift() && !p.horizontalCollision) p.setSprinting(true);
    }

    public void render() {
        if (!module.active() || !mode.value().equals("Path") || !showPath.on() || route.size() < 2) return;
        for (int i = 1; i < route.size(); i++) {
            Gizmos.line(route.get(i - 1), route.get(i), 0xDD5CE1E6, 2.2f);
        }
    }

    private BlockPos resolveGoal(ClientLevel level, LocalPlayer p) {
        if (positionMode()) {
            BlockPos center = new BlockPos(posX.number(), posY.number(), posZ.number());
            if (!patrol.on()) return center;
            double r = patrolRadius.decimal();
            BlockPos target = BlockPos.containing(center.getX() + 0.5 + Math.cos(patrolAngle) * r,
                    center.getY(), center.getZ() + 0.5 + Math.sin(patrolAngle) * r);
            if (p.position().distanceToSqr(target.getX() + 0.5, p.getY(), target.getZ() + 0.5) < 4.0) {
                patrolAngle += Math.PI * 0.4;
            }
            return target;
        }
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player other : level.players()) {
            if (other == p || !VibeFabric.MODULES.targets.canTarget(other)) continue;
            double d = p.distanceToSqr(other);
            if (d < best) {
                best = d;
                nearest = other;
            }
        }
        return nearest == null ? null : nearest.blockPosition();
    }

    private boolean shouldJumpObstacle(ClientLevel level, LocalPlayer p, float yaw) {
        if (!autoJump.on() || !p.onGround() || !p.horizontalCollision) return false;
        double rad = Math.toRadians(yaw);
        AABB ahead = p.getBoundingBox().move(-Math.sin(rad) * 0.5, 0, Math.cos(rad) * 0.5);
        return !level.noBlockCollision(p, ahead) && level.noBlockCollision(p, ahead.move(0, 1.25, 0));
    }

    private static boolean guiAllowed(Minecraft client) {
        return client.gui.screen() == null
                || VibeFabric.MODULES.guiMove.module.active() && VibeFabric.MODULES.guiMove.allowAutoWalk.on();
    }
}
