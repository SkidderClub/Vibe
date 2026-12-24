package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.rotation.MoveFix;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.server.packs.resources.ReloadInstance;

public final class StartupAndScreensSmoke {
    private StartupAndScreensSmoke() { }

    /** A resource reload whose progress the test controls. */
    private static final class Loading implements ReloadInstance {
        volatile float progress;
        final CompletableFuture<Object> done = new CompletableFuture<>();
        @Override public CompletableFuture<?> done() { return done; }
        @Override public float getActualProgress() { return progress; }
    }

    public static void verify(ClientGameTestContext context) {
        loading(context);
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            server.runCommand("gamemode survival @p");
            calculator(context);
            rotations(context);
            dialog(context, server);
            chestAura(context, server);
        }
    }

    private static void loading(ClientGameTestContext context) {
        context.runOnClient(c -> {
            expect(StartupScreen.available(), "The loading screen failed while the game started");
            expect(StartupScreen.frames() > 0, "The loading screen was never drawn while the game started");
            VibeFabric.LOGGER.info("Loading screen frames during start: {}", StartupScreen.frames());
        });
        for (int[] size : new int[][] {{1600, 960}, {854, 480}, {420, 300}}) {
            var loading = new Loading();
            context.runOnClient(c -> {
                c.getWindow().setWindowed(size[0], size[1]);
                c.gui.setOverlay(new LoadingOverlay(c, loading, error -> { }, false));
            });
            for (float progress : size[0] == 1600 ? new float[] {.08f, .45f, .93f} : new float[] {.6f}) {
                loading.progress = progress;
                context.waitTicks(60);
                context.takeScreenshot("startup-" + size[0] + "-" + Math.round(progress * 100));
            }
            loading.done.complete(null);
            context.waitTicks(32);
            if (size[0] == 1600) context.takeScreenshot("startup-reveal");
            context.waitFor(c -> c.gui.overlay() == null, 100);
        }
        context.runOnClient(c -> {
            expect(StartupScreen.available(), "The loading screen failed");
            c.getWindow().setWindowed(1600, 960);
        });
        context.waitFor(c -> c.getWindow().getWidth() >= 1500, 100);
        context.runOnClient(c -> c.gui.setScreen(new VibeHome()));
        context.waitTicks(20);
        context.takeScreenshot("home-ghost-logo");
    }

    private static void calculator(ClientGameTestContext context) {
        context.runOnClient(c -> {
            var hud = new Properties();
            hud.setProperty("hud.custom_guis.shown", "On");
            hud.setProperty("hud.custom_guis.theme", "Lavalamp");
            VibeFabric.HUD.load(hud);
            c.gui.setScreen(new InventoryScreen(c.player));
        });
        context.waitTicks(5);
        context.runOnClient(c -> {
            var calc = calc(c);
            if (calc.getHeight() < 166) calc.mouseClicked(mouse(calc.getX() + 8, calc.getY() + 7), false);
        });
        context.waitTicks(3);
        for (String mode : new String[] {"Standard", "Scientific", "Programmer", "Convert", "Date"}) {
            context.runOnClient(c -> {
                var calc = calc(c);
                try {
                    var change = CalcPanel.class.getDeclaredMethod("mode", Class.forName(CalcPanel.class.getName() + "$Mode"));
                    change.setAccessible(true);
                    for (Object value : change.getParameterTypes()[0].getEnumConstants()) if (value.toString().equals(mode)) change.invoke(calc, value);
                    var field = CalcPanel.class.getDeclaredField("input");
                    field.setAccessible(true);
                    if (!mode.equals("Date")) ((EditBox)field.get(calc)).setValue(mode.equals("Convert") ? "12.5" : "1234*56+7");
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                calc.setFocused(true);
                c.gui.screen().setFocused(calc);
                calc.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
            });
            context.waitTicks(4);
            context.takeScreenshot("calculator-" + mode.toLowerCase());
        }
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(5);
    }

    /** Neither the silent rotation nor the camera may turn when a screen opens. */
    private static void rotations(ClientGameTestContext context) {
        float[] before = context.computeOnClient(c -> {
            VibeFabric.MODULES.smoothReturn.set("Off");
            c.player.setYRot(20);
            c.player.setXRot(5);
            return new float[] {20, 5};
        });
        context.waitTicks(3);
        context.runOnClient(c -> {
            expect(MoveFix.request(c.player, "screen-test", 20, 110, 40), "Rotation was refused");
            c.gui.setScreen(new InventoryScreen(c.player));
        });
        context.waitTicks(15);
        context.runOnClient(c -> {
            var held = MoveFix.angles(c.player);
            expect(Math.abs(held.yaw() - 110) < .01 && Math.abs(held.pitch() - 40) < .01, "The inventory reset the rotation to " + held);
            expect(c.player.getYRot() == before[0] && c.player.getXRot() == before[1], "The inventory moved the camera");
            c.gui.setScreen(null);
        });
        context.waitTicks(3);
        context.runOnClient(c -> {
            expect(MoveFix.angles(c.player).yaw() == before[0], "The rotation stayed after closing the inventory");
            VibeFabric.MODULES.visuals.freeLookHold.set("Off");
            VibeFabric.MODULES.visuals.freeLook.enabled().set("On");
        });
        context.waitTicks(3);
        context.runOnClient(c -> expect(VibeFabric.CAMERA.turn(400, 60), "Free Look did not start"));
        context.waitTicks(3);
        float view = context.computeOnClient(c -> c.gameRenderer.mainCamera().yRot());
        expect(Math.abs(view - before[0]) > 30, "Free Look did not turn the view");
        context.runOnClient(c -> c.gui.setScreen(new InventoryScreen(c.player)));
        context.waitTicks(10);
        context.runOnClient(c -> {
            expect(Math.abs(c.gameRenderer.mainCamera().yRot() - view) < .01, "The inventory reset the Free Look view");
            c.gui.setScreen(null);
        });
        context.waitTicks(5);
        context.runOnClient(c -> {
            expect(Math.abs(c.gameRenderer.mainCamera().yRot() - view) < .01, "Closing the inventory reset the Free Look view");
            VibeFabric.MODULES.visuals.freeLook.enabled().set("Off");
        });
        context.waitTicks(3);
    }

    private static void dialog(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("dialog show @p {type:\"minecraft:multi_action\",title:{text:\"Server Menu\",color:\"gold\"},"
                + "body:[{type:\"minecraft:plain_message\",contents:\"Pick a game mode\"},{type:\"minecraft:item\",item:{id:\"minecraft:diamond_sword\"}}],"
                + "inputs:[{type:\"minecraft:text\",key:\"name\",label:\"Name\"}],"
                + "actions:[{label:\"Survival\"},{label:\"Creative\",action:{type:\"minecraft:run_command\",command:\"/say hi\"}}]}");
        context.waitFor(c -> c.gui.screen() instanceof DialogScreen<?>, 60);
        context.waitTicks(3);
        String copied = context.computeOnClient(c -> {
            c.keyboardHandler.setClipboard("");
            var button = c.gui.screen().children().stream().filter(Glass.Control.class::isInstance).map(Glass.Control.class::cast).findFirst().orElseThrow();
            c.gui.screen().mouseClicked(mouse(button.getX() + 10, button.getY() + 10), false);
            c.gui.screen().mouseReleased(mouse(button.getX() + 10, button.getY() + 10));
            expect(button.getMessage().getString().equals("Copied"), "The button says " + button.getMessage().getString());
            return c.keyboardHandler.getClipboard();
        });
        VibeFabric.LOGGER.info("Copied screen: {}", copied);
        expect(copied.contains("Server Menu") && copied.contains("diamond_sword") && copied.contains("/say hi"), "Incomplete copy: " + copied);
        context.waitTicks(3);
        context.takeScreenshot("dialog-copy");
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(3);
        // What was copied opens the same screen again.
        server.runCommand("dialog show @p " + copied);
        context.waitFor(c -> c.gui.screen() instanceof DialogScreen<?>, 60);
        context.runOnClient(c -> {
            expect(c.gui.screen().getTitle().getString().equals("Server Menu"), "The copied screen differs");
            c.gui.setScreen(null);
        });
        context.waitTicks(3);
    }

    private static void chestAura(ClientGameTestContext context, TestServerContext server) {
        var inventory = VibeFabric.MODULES.world.inventory;
        server.runCommand("tp @p 0.5 -60 0.5 0 0");
        server.runCommand("setblock 0 -60 -3 minecraft:chest[facing=south]{Items:[{Slot:4b,id:\"minecraft:diamond\",count:3}]}");
        server.runCommand("setblock 3 -60 0 minecraft:chest[facing=west,type=right]{Items:[{Slot:1b,id:\"minecraft:golden_apple\",count:2}]}");
        server.runCommand("setblock 3 -60 1 minecraft:chest[facing=west,type=left]");
        // A solid block keeps this lid shut.
        server.runCommand("setblock -3 -60 0 minecraft:chest[facing=east]{Items:[{Slot:0b,id:\"minecraft:emerald\",count:1}]}");
        server.runCommand("setblock -3 -59 0 minecraft:stone");
        context.waitTicks(10);
        context.runOnClient(c -> {
            var half = c.level.getBlockState(new net.minecraft.core.BlockPos(3, -60, 0));
            expect(net.minecraft.world.level.block.ChestBlock.getConnectedBlockPos(new net.minecraft.core.BlockPos(3, -60, 0), half)
                    .equals(new net.minecraft.core.BlockPos(3, -60, 1)), "The test's double chest is not connected");
        });
        int[] opened = {0};
        context.runOnClient(c -> {
            inventory.csSilent.set("Off");
            inventory.csSmart.set("Off");
            inventory.chestAura.enabled.set("On");
            inventory.chestStealer.enabled().set("On");
        });
        boolean[] open = {false};
        for (int tick = 0; tick < 240; tick++) {
            context.waitTicks(1);
            context.runOnClient(c -> {
                boolean now = c.gui.screen() instanceof ContainerScreen;
                if (now && !open[0]) opened[0]++;
                open[0] = now;
                expect(c.player.getYRot() == 0 && c.player.getXRot() == 0, "Chest Aura moved the camera");
            });
        }
        context.runOnClient(c -> {
            var items = c.player.getInventory();
            expect(opened[0] == 2, "Chest Aura opened " + opened[0] + " chests instead of 2");
            expect(items.countItem(net.minecraft.world.item.Items.DIAMOND) == 3, "The chest behind the player was not looted");
            expect(items.countItem(net.minecraft.world.item.Items.GOLDEN_APPLE) == 2, "The double chest was not looted");
            expect(items.countItem(net.minecraft.world.item.Items.EMERALD) == 0, "A blocked chest was looted");
            inventory.chestStealer.enabled().set("Off");
            inventory.chestAura.enabled.set("Off");
        });
    }

    private static CalcPanel calc(Minecraft client) {
        return client.gui.screen().children().stream().filter(CalcPanel.class::isInstance).map(CalcPanel.class::cast).findFirst().orElseThrow();
    }

    private static MouseButtonEvent mouse(double x, double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private static void expect(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
