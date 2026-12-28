package dev.vibe.fabric;

import dev.vibe.fabric.screen.GamertagSetup;
import dev.vibe.fabric.screen.VibeHome;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Starts the game tests. It names no extension class, so {@link ExtensionsSmoke} can run without them. */
public final class SmokeStart implements FabricClientGameTest {
    public static void disableDiscord() {
        VibeFabric.MODULES.all.stream().filter(module -> module.name().equals("Discord Rich Presence"))
                .findFirst().orElseThrow().enabled().set("Off");
    }

    @Override public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("vibe.extensionsSmoke")) {
            new FabricSmokeTest().runTest(context);
            return;
        }
        context.waitForScreen(GamertagSetup.class);
        press(context);
        context.waitForScreen(GamertagSetup.class);
        context.runOnClient(client -> client.gui.screen().children().stream().filter(EditBox.class::isInstance)
                .map(EditBox.class::cast).findFirst().orElseThrow().setValue("VibePreview"));
        press(context);
        context.waitForScreen(VibeHome.class);
        ExtensionsSmoke.verify(context);
    }

    private static void press(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var button = client.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                    .filter(item -> item.getMessage().getString().equals("Continue")).findFirst().orElseThrow();
            button.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0,
                    new MouseButtonInfo(1, 0)), false);
        });
        context.waitTicks(2);
    }
}
