package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.level.GameType;

/** QOL's Border marks where the player reached the world border and climbs until the server corrects them. */
public final class BorderSmoke {
    private BorderSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var client = VibeFabric.MODULES.client;
        var border = client.border;
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            session.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                var world = player.level().getWorldBorder();
                world.setCenter(player.getX(), player.getZ());
                world.setSize(10);
            });
            context.waitFor(c -> c.level.getWorldBorder().getSize() == 10, 100);
            context.runOnClient(c -> {
                client.qol.enabled().set("On");
                client.qolFeatures.toggle(BorderClimb.FEATURE);
                SettingKeys.set(new SettingKeys.Target(border.hotkey, null), InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_J));
                c.player.setYRot(0);
                c.player.setXRot(35);
            });
            press(context);
            check(!border.climbing() && border.entry() == null, "The key did something away from the border");

            context.getInput().holdKey(options -> options.keyUp);
            context.waitFor(c -> border.entry() != null, 100);
            context.waitTicks(10);
            context.getInput().releaseKey(options -> options.keyUp);
            context.waitTicks(5);
            double ground = y(context);
            var marked = border.entry();
            check(!border.climbing(), "It climbed without the key");
            context.takeScreenshot("border-highlight");

            press(context);
            context.waitTicks(20);
            check(border.climbing() && y(context) > ground + 5, "It didn't climb, height " + (y(context) - ground));
            check(marked.equals(border.entry()), "The mark moved while climbing");
            context.runOnClient(c -> c.player.setXRot(90));
            context.waitTicks(3);
            context.takeScreenshot("border-climb");

            session.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.connection.teleport(player.getX(), ground, player.getZ(), player.getYRot(), player.getXRot());
            });
            context.waitFor(c -> !border.climbing(), 100);
            context.waitTicks(20);
            check(Math.abs(y(context) - ground) < .1, "It kept climbing after the correction");

            press(context);
            context.waitTicks(5);
            check(border.climbing(), "It didn't climb again");
            press(context);
            check(!border.climbing(), "The second press didn't stop it");

            context.runOnClient(c -> client.qolFeatures.toggle(BorderClimb.FEATURE));
            context.waitTicks(2);
            check(border.entry() == null && !border.hotkey.visible() && !border.color.visible(), "The mark or its settings stayed");
            context.runOnClient(c -> {
                client.qol.enabled().set("Off");
                SettingKeys.set(new SettingKeys.Target(border.hotkey, null), InputConstants.UNKNOWN);
            });
        }
    }

    private static void press(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_J);
        context.waitTicks(2);
    }

    private static double y(ClientGameTestContext context) { return context.computeOnClient(c -> c.player.getY()); }

    private static void check(boolean passed, String message) { if (!passed) throw new AssertionError(message); }
}
