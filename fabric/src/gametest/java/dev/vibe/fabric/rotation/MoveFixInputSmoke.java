package dev.vibe.fabric.rotation;

import dev.vibe.fabric.VibeFabric;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Options;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Drives the real keyboard input path using the optional Test extension's fixed yaw. */
public final class MoveFixInputSmoke {
    private MoveFixInputSmoke() { }

    public static void verify(ClientGameTestContext context, TestSingleplayerContext session) {
        var clientModules = VibeFabric.MODULES;
        var test = clientModules.all.stream().filter(module -> module.name().equals("Test")).findFirst()
                .orElseThrow(() -> new AssertionError("The MoveFix Test extension did not load"));
        var yaw = test.options().stream().filter(option -> option.label().equals("Yaw")).findFirst().orElseThrow();
        var server = session.getServer();
        String oldCorrection = clientModules.correction.value();
        server.runCommand("gamemode survival @p");
        server.runCommand("fill 22 -61 22 38 -61 38 minecraft:stone");
        try {
            for (String mode : List.of("Silent", "Strict")) {
                for (boolean diagonal : List.of(false, true)) {
                    int originX = diagonal ? 33 : 28;
                    int rotation = diagonal ? -90 : 90;
                    server.runCommand("tp @p " + originX + ".5 -60 30.5 0 0");
                    context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getX() - (originX + .5)) < .01, 120);
                    context.runOnClient(c -> {
                        clientModules.correction.set(mode);
                        yaw.set(Integer.toString(rotation));
                        test.enabled().set("On");
                    });
                    context.waitFor(c -> Math.abs(Mth.wrapDegrees(MoveFix.angles(c.player).yaw() - rotation)) < .01, 40);
                    Vec3 start = context.computeOnClient(c -> {
                        c.options.keyUp.setDown(true);
                        c.options.keyRight.setDown(diagonal);
                        return c.player.position();
                    });
                    context.waitTicks(5);
                    Vec3 walked = context.computeOnClient(c -> c.player.position().subtract(start));
                    boolean silent = "Silent".equals(mode);
                    Vec3 expected = diagonal ? new Vec3(silent ? -1 : 1, 0, 1)
                            : silent ? new Vec3(0, 0, 1) : new Vec3(-1, 0, 0);
                    assertDirection(mode, "walk", walked, expected);

                    Vec3 jumpStart = context.computeOnClient(c -> {
                        c.options.keyJump.setDown(true);
                        return c.player.position();
                    });
                    context.waitTicks(3);
                    Vec3 jumped = context.computeOnClient(c -> {
                        releaseKeys(c.options);
                        if (Math.abs(c.player.getYRot()) > .01) throw new AssertionError("The camera yaw changed");
                        return c.player.position().subtract(jumpStart);
                    });
                    assertDirection(mode, "jump", jumped, expected);
                    if (jumped.y < .25) throw new AssertionError(mode + " did not jump: " + jumped);
                    VibeFabric.LOGGER.info("MoveFix {} {} input: walked {}, jumped {}",
                            mode, diagonal ? "W+D" : "W", walked, jumped);
                }
            }
        } finally {
            context.runOnClient(c -> {
                releaseKeys(c.options);
                test.enabled().set("Off");
                clientModules.correction.set(oldCorrection);
            });
        }
    }

    private static void releaseKeys(Options options) {
        options.keyUp.setDown(false);
        options.keyRight.setDown(false);
        options.keyJump.setDown(false);
    }

    private static void assertDirection(String mode, String action, Vec3 displacement, Vec3 expected) {
        Vec3 horizontal = new Vec3(displacement.x, 0, displacement.z);
        if (horizontal.length() < .08 || horizontal.normalize().dot(expected.normalize()) < .98)
            throw new AssertionError(mode + " " + action + " expected " + expected + ", moved " + displacement);
    }
}
