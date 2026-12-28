package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.arcade.ArcadeScreen;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.game.battlefront.Battlefront3Gui;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Opens every Battlefront 3 page twice, so that text is also checked after the game was closed once. */
public final class BattlefrontSmoke {
    private BattlefrontSmoke() { }

    public static void verify(ClientGameTestContext context) {
        String[] pages = {"operations", "army", "armory", "record", "manual"};
        open(context);
        context.takeScreenshot("battlefront-small");
        context.runOnClient(c -> c.gui.setScreen(null));
        context.runOnClient(c -> c.getWindow().setWindowed(1600, 900));
        context.waitFor(c -> c.getWindow().getWidth() >= 1500, 100);
        open(context);
        for (int i = 0; i < pages.length; i++) {
            click(context, 90, 138 + i * 52);
            var shot = context.takeScreenshot("battlefront-" + pages[i]);
            if (i == 0) solidText(shot);
        }
        click(context, 90, 138 + 52);
        for (int i = 1; i < 4; i++) {
            click(context, 290 + i * 181, 156);
            context.takeScreenshot("battlefront-army-" + i);
        }
        click(context, 90, 138 + 104);
        for (int i = 1; i < 3; i++) {
            click(context, 320 + i * 243, 156);
            context.takeScreenshot("battlefront-armory-" + i);
        }
        click(context, 90, 138);
        click(context, 800, 466);
        context.runOnClient(c -> {
            if (!((Battlefront3Gui) ((ArcadeScreen) c.gui.screen()).game()).deployed()) throw new AssertionError("Battlefront did not deploy");
        });
        context.waitTicks(30);
        context.takeScreenshot("battlefront-battle");
        key(context, InputConstants.KEY_ESCAPE);
        context.takeScreenshot("battlefront-pause");
        key(context, InputConstants.KEY_ESCAPE);
        key(context, InputConstants.KEY_F1);
        context.takeScreenshot("battlefront-help");
        key(context, InputConstants.KEY_M);
        context.takeScreenshot("battlefront-atlas");
        context.runOnClient(c -> c.gui.setScreen(null));
        for (var game : java.util.List.of("gta7", "gta8")) {
            context.runOnClient(c -> VibeFabric.openModuleScreen(module(game), null));
            context.waitTicks(55);
            context.takeScreenshot("battlefront-shared-" + game);
            context.runOnClient(c -> c.gui.setScreen(null));
        }
    }

    /** The deploy button must keep its own colour right next to its label. */
    private static void solidText(java.nio.file.Path file) {
        try {
            var image = javax.imageio.ImageIO.read(file.toFile());
            double scale = Math.min(image.getWidth() / 960d, image.getHeight() / 540d);
            java.util.function.IntBinaryOperator at = (x, y) -> image.getRGB((int) (image.getWidth() / 2d + (x - 480) * scale),
                    (int) (image.getHeight() / 2d + (y - 270) * scale)) & 0xffffff;
            int plain = at.applyAsInt(850, 480), label = at.applyAsInt(798, 461);
            if (plain != label) throw new AssertionError("Text background is not solid: " + Integer.toHexString(label) + " on " + Integer.toHexString(plain));
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void open(ClientGameTestContext context) {
        context.runOnClient(c -> VibeFabric.openModuleScreen(module("battlefront_3"), null));
        context.waitTicks(6);
        context.runOnClient(c -> {
            if (!(c.gui.screen() instanceof ArcadeScreen s) || !s.ready()) throw new AssertionError("Battlefront 3 failed to render");
            c.gui.toastManager().clear();
        });
    }

    public static Module module(String key) {
        return VibeFabric.MODULES.all.stream().filter(module -> module.key().equals(key)).findFirst().orElseThrow(() -> new AssertionError("Missing " + key));
    }

    private static void key(ClientGameTestContext context, int key) {
        context.runOnClient(c -> c.gui.screen().keyPressed(new KeyEvent(key, key, 0, false)));
        context.waitTicks(4);
    }

    private static void click(ClientGameTestContext context, float x, float y) {
        context.runOnClient(c -> {
            var screen = c.gui.screen();
            float scale = Math.min(screen.width / 960f, screen.height / 540f);
            screen.mouseClicked(new MouseButtonEvent(screen.width * .5f + (x - 480) * scale,
                    screen.height * .5f + (y - 270) * scale, new MouseButtonInfo(1, 0)), false);
        });
        context.waitTicks(4);
    }
}
