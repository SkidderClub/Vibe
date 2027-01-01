package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** The flames on a burning player's screen sink with the Height slider. */
public final class LowFireSmoke {
    private LowFireSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var visuals = VibeFabric.MODULES.visuals;
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null && c.player.onGround(), 300);
            context.runOnClient(c -> {
                c.gui.hud.toggle();
                c.player.setXRot(-90);
            });
            context.waitTicks(20);
            int none = flames(context, "low-fire-not-burning");
            session.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().setRemainingFireTicks(20000));
            context.waitFor(c -> c.player.isOnFire(), 100);
            int vanilla = flames(context, "low-fire-off");
            context.runOnClient(c -> visuals.lowFire.enabled().set("On"));
            int half = flames(context, "low-fire-50");
            context.runOnClient(c -> visuals.fireHeight.set("100"));
            int full = flames(context, "low-fire-100");
            context.runOnClient(c -> visuals.fireHeight.set("1"));
            int lowest = flames(context, "low-fire-1");
            context.runOnClient(c -> visuals.fireHeight.set("0"));
            int hidden = flames(context, "low-fire-0");
            String rows = none + " none, " + vanilla + " off, " + half + " at 50, " + full + " at 100, " + lowest + " at 1, " + hidden + " at 0";
            System.out.println("Low Fire flame rows: " + rows);
            if (none != 0 || hidden != 0 || half == 0 || half > vanilla * .8 || Math.abs(full - vanilla) > vanilla * .25 || lowest > half * .6)
                throw new AssertionError("Flame rows: " + rows);
            context.runOnClient(c -> {
                visuals.lowFire.enabled().set("Off");
                visuals.fireHeight.set("50");
                c.gui.hud.toggle();
            });
        }
    }

    /** The flames flicker, so this takes the tallest of several pictures. */
    private static int flames(ClientGameTestContext context, String name) {
        int most = 0;
        for (int shot = 0; shot < 5; shot++) most = Math.max(most, rows(context, name + "-" + shot));
        return most;
    }

    /** Rows of the picture in which at least a fiftieth of the pixels are flame coloured. */
    private static int rows(ClientGameTestContext context, String name) {
        context.waitTicks(5);
        Path file = context.takeScreenshot(name);
        try {
            var image = ImageIO.read(file.toFile());
            int rows = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                int warm = 0;
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgb = image.getRGB(x, y);
                    if ((rgb >> 16 & 255) > (rgb & 255) + 40) warm++;
                }
                if (warm * 50 >= image.getWidth()) rows++;
            }
            return rows;
        } catch (IOException error) {
            throw new AssertionError(error);
        }
    }
}
