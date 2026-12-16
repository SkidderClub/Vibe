package dev.vibe.fabric.rotation;

import dev.vibe.fabric.VibeFabric;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Optional integration check against an independently started loopback Paper/Grim server. */
public final class GrimMoveFixSmoke {
    private GrimMoveFixSmoke() { }

    public static void verify(ClientGameTestContext context) {
        Properties properties = new Properties();
        Path serverDirectory = Path.of(System.getProperty("vibe.grimServerDirectory"));
        try (var input = Files.newInputStream(serverDirectory.resolve("server.properties"))) {
            properties.load(input);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        if (!"127.0.0.1".equals(properties.getProperty("server-ip")))
            throw new IllegalArgumentException("The integration server must bind to loopback");
        int port = Integer.parseInt(properties.getProperty("server-port"));
        int rconPort = Integer.parseInt(properties.getProperty("rcon.port"));
        String password = properties.getProperty("rcon.password");
        var modules = VibeFabric.MODULES;
        var test = modules.all.stream().filter(m -> m.name().equals("Test")).findFirst().orElseThrow();
        var yaw = test.options().stream().filter(o -> o.label().equals("Yaw")).findFirst().orElseThrow();
        String oldMode = modules.correction.value(), oldYaw = yaw.value();
        String user = context.computeOnClient(c -> c.getUser().getName());
        context.runOnClient(c -> {
            var data = new ServerData("Local Grim MoveFix", "127.0.0.1:" + port, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(c.gui.screen(), c, ServerAddress.parseString(data.ip), data, false, null);
        });
        context.waitFor(c -> c.level != null && c.player != null && c.gui.screen() == null, 1200);
        rcon(rconPort, password, "fill 20 100 20 80 100 80 minecraft:stone");
        rcon(rconPort, password, "gamemode survival " + user);
        rcon(rconPort, password, "tp " + user + " 40.5 101 40.5 0 0");
        context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getY() - 101) < .01, 200);
        context.waitTicks(60);
        VibeFabric.LOGGER.info("Local Grim profile: {}", rcon(rconPort, password, "grim profile " + user));
        try {
            for (String mode : List.of("Off", "Silent", "Strict")) {
                for (int angle : mode.equals("Off") ? new int[]{0} : new int[]{90, -90, 45, 179}) {
                    for (int direction = 0; direction < 8; direction++) {
                        boolean forward = direction == 0 || direction == 4 || direction == 5;
                        boolean backward = direction == 1 || direction == 6 || direction == 7;
                        boolean left = direction == 2 || direction == 4 || direction == 6;
                        boolean right = direction == 3 || direction == 5 || direction == 7;
                        String label = mode + " yaw=" + angle + " keys=" + direction;
                        context.runOnClient(c -> {
                            release(c.options);
                            test.enabled().set("Off");
                            modules.correction.set("Off");
                            MoveFix.discardOwnedState("vibe_example:test");
                        });
                        rcon(rconPort, password, "tp " + user + " 40.5 101 40.5 0 0");
                        context.waitFor(c -> c.player.onGround() && c.player.position().distanceTo(new Vec3(40.5, 101, 40.5)) < .02, 200);
                        context.waitTicks(10);
                        context.runOnClient(c -> {
                            modules.correction.set(mode);
                            yaw.set(Integer.toString(angle));
                            test.enabled().set(mode.equals("Off") ? "Off" : "On");
                        });
                        if (!mode.equals("Off"))
                            context.waitFor(c -> Math.abs(Mth.wrapDegrees(MoveFix.angles(c.player).yaw() - angle)) < .01, 80);
                        rcon(rconPort, password, "say MOVEFIX-CASE " + label);
                        if (direction == 0) VibeFabric.LOGGER.info("Server rotation {}: {}", label,
                                rcon(rconPort, password, "data get entity " + user + " Rotation"));
                        Vec3 start = context.computeOnClient(c -> {
                            c.options.keyUp.setDown(forward);
                            c.options.keyDown.setDown(backward);
                            c.options.keyLeft.setDown(left);
                            c.options.keyRight.setDown(right);
                            c.options.keySprint.setDown(forward);
                            return c.player.position();
                        });
                        context.waitTicks(8);
                        Vec3 walked = context.computeOnClient(c -> c.player.position().subtract(start));
                        Vec3 input = new Vec3((left ? 1 : 0) - (right ? 1 : 0), 0,
                                (forward ? 1 : 0) - (backward ? 1 : 0)).normalize();
                        double movementYaw = mode.equals("Strict") ? Math.toRadians(angle) : 0;
                        Vec3 expected = new Vec3(input.x * Math.cos(movementYaw) - input.z * Math.sin(movementYaw),
                                0, input.z * Math.cos(movementYaw) + input.x * Math.sin(movementYaw));
                        if (walked.horizontalDistance() < .1 || new Vec3(walked.x, 0, walked.z).normalize().dot(expected) < .90)
                            throw new AssertionError(label + " moved " + walked + ", expected heading " + expected);
                        double jumpY = context.computeOnClient(c -> {
                            c.options.keyJump.setDown(true);
                            return c.player.getY();
                        });
                        context.waitTicks(5);
                        double rise = context.computeOnClient(c -> {
                            double height = c.player.getY();
                            release(c.options);
                            return height;
                        }) - jumpY;
                        if (rise < .25) throw new AssertionError(label + " did not jump");
                        context.waitFor(c -> c.player.onGround(), 120);
                        context.waitTicks(8);
                        VibeFabric.LOGGER.info("Grim MoveFix case {}: walked {}, jump rise {}", label, walked, rise);
                    }
                }
            }
            rcon(rconPort, password, "say MOVEFIX-TEST COMPLETE");
            VibeFabric.LOGGER.info("Final local Grim profile: {}", rcon(rconPort, password, "grim profile " + user));
            context.takeScreenshot("vibe-grim-movefix");
        } finally {
            context.runOnClient(c -> {
                release(c.options);
                test.enabled().set("Off");
                yaw.set(oldYaw);
                modules.correction.set(oldMode);
                c.disconnect(new dev.vibe.fabric.screen.VibeHome(), false);
            });
        }
    }

    private static void release(Options options) {
        options.keyUp.setDown(false);
        options.keyDown.setDown(false);
        options.keyLeft.setDown(false);
        options.keyRight.setDown(false);
        options.keyJump.setDown(false);
        options.keySprint.setDown(false);
    }

    private static String rcon(int port, String password, String command) {
        try (var socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(15000);
            packet(socket, 3, password);
            receive(socket);
            packet(socket, 2, command);
            return receive(socket);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static void packet(Socket socket, int type, String value) throws IOException {
        byte[] text = value.getBytes(StandardCharsets.UTF_8);
        var buffer = ByteBuffer.allocate(text.length + 14).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(text.length + 10).putInt(1).putInt(type).put(text).put((byte)0).put((byte)0);
        socket.getOutputStream().write(buffer.array());
        socket.getOutputStream().flush();
    }

    private static String receive(Socket socket) throws IOException {
        var input = socket.getInputStream();
        byte[] header = input.readNBytes(4);
        if (header.length != 4) throw new IOException("RCON closed before its response");
        int length = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (length < 10 || length > 1024 * 1024) throw new IOException("Invalid RCON response length");
        byte[] payload = input.readNBytes(length);
        if (payload.length != length || ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).getInt() == -1)
            throw new IOException("RCON authentication or response failed");
        return new String(payload, 8, length - 10, StandardCharsets.UTF_8);
    }
}
