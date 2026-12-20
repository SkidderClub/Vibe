package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class LegacyCompatibilitySmoke {
    private LegacyCompatibilitySmoke() { }

    public static void verify(ClientGameTestContext context) {
        try { run(context); }
        catch (IOException | InterruptedException error) { throw new AssertionError("Could not run vanilla 1.8.9 smoke test", error); }
    }

    private static void run(ClientGameTestContext context) throws IOException, InterruptedException {
        Path serverJar = Path.of(System.getProperty("vibe.legacyServerJar")).toAbsolutePath();
        Path directory = Files.createTempDirectory(Path.of(".").toAbsolutePath(), "legacy-server-");
        int port;
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) { port = socket.getLocalPort(); }
        Files.writeString(directory.resolve("eula.txt"), "eula=true\n");
        Files.writeString(directory.resolve("server.properties"), """
                server-ip=127.0.0.1
                server-port=%d
                online-mode=false
                level-type=FLAT
                difficulty=0
                spawn-protection=0
                view-distance=4
                """.formatted(port));
        Path log = directory.resolve("console.log");
        var server = new ProcessBuilder(System.getProperty("vibe.legacyJava"), "-Xmx768M", "-jar", serverJar.toString(), "nogui")
                .directory(directory.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try (var console = server.outputWriter()) {
            context.waitFor(client -> contains(log, "For help, type"), 600);
            var name = context.computeOnClient(client -> client.getUser().getName());
            context.runOnClient(client -> {
                String address = "127.0.0.1:" + port;
                var data = new ServerData("Vanilla 1.8.9 compatibility", address, ServerData.Type.OTHER);
                if (!ViaFabricProtocols.configureMiniblox(data)) throw new AssertionError("Could not select protocol 47");
                ConnectScreen.startConnecting(new VibeHome(), client, ServerAddress.parseString(address), data, false, null);
            });
            context.waitFor(client -> client.player != null && client.gui.screen() == null
                    && ViaFabricProtocols.isLegacyJavaConnection(client.getConnection().getConnection()), 600);
            BlockPos spawn = context.computeOnClient(client -> client.player.blockPosition());
            int x = spawn.getX(), z = spawn.getZ();
            String center = (x + .5) + " 100 " + (z + .5);

            command(console, "gamerule naturalRegeneration false");
            command(console, "fill " + (x - 2) + " 99 " + (z - 2) + " " + (x + 2) + " 99 " + (z + 2) + " minecraft:stone");
            command(console, "tp " + name + " " + center + " 0 0");
            command(console, "give " + name + " minecraft:diamond_sword 1");
            context.waitFor(client -> client.player.getY() == 100 && client.player.onGround()
                    && client.player.getMainHandItem().is(Items.DIAMOND_SWORD), 150);
            float initialHealth = context.computeOnClient(client -> client.player.getHealth());
            shootArrow(console, x, z);
            context.waitFor(client -> client.player.getHealth() < initialHealth, 100);
            float unblockedHealth = context.computeOnClient(client -> client.player.getHealth());
            context.waitTicks(25);
            command(console, "tp " + name + " " + center + " 0 0");
            context.waitFor(client -> Math.abs(client.player.getZ() - z - .5) < .05 && client.player.onGround(), 100);
            context.runOnClient(client -> {
                client.options.keyUse.setDown(true);
            });
            context.waitFor(client -> client.player.isUsingItem() && client.player.getUseItem().getUseAnimation() == ItemUseAnimation.BLOCK, 100);
            context.waitTicks(8);
            float beforeBlock = context.computeOnClient(client -> client.player.getHealth());
            shootArrow(console, x, z);
            context.waitFor(client -> client.player.getHealth() < beforeBlock, 100);
            context.runOnClient(client -> {
                if (!client.player.isUsingItem()) throw new AssertionError("Legacy sword use did not stay held");
                float blockedDamage = beforeBlock - client.player.getHealth();
                float unblockedDamage = initialHealth - unblockedHealth;
                if (blockedDamage >= unblockedDamage) {
                    throw new AssertionError("Server applied " + blockedDamage + " blocking damage and " + unblockedDamage + " unblocked damage");
                }
                client.options.keyUse.setDown(false);
            });
            context.waitFor(client -> !client.player.isUsingItem(), 100);

            command(console, "setblock " + (x + 4) + " 99 " + z + " minecraft:stone");
            command(console, "tp " + name + " " + (x + 5.1) + " 100 " + (z + .5) + " 90 87");
            command(console, "replaceitem entity " + name + " slot.hotbar.0 minecraft:stone 32");
            context.waitFor(client -> client.player.getX() > x + 5 && client.player.getY() == 100 && client.player.onGround()
                    && client.player.getMainHandItem().is(Items.STONE), 150);
            context.runOnClient(client -> VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.enabled().set("On"));
            verifyBlock(context, console, log, x + 5, 99, z);

            command(console, "tp " + name + " " + center + " 0 90");
            context.waitFor(client -> client.player.getX() < x + 1 && client.player.getY() == 100 && client.player.onGround(), 100);
            context.runOnClient(client -> {
                var scaffold = VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold;
                scaffold.options().stream().filter(option -> option.label().equals("Tower")).findFirst().orElseThrow().set("Vanilla");
                client.options.keyJump.setDown(true);
            });
            verifyBlock(context, console, log, x, 102, z);
            context.runOnClient(client -> {
                client.options.keyJump.setDown(false);
                VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.enabled().set("Off");
            });
            context.runOnClient(client -> client.disconnect(new VibeHome(), false));
            command(console, "stop");
            if (!server.waitFor(10, TimeUnit.SECONDS)) throw new AssertionError("Vanilla test server did not stop");
        } finally {
            if (server.isAlive()) server.destroyForcibly();
        }
    }

    private static void verifyBlock(ClientGameTestContext context, BufferedWriter console, Path log, int x, int y, int z)
            throws IOException {
        context.waitFor(client -> client.level.getBlockState(new BlockPos(x, y, z)).is(Blocks.STONE), 180);
        command(console, "testforblock " + x + " " + y + " " + z + " minecraft:stone");
        context.waitFor(client -> contains(log, "Successfully found the block at " + x + "," + y + "," + z), 100);
    }

    private static void shootArrow(BufferedWriter console, int x, int z) throws IOException {
        command(console, "summon Arrow " + (x + .5) + " 101.2 " + (z + 2.1)
                + " {Motion:[0.0d,0.0d,-0.8d],damage:6.0d}");
    }

    private static void command(BufferedWriter console, String command) throws IOException {
        console.write(command);
        console.newLine();
        console.flush();
    }

    private static boolean contains(Path log, String message) {
        try { return Files.isRegularFile(log) && Files.readString(log).contains(message); }
        catch (IOException error) { throw new AssertionError(error); }
    }
}
