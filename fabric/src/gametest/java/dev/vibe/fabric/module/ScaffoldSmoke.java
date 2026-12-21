package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Walk a real ledge, first with no blocks and then using all three partial stacks. */
public final class ScaffoldSmoke {
    private ScaffoldSmoke() { }

    public static void verify(ClientGameTestContext context, TestSingleplayerContext session) {
        var server = session.getServer();
        var scaffold = VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold;
        String oldCorrection = VibeFabric.MODULES.correction.value();
        server.runCommand("gamemode survival @p");
        server.runCommand("clear @p");
        server.runCommand("fill 25 4 25 40 10 35 minecraft:air");
        server.runCommand("setblock 30 5 30 minecraft:stone");
        server.runCommand("tp @p 30.5 6 30.5 -90 0");
        server.runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
        server.runCommand("item replace entity @p hotbar.1 with minecraft:torch");
        server.runCommand("item replace entity @p inventory.0 with minecraft:stone 15");
        context.waitFor(c -> c.player.onGround() && c.player.getY() == 6 && c.player.getInventory().getItem(1).is(Items.TORCH), 150);
        try {
            context.runOnClient(c -> {
                VibeFabric.MODULES.correction.set("Silent");
                option("Keep Blocks", "3;3");
                option("Item Switching", "Basic");
                option("Start Options", "Faster Rotate");
                option("Render Count", "On");
                c.player.getInventory().setSelectedSlot(0);
                scaffold.enabled().set("On");
                c.options.keyUp.setDown(true);
            });
            for (int tick = 0; tick < 16; tick++) {
                context.waitTicks(1);
                context.runOnClient(c -> {
                    if (c.player.input.keyPresses.shift() || c.player.isCrouching())
                        throw new AssertionError("Safe Walk changed the player's crouch state");
                });
            }
            context.runOnClient(c -> {
                c.options.keyUp.setDown(false);
                var p = c.player;
                if (p.getY() != 6 || p.getX() < 30.9 || p.getX() > 31.31 || MoveFix.ownsRotation("scaffold"))
                    throw new AssertionError("Safe Walk did not hold the empty ledge " + p.position());
            });
            server.runCommand("item replace entity @p hotbar.2 with minecraft:stone 4");
            server.runCommand("item replace entity @p hotbar.3 with minecraft:stone 5");
            server.runCommand("item replace entity @p hotbar.4 with minecraft:stone 2");
            context.waitFor(c -> c.player.getInventory().getItem(4).is(Items.STONE), 100);
            context.waitTicks(8);
            context.runOnClient(c -> {
                if (c.player.getInventory().getItem(2).getCount() != 3 || c.player.getInventory().getSelectedSlot() != 3)
                    throw new AssertionError("Did not switch stacks at the reserve, position " + c.player.position()
                            + " view " + c.player.getYRot() + " angles " + MoveFix.angles(c.player)
                            + " stack " + c.player.getInventory().getItem(2) + " selected " + c.player.getInventory().getSelectedSlot()
                            + " block " + c.level.getBlockState(new BlockPos(31, 5, 30)));
                c.options.keyUp.setDown(true);
            });
            context.waitFor(c -> c.player.getX() > 40.1 || c.player.getY() < 5, 120);
            context.runOnClient(c -> c.options.keyUp.setDown(false));
            context.waitTicks(6);
            server.runOnServer(s -> {
                for (int x = 31; x <= 40; x++)
                    if (!s.overworld().getBlockState(new BlockPos(x, 5, 30)).is(Blocks.STONE))
                        throw new AssertionError("Missing server bridge block " + x);
            });
            context.runOnClient(c -> {
                if (!VibeFabric.MODULES.correction.value().equals("Silent") || c.player.getY() != 6)
                    throw new AssertionError("Changed global correction or bridge height");
                c.player.setXRot(60);
                c.player.setYRot(90);
            });
            context.takeScreenshot("scaffold-26-bridge");
            context.runOnClient(c -> scaffold.enabled().set("Off"));
            context.waitTicks(2);
            server.runCommand("fill 25 5 38 45 5 42 minecraft:stone");
            server.runCommand("tp @p 30.5 6 40.5 -90 0");
            server.runCommand("item replace entity @p hotbar.2 with minecraft:stone 64");
            context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getZ() - 40.5) < .02, 100);
            context.runOnClient(c -> {
                MoveFix.discardOwnedState("scaffold");
                option("Mode", "Telly");
                option("Item Switching", "Silent");
                option("Telly Ticks", "0;0");
                scaffold.enabled().set("On");
                c.options.keyUp.setDown(true);
            });
            context.waitFor(c -> c.player.getY() > 6.2, 20);
            for (int tick = 0; tick < 10; tick++) {
                context.runOnClient(c -> {
                    if (Math.abs(dev.vibe.combat.RotationMath.difference(MoveFix.angles(c.player).yaw(), c.player.getYRot())) > 1)
                        throw new AssertionError("Telly turned on a jump over solid ground");
                    if (c.player.getInventory().getItem(2).getCount() != 64)
                        throw new AssertionError("Telly placed on a solid runway");
                });
                context.waitTicks(1);
            }
            context.runOnClient(c -> {
                c.options.keyUp.setDown(false);
                scaffold.enabled().set("Off");
            });
            context.waitTicks(4);
            // Telly and the normal bridge rotation should both yield to vertical placement.
            int column = 50;
            for (String mode : new String[]{"Vanilla", "Timer", "Intave", "NCP"}) {
                int x = column++;
                server.runCommand("setblock " + x + " 5 40 minecraft:stone");
                server.runCommand("tp @p " + (x + .5) + " 6 40.5 0 0");
                context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getX() - x - .5) < .02, 100);
                int startTick = context.computeOnClient(c -> {
                    MoveFix.discardOwnedState("scaffold");
                    VibeFabric.MODULES.correction.set("Off");
                    c.player.getInventory().setSelectedSlot(0);
                    option("Mode", mode.equals("Timer") ? "Telly" : "Normal");
                    option("Rotations", "GodBridge");
                    option("Rotation Speed", "1;1");
                    option("Start Options", "");
                    option("Tower", mode);
                    scaffold.enabled().set("On");
                    c.options.keyJump.setDown(true);
                    return c.player.tickCount;
                });
                context.waitTicks(2);
                context.runOnClient(c -> c.player.setYRot(77));
                context.waitFor(c -> c.level.getBlockState(new BlockPos(x, 8, 40)).is(Blocks.STONE), 180);
                context.runOnClient(c -> {
                    int ticks = c.player.tickCount - startTick;
                    System.out.println("Scaffold " + mode + " placed three blocks in " + ticks + " ticks");
                    if (mode.equals("NCP") && ticks > 13) throw new AssertionError("Tower lost its upward cadence");
                    if (mode.equals("Timer") && VibeFabric.MODULES.world.effectiveTimerSpeed() != 1.25)
                        throw new AssertionError("Timer tower did not accelerate");
                    if (MoveFix.movementYaw(c.player, c.player.getYRot()) != c.player.getYRot())
                        throw new AssertionError("Tower overrode disabled movement correction");
                    c.options.keyJump.setDown(false);
                    scaffold.enabled().set("Off");
                });
                context.waitTicks(4);
                server.runOnServer(s -> {
                    for (int y = 6; y <= 8; y++)
                        if (!s.overworld().getBlockState(new BlockPos(x, y, 40)).is(Blocks.STONE))
                            throw new AssertionError(mode + " missing server tower block " + y);
                });
                context.runOnClient(c -> {
                    if (VibeFabric.MODULES.world.effectiveTimerSpeed() != 1)
                        throw new AssertionError("Tower left the timer active");
                });
            }
        } finally {
            context.runOnClient(c -> {
                c.options.keyUp.setDown(false);
                c.options.keyJump.setDown(false);
                scaffold.enabled().set("Off");
                VibeFabric.MODULES.correction.set(oldCorrection);
            });
        }
    }

    private static void option(String label, String value) {
        VibeFabric.MODULES.world.scaffoldAndBlockIn.scaffold.options().stream()
                .filter(o -> o.label().equals(label)).findFirst().orElseThrow().set(value);
    }
}
