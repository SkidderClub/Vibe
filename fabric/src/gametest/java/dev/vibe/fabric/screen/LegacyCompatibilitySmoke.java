package dev.vibe.fabric.screen;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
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
        boolean swordOnly = Boolean.getBoolean("vibe.legacySwordSmoke");
        boolean scaffoldOnly = Boolean.getBoolean("vibe.legacyScaffoldSmoke");
        if (!swordOnly && !scaffoldOnly) LegacyPortSmoke.menus(context);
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
            if (scaffoldOnly) {
                scaffold(context, console, log, name, x, z);
                stop(context, console, server);
                return;
            }
            float initialHealth = context.computeOnClient(client -> client.player.getHealth());
            context.waitTicks(60);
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
            command(console, "tp " + name + " " + center + " 0 0");
            context.waitFor(client -> Math.abs(client.player.getZ() - z - .5) < .02 && client.player.onGround(), 100);
            context.runOnClient(client -> client.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO));
            verifyTargetStrafe(context);
            LegacyPortSmoke.autoblock(context);
            LegacyPortSmoke.silentChest(context);
            if (swordOnly) {
                dev.vibe.fabric.module.LegacyMovementSmoke.rewoundSpeed(context);
                command(console, "tp " + name + " " + center + " 0 0");
                context.waitFor(client -> client.player.getY() == 100 && client.player.onGround()
                        && Math.abs(client.player.getZ() - z - .5) < .02, 100);
                dev.vibe.fabric.module.LegacyMovementSmoke.groundDamage(context);
                stop(context, console, server);
                return;
            }
            dev.vibe.fabric.module.LegacyMovementSmoke.directions(context);
            dev.vibe.fabric.module.LegacyMovementSmoke.chatter(context);
            command(console, "setblock " + x + " 100 " + (z + 1) + " minecraft:stone");
            command(console, "tp " + name + " " + (x + .5) + " 100 " + (z + .65) + " 0 0");
            context.waitFor(client -> client.player.onGround() && Math.abs(client.player.getZ() - z - .65) < .02
                    && client.level.getBlockState(new BlockPos(x, 100, z + 1)).is(Blocks.STONE), 100);
            dev.vibe.fabric.module.LegacyMovementSmoke.step(context);
            command(console, "setblock " + x + " 100 " + (z + 1) + " minecraft:air");
            command(console, "tp " + name + " " + center + " 0 0");
            command(console, "replaceitem entity " + name + " slot.hotbar.1 minecraft:ender_pearl 1");
            context.waitFor(client -> client.player.onGround() && client.player.getY() == 100
                    && client.player.getInventory().getItem(1).is(Items.ENDER_PEARL), 100);
            dev.vibe.fabric.module.LegacyMovementSmoke.pearlFlight(context);

            scaffold(context, console, log, name, x, z);
            stop(context, console, server);
        } finally {
            if (server.isAlive()) server.destroyForcibly();
        }
    }

    private static void option(String label, String value) {
        VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.options().stream()
                .filter(o -> o.label().equals(label)).findFirst().orElseThrow().set(value);
    }

    private static void scaffold(ClientGameTestContext context, BufferedWriter console, Path log, String name, int x, int z)
            throws IOException {
        var scaffold = VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold;
        command(console, "replaceitem entity " + name + " slot.hotbar.0 minecraft:diamond_sword 1");
        command(console, "replaceitem entity " + name + " slot.hotbar.1 minecraft:torch 1");
        command(console, "replaceitem entity " + name + " slot.hotbar.3 minecraft:stone 64");
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(0);
            VibeFabric.MODULES.correction.set("Off");
            option("Render Count", "On");
            option("Sprint", "Off");
        });
        context.waitFor(client -> client.player.getInventory().getItem(3).is(Items.STONE), 100);
        int rowIndex = 0;
        for (String mode : new String[]{"Normal", "GodBridge", "Sideways", "Telly"}) {
            boolean basic = mode.equals("GodBridge");
            int row = z + 6 * rowIndex++;
            command(console, "setblock " + (x + 4) + " 99 " + row + " minecraft:stone");
            command(console, "tp " + name + " " + (x + 4.5) + " 100 " + (row + .5) + " -90 0");
            context.waitFor(client -> Math.abs(client.player.getX() - x - 4.5) < .02
                    && Math.abs(client.player.getZ() - row - .5) < .02 && client.player.onGround(), 100);
            // Let the 1.8 server finish synchronizing the teleport before testing camera ownership.
            context.waitTicks(12);
            context.runOnClient(client -> {
                client.player.setYRot(-90);
                client.player.setXRot(10);
                client.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                option("Mode", mode.equals("Telly") ? "Telly" : "Normal");
                option("Rotations", basic ? "GodBridge" : "Normal");
                option("Sideways", mode.equals("Sideways") ? "On" : "Off");
                option("Rotation Mode", mode.equals("Sideways") ? "Acceleration" : "Normal");
                option("Sprint", mode.equals("Telly") ? "Always" : "Off");
                option("Item Switching", basic ? "Basic" : "Silent");
                option("Telly Ticks", "2;2");
                scaffold.enabled().set("On");
            });
            context.waitTicks(mode.equals("Sideways") ? 20 : 8);
            context.runOnClient(client -> {
                int slot = client.player.getInventory().getSelectedSlot();
                if (slot != (basic ? 3 : 0)) throw new AssertionError(mode + " visible slot " + slot);
                if (!MoveFix.ownsRotation("scaffold")) throw new AssertionError(mode + " did not pre-aim");
                if (Math.abs(client.player.getXRot() - 10) > .1) throw new AssertionError("Changed camera pitch to "
                        + client.player.getXRot() + ", yaw " + client.player.getYRot());
                float turn = Math.abs(dev.vibe.combat.RotationMath.difference(MoveFix.angles(client.player).yaw(), -90));
                if (Math.abs(turn - switch (mode) {
                    case "Telly" -> 0;
                    case "Normal" -> 180;
                    default -> 135;
                }) > 1) throw new AssertionError(mode + " pre-aim turned " + turn);
                client.options.keyUp.setDown(true);
            });
            context.waitFor(client -> client.player.getX() >= x + 7.1 || client.player.getY() < 99, 80);
            context.runOnClient(client -> {
                client.options.keyUp.setDown(false);
                if (client.player.getY() < 99) throw new AssertionError(mode + " fell off the bridge at " + client.player.position());
            });
            context.waitTicks(12);
            for (int i = 5; i <= 7; i++) verifyBlock(context, console, log, x + i, 99, row);
            context.runOnClient(client -> {
                client.player.setYRot(90);
                client.player.setXRot(57);
            });
            context.waitTicks(2);
            context.takeScreenshot("scaffold-" + mode);
            context.runOnClient(client -> scaffold.enabled().set("Off"));
            context.waitTicks(3);
            context.runOnClient(client -> {
                if (client.player.getInventory().getSelectedSlot() != 0 || MoveFix.ownsRotation("scaffold"))
                    throw new AssertionError("Scaffold did not release its slot and rotation");
            });
        }

        int towerColumn = x + 10;
        for (String mode : new String[]{"Vanilla", "Timer", "NCP", "Intave", "RewoundNovoline"}) {
            int column = towerColumn;
            towerColumn += 3;
            command(console, "setblock " + column + " 99 " + z + " minecraft:stone");
            command(console, "tp " + name + " " + (column + .5) + " 100 " + (z + .5) + " 0 0");
            command(console, "replaceitem entity " + name + " slot.hotbar.3 minecraft:stone 64");
            context.waitFor(client -> Math.abs(client.player.getX() - column - .5) < .02
                    && client.player.getY() == 100 && client.player.onGround(), 150);
            context.waitTicks(10);
            context.runOnClient(client -> {
                MoveFix.discardOwnedState("scaffold");
                option("Mode", mode.equals("Timer") ? "Telly" : "Normal");
                option("Rotations", "GodBridge");
                option("Tower", mode);
                option("Item Switching", mode.equals("Timer") ? "Basic" : "Silent");
                scaffold.enabled().set("On");
                client.options.keyJump.setDown(true);
            });
            for (int y = 100; y <= 102; y++) verifyBlock(context, console, log, column, y, z);
            context.runOnClient(client -> {
                client.options.keyJump.setDown(false);
                scaffold.enabled().set("Off");
            });
            context.waitTicks(4);
            context.runOnClient(client -> {
                if (VibeFabric.MODULES.world.effectiveTimerSpeed() != 1)
                    throw new AssertionError(mode + " did not restore timer");
            });
            context.takeScreenshot("tower-" + mode);
        }
    }

    private static void verifyTargetStrafe(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var movement = VibeFabric.MODULES.movement;
            var strafe = movement.targetStrafe;
            var player = client.player;
            var center = player.position();
            var dummy = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "TargetStrafeTest"));
            dummy.setId(264001);
            dummy.setPos(center.add(-2.5, 0, 0));
            client.level.addEntity(dummy);
            try {
                movement.speed.mode.set("Legit");
                movement.speed.module.enabled().set("On");
                strafe.targetMode.set("Nearest Target");
                strafe.onlySpeed.set("On");
                strafe.module.enabled().set("On");
                strafe.input(player, true);
                if (strafe.speedDirection() == null || !MoveFix.hasForcedMovement()) {
                    throw new AssertionError("TargetStrafe did not supply steering to Speed on solid ground");
                }

                player.setPos(center.add(0, 3, 0));
                dummy.setPos(player.position().add(-2.5, 0, 0));
                strafe.input(player, true);
                if (strafe.speedDirection() != null || MoveFix.hasForcedMovement()) {
                    throw new AssertionError("TargetStrafe supplied steering to Speed without ground support");
                }
            } finally {
                strafe.release();
                strafe.module.enabled().set("Off");
                strafe.onlySpeed.set("Off");
                strafe.targetMode.set("Combat Target");
                movement.speed.module.enabled().set("Off");
                player.setPos(center);
                client.level.removeEntity(dummy.getId(), Entity.RemovalReason.DISCARDED);
            }
        });
    }

    private static void stop(ClientGameTestContext context, BufferedWriter console, Process server)
            throws IOException, InterruptedException {
        context.runOnClient(client -> client.disconnect(new VibeHome(), false));
        command(console, "stop");
        if (!server.waitFor(10, TimeUnit.SECONDS)) throw new AssertionError("Vanilla test server did not stop");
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
