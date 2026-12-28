package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.world.phys.Vec3;

/** Basic moves only the camera from the third person view, and Drone still flies. */
public final class FreecamSmoke {
    private FreecamSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var visuals = VibeFabric.MODULES.visuals;
        var settings = visuals.flight;
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            context.waitTicks(40);
            context.runOnClient(c -> {
                expect(settings.camera.is("Drone"), "Drone is not the default");
                c.player.setXRot(10);
                settings.camera.setValue("Basic");
            });
            Vec3 body = context.computeOnClient(c -> c.player.position());
            for (CameraType type : CameraType.values()) {
                context.runOnClient(c -> c.options.setCameraType(type));
                context.waitTicks(25);
                Vec3 before = context.computeOnClient(c -> c.gameRenderer.mainCamera().position());
                context.runOnClient(c -> visuals.freecam.enabled().set("On"));
                context.waitTicks(5);
                context.runOnClient(c -> {
                    var camera = c.gameRenderer.mainCamera();
                    double distance = camera.position().distanceTo(c.player.getEyePosition());
                    expect(distance > 3 && distance < 4.6, type + " started " + distance + " blocks away");
                    expect(type.isFirstPerson() || camera.position().distanceTo(before) < .1, type + " jumped on start");
                    Vec3 toPlayer = c.player.getEyePosition().subtract(camera.position()).normalize();
                    expect(toPlayer.dot(Vec3.directionFromRotation(camera.xRot(), camera.yRot())) > .98, type + " does not face the player");
                    expect(VibeFabric.CAMERA.roll() == 0 && !VibeFabric.CAMERA.drone(), type + " still flies the drone");
                });
                context.takeScreenshot("freecam-basic-" + type.name().toLowerCase(java.util.Locale.ROOT));
                context.runOnClient(c -> visuals.freecam.enabled().set("Off"));
                context.waitTicks(5);
            }
            context.runOnClient(c -> {
                c.options.setCameraType(CameraType.FIRST_PERSON);
                visuals.freecam.enabled().set("On");
            });
            context.waitTicks(5);
            float yaw = context.computeOnClient(c -> c.player.getYRot());
            for (int key = 0; key < 6; key++) {
                int index = key;
                Vec3 from = context.computeOnClient(c -> VibeFabric.CAMERA.position());
                context.runOnClient(c -> keys(c)[index].setDown(true));
                context.waitTicks(10);
                context.runOnClient(c -> keys(c)[index].setDown(false));
                context.waitTicks(10);
                context.runOnClient(c -> {
                    Vec3 moved = VibeFabric.CAMERA.position().subtract(from);
                    Vec3 ahead = Vec3.directionFromRotation(0, VibeFabric.CAMERA.yaw());
                    Vec3 left = Vec3.directionFromRotation(0, VibeFabric.CAMERA.yaw() - 90);
                    Vec3 way = new Vec3[]{ahead, ahead.scale(-1), left, left.scale(-1), new Vec3(0, 1, 0), new Vec3(0, -1, 0)}[index];
                    expect(moved.length() > .5 && moved.normalize().dot(way) > .99, "Key " + index + " moved the camera by " + moved);
                });
            }
            Vec3 rest = context.computeOnClient(c -> VibeFabric.CAMERA.position());
            context.runOnClient(c -> {
                expect(VibeFabric.CAMERA.turn(400, -100), "The mouse did not turn the camera");
                c.options.keyUp.setDown(true);
                c.options.keyJump.setDown(true);
            });
            context.waitTicks(15);
            context.runOnClient(c -> {
                c.options.keyUp.setDown(false);
                c.options.keyJump.setDown(false);
            });
            context.waitTicks(20);
            Vec3 still = context.computeOnClient(c -> VibeFabric.CAMERA.position());
            context.waitTicks(10);
            context.runOnClient(c -> {
                expect(still.distanceTo(rest) > 1, "The camera did not move");
                expect(VibeFabric.CAMERA.position().distanceTo(still) < .02, "The camera drifts without a key");
                expect(c.player.position().distanceTo(body) < .01 && c.player.getYRot() == yaw, "The player moved with the camera");
                VibeFabric.CAMERA.turn(-1000, 200);
            });
            context.waitTicks(3);
            context.takeScreenshot("freecam-basic-moved");
            context.runOnClient(c -> settings.camera.setValue("Drone"));
            context.waitTicks(5);
            context.takeScreenshot("freecam-drone");
            context.runOnClient(c -> {
                expect(VibeFabric.CAMERA.drone(), "Drone did not take over");
                c.options.keyUp.setDown(true);
            });
            context.waitTicks(10);
            context.runOnClient(c -> {
                c.options.keyUp.setDown(false);
                expect(VibeFabric.CAMERA.position().distanceTo(still) > .3, "The drone did not fly");
                settings.camera.setValue("Basic");
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                expect(VibeFabric.CAMERA.roll() == 0, "Basic kept the drone's tilt");
                visuals.freecam.enabled().set("Off");
            });
            // With a wall behind the player the camera stays in front of it.
            session.getServer().runCommand("execute at @p rotated as @p rotated ~ 0 run fill ^-2 ^ ^-2 ^2 ^4 ^-2 minecraft:stone");
            context.waitTicks(20);
            context.runOnClient(c -> {
                settings.collisions.setEnabled(true);
                visuals.freecam.enabled().set("On");
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                double distance = VibeFabric.CAMERA.position().distanceTo(c.player.getEyePosition());
                expect(distance < 2.2, "The camera started behind a wall, " + distance + " blocks away");
                c.options.keyDown.setDown(true);
            });
            context.waitTicks(15);
            context.runOnClient(c -> {
                c.options.keyDown.setDown(false);
                double distance = VibeFabric.CAMERA.position().distanceTo(c.player.getEyePosition());
                expect(distance < 2.6, "Collisions let the camera through a wall");
                settings.collisions.setEnabled(false);
                settings.camera.setValue("Drone");
                visuals.freecam.enabled().set("Off");
            });
        }
    }

    private static net.minecraft.client.KeyMapping[] keys(net.minecraft.client.Minecraft client) {
        var o = client.options;
        return new net.minecraft.client.KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift};
    }

    private static void expect(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
