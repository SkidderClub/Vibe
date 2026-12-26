package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.InventoryEditor.Type;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.inventory.InventorySlots;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Towers, Jesus and the Inventory Manager against a real vanilla server of an older version. */
public final class LegacyFixesSmoke {
    private static final List<String> FAILURES = new ArrayList<>();
    private static BufferedWriter console;
    private static String name;

    private LegacyFixesSmoke() { }

    /** @param protocol the version of the server jar as ViaFabricPlus names it, such as 1.8.x or 1.12.2 */
    public static void verify(ClientGameTestContext context, String protocol) {
        try { run(context, protocol); }
        catch (IOException | InterruptedException error) { throw new AssertionError("Could not run the " + protocol + " server", error); }
        if (!FAILURES.isEmpty()) throw new AssertionError(String.join("\n", FAILURES));
    }

    private static void run(ClientGameTestContext context, String protocol) throws IOException, InterruptedException {
        Path jar = Path.of(System.getProperty("vibe.legacyServerJar")).toAbsolutePath();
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
                view-distance=6
                """.formatted(port));
        Path log = directory.resolve("console.log");
        var server = new ProcessBuilder(System.getProperty("vibe.legacyJava"), "-Xmx768M", "-jar", jar.toString(), "nogui")
                .directory(directory.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try (var writer = server.outputWriter()) {
            console = writer;
            context.waitFor(c -> read(log).contains("For help, type"), 1200);
            name = context.computeOnClient(c -> c.getUser().getName());
            context.runOnClient(c -> {
                if (!ViaFabricProtocols.restore(protocol, false)) throw new AssertionError("Could not select " + protocol);
                String address = "127.0.0.1:" + port;
                ConnectScreen.startConnecting(new VibeHome(), c, ServerAddress.parseString(address),
                        new ServerData("Vanilla " + protocol, address, ServerData.Type.OTHER), false, null);
            });
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 600);
            command("gamerule doDaylightCycle false");
            command("gamerule sendCommandFeedback false");
            command("op " + name);
            // A fall must not kill the player, or every later result is zero.
            command("effect " + name + " minecraft:resistance 100000 4 true");
            context.runOnClient(c -> {
                var hud = new java.util.Properties();
                hud.setProperty("hud.notifications.shown", "Off");
                VibeFabric.HUD.load(hud);
            });
            context.waitTicks(60);
            String parts = System.getProperty("vibe.legacyFixesParts", "jesus,towers,inventory");
            if (parts.contains("jesus")) jesus(context, protocol);
            if (parts.contains("towers")) towers(context, protocol);
            if (parts.contains("inventory")) inventory(context, protocol);
            context.runOnClient(c -> c.disconnect(new VibeHome(), false));
            command("stop");
            if (!server.waitFor(20, TimeUnit.SECONDS)) throw new AssertionError("Server did not stop");
        } finally {
            if (server.isAlive()) server.destroyForcibly();
            context.runOnClient(c -> ViaFabricProtocols.restore("Auto detect", false));
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) FAILURES.add(message);
    }

    private static void place(ClientGameTestContext context, double x, double y, double z, float yaw) throws IOException {
        command(String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f %.1f 10", name, x, y, z, yaw));
        context.waitFor(c -> Math.abs(c.player.getX() - x) < .1 && Math.abs(c.player.getZ() - z) < .1, 100);
        context.runOnClient(c -> c.player.setDeltaMovement(Vec3.ZERO));
    }

    private static void jesus(ClientGameTestContext context, String protocol) throws IOException {
        var jesus = VibeFabric.MODULES.movement.jesus;
        // Water from 41 to 43: the block top is at 44, the visible surface at 43.89.
        command("tp " + name + " 3.5 60 3.5");
        context.waitTicks(20);
        command("fill -1 40 -1 7 43 40 minecraft:stone");
        command("fill 0 41 0 6 43 39 minecraft:water");
        context.waitTicks(20);
        for (String mode : jesus.mode.choices()) for (String start : new String[]{"above", "surface", "deep", "floor"}) {
            context.runOnClient(c -> {
                jesus.module.enabled().set("Off");
                jesus.mode.set(mode);
            });
            place(context, 3.5, switch (start) { case "above" -> 45; case "surface" -> 43.5; case "deep" -> 42.2; default -> 41; }, 3.5, 0);
            context.runOnClient(c -> {
                jesus.module.enabled().set("On");
                c.options.keyUp.setDown(true);
            });
            context.waitTicks(20);
            double from = context.computeOnClient(c -> c.player.getZ());
            double low = 99, high = 0;
            for (int i = 0; i < 40; i++) {
                context.waitTicks(1);
                double y = context.computeOnClient(c -> c.player.getY());
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
            double speed = context.computeOnClient(c -> c.player.getZ() - from) / 40;
            context.runOnClient(c -> {
                c.options.keyUp.setDown(false);
                jesus.module.enabled().set("Off");
            });
            String result = String.format(Locale.ROOT, "Probe %s jesus %s %s: y %.2f..%.2f speed %.3f", protocol, mode, start, low, high, speed);
            VibeFabric.LOGGER.info(result);
            check(low > 43.2 && high < 45 && speed > .05, result);
        }
    }

    private static void option(String label, String value) {
        VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.options().stream()
                .filter(o -> o.label().equals(label)).findFirst().orElseThrow().set(value);
    }

    private static void towers(ClientGameTestContext context, String protocol) throws IOException {
        var scaffold = VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold;
        int column = 0;
        // Blocks can only be filled into loaded chunks.
        command("tp " + name + " 0.5 100 -8");
        context.waitTicks(40);
        for (String rotations : new String[]{"Normal", "Hypixel"}) for (boolean moving : new boolean[]{false, true})
            for (String tower : new String[]{"None", "Vanilla", "Timer", "NCP", "Intave", "RewoundNovoline"}) {
                int z = -8 - 6 * column++;
                command("fill -1 99 " + (z - 1) + " 1 99 " + (z + 1) + " minecraft:stone");
                command("replaceitem entity " + name + " slot.hotbar.0 minecraft:stone 64");
                place(context, .5, 100, z + .5, -90);
                context.waitFor(c -> c.player.onGround() && c.player.getInventory().getItem(0).getCount() == 64, 100);
                context.waitTicks(8);
                context.runOnClient(c -> {
                    MoveFix.discardOwnedState("scaffold");
                    c.player.getInventory().setSelectedSlot(0);
                    option("Mode", "Normal");
                    option("Rotations", rotations);
                    option("Tower", tower);
                    option("Item Switching", "Silent");
                    scaffold.enabled().set("On");
                });
                context.waitTicks(4);
                context.runOnClient(c -> {
                    c.options.keyJump.setDown(true);
                    c.options.keyUp.setDown(moving);
                });
                double low = 999;
                for (int i = 0; i < 60; i++) {
                    context.waitTicks(1);
                    low = Math.min(low, context.computeOnClient(c -> c.player.getY()));
                }
                double[] end = context.computeOnClient(c -> new double[]{c.player.getY() - 100, c.player.getX() - .5,
                        c.player.getInventory().getItem(0).getCount()});
                context.runOnClient(c -> {
                    c.options.keyJump.setDown(false);
                    c.options.keyUp.setDown(false);
                    scaffold.enabled().set("Off");
                });
                // The server corrects the stack, so this counts what it accepted.
                context.waitTicks(10);
                int placed = 64 - context.computeOnClient(c -> c.player.getInventory().getItem(0).getCount());
                String result = String.format(Locale.ROOT, "Probe %s tower %s %s %s: gained %.2f moved %.2f lowest %.2f placed %d",
                        protocol, rotations, tower, moving ? "moving" : "still", end[0], end[1], low - 100, placed);
                VibeFabric.LOGGER.info(result);
                if (!tower.equals("None")) check(end[0] > 3 && low > 99.5 && placed >= 3, result);
            }
    }

    private static void inventory(ClientGameTestContext context, String protocol) throws IOException {
        var manager = VibeFabric.MODULES.world.inventory;
        command("tp " + name + " 0.5 100 203.5 0 0");
        context.waitTicks(40);
        command("fill -3 99 200 3 99 206 minecraft:stone");
        command("tp " + name + " 0.5 100 203.5 0 0");
        context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getZ() - 203.5) < .1, 200);
        context.runOnClient(c -> {
            var layout = new InventorySlots<>(Type::repeatable);
            layout.set(0, Type.SWORD);
            layout.set(1, Type.BLOCK);
            layout.set(InventorySlots.OFFHAND, Type.SHIELD);
            layout.set(40, Type.FLOWER);
            VibeFabric.LOGGER.info("Probe layout {} drops {}", layout.assignments(), layout.getDropBinSize());
            VibeFabric.MODULES.inventoryEditor.save(layout);
            manager.imMode.set("OpenInv");
            manager.imStartDelay.set("0;0");
            manager.imDelay.set("50;50");
        });
        command("clear " + name);
        context.waitTicks(10);
        // A held stack with every slot taken, one of them by something that may be thrown away.
        for (int i = 0; i < 9; i++) command("replaceitem entity " + name + " slot.hotbar." + i + " minecraft:apple 64");
        for (int i = 0; i < 27; i++) command("replaceitem entity " + name + " slot.inventory." + i + " minecraft:apple 64");
        command("replaceitem entity " + name + " slot.inventory.4 minecraft:yellow_flower 5");
        command("replaceitem entity " + name + " slot.inventory.5 minecraft:diamond_sword 1");
        context.waitFor(c -> c.player.getInventory().getItem(14).is(Items.DIAMOND_SWORD), 100);
        context.waitTicks(10);
        context.runOnClient(c -> {
            c.gui.setScreen(new InventoryScreen(c.player));
            c.gameMode.handleContainerInput(c.player.inventoryMenu.containerId, 14, 0, ContainerInput.PICKUP, c.player);
        });
        context.waitTicks(5);
        command("replaceitem entity " + name + " slot.inventory.5 minecraft:apple 64");
        context.waitFor(c -> c.player.getInventory().getItem(14).is(Items.APPLE) && !c.player.inventoryMenu.getCarried().isEmpty(), 100);
        context.runOnClient(c -> manager.inventoryManager.enabled().set("On"));
        context.waitTicks(80);
        report(context, protocol, "held sword, full inventory", c -> c.player.inventoryMenu.getCarried().isEmpty()
                && c.player.getInventory().getItem(0).is(Items.DIAMOND_SWORD));

        if (!protocol.startsWith("1.8")) {
            context.runOnClient(c -> manager.inventoryManager.enabled().set("Off"));
            command("clear " + name);
            context.waitTicks(10);
            command("replaceitem entity " + name + " slot.inventory.5 minecraft:shield 1");
            command("replaceitem entity " + name + " slot.inventory.6 minecraft:diamond_sword 1");
            context.waitTicks(10);
            context.runOnClient(c -> manager.inventoryManager.enabled().set("On"));
            context.waitTicks(80);
            report(context, protocol, "shield to offhand, sword behind it", c -> c.player.getOffhandItem().is(Items.SHIELD)
                    && c.player.getInventory().getItem(0).is(Items.DIAMOND_SWORD));
        }
        context.runOnClient(c -> {
            manager.inventoryManager.enabled().set("Off");
            c.player.closeContainer();
        });
    }

    private static void report(ClientGameTestContext context, String protocol, String what,
                               java.util.function.Predicate<net.minecraft.client.Minecraft> expected) {
        context.runOnClient(c -> {
            String result = "Probe " + protocol + " inventory " + what + ": held " + c.player.inventoryMenu.getCarried()
                    + " slot 0 " + c.player.getInventory().getItem(0) + " offhand " + c.player.getOffhandItem();
            VibeFabric.LOGGER.info(result);
            check(expected.test(c), result);
        });
    }

    private static void command(String command) throws IOException {
        console.write(command);
        console.newLine();
        console.flush();
    }

    private static String read(Path log) {
        try { return Files.isRegularFile(log) ? Files.readString(log) : ""; }
        catch (IOException error) { throw new AssertionError(error); }
    }
}
