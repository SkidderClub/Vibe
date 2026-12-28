package dev.vibe.fabric.screen;

import com.j0ker2j0ker.swd.client.download.SaveManager;
import com.j0ker2j0ker.swd.client.screen.SwdConfigScreen;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Joins a local server, saves its world from the Esc menu and stops again. */
public final class WorldDownloadSmoke {
    private WorldDownloadSmoke() { }

    public static void verify(ClientGameTestContext context) throws java.io.IOException {
        try (var world = context.worldBuilder().create()) {
            context.runOnClient(client -> {
                client.gui.setScreen(new PauseScreen(true));
                if (find(client.gui.screen(), "Download world") != null) throw new AssertionError("Single-player worlds need no download");
                client.gui.setScreen(null);
            });
        }
        // The local test server starts only with an accepted EULA, like the other server tests.
        java.nio.file.Files.writeString(java.nio.file.Path.of("eula.txt"), "eula=true\n");
        try (var server = context.worldBuilder().createServer(); var connection = server.connect()) {
            connection.waitForChunksDownload();
            context.runOnClient(client -> client.gui.setScreen(new PauseScreen(true)));
            context.waitTicks(4);
            context.takeScreenshot("vibe-world-download");
            int scale = context.computeOnClient(client -> client.options.guiScale().get());
            context.runOnClient(client -> client.options.guiScale().set(1));
            context.waitTicks(4);
            context.takeScreenshot("vibe-world-download-wide");
            context.runOnClient(client -> client.options.guiScale().set(scale));
            context.runOnClient(client -> {
                var screen = client.gui.screen();
                for (var child : screen.children())
                    if (child instanceof SpriteIconButton icon && icon.isVisible() && icon.getMessage().getString().isEmpty())
                        throw new AssertionError("The mod's own icons are still visible");
                click(find(screen, "Download settings"));
                if (!(client.gui.screen() instanceof SwdConfigScreen)) throw new AssertionError("Download settings did not open");
                client.gui.screen().onClose();
                client.gui.setScreen(new PauseScreen(true));
                click(find(client.gui.screen(), "Download world"));
                if (!SaveManager.isSaving) throw new AssertionError("Download did not start");
            });
            context.waitTicks(40);
            context.takeScreenshot("vibe-world-download-running");
            context.runOnClient(client -> {
                client.gui.setScreen(new PauseScreen(true));
                click(find(client.gui.screen(), "Stop download"));
                if (SaveManager.isSaving) throw new AssertionError("Download did not stop");
                if (find(client.gui.screen(), "Download world") == null) throw new AssertionError("The button kept its old label");
            });
            context.waitTicks(40);
            context.runOnClient(client -> {
                try (var saves = java.nio.file.Files.walk(client.getLevelSource().getBaseDir())) {
                    if (saves.noneMatch(path -> path.toString().endsWith(".mca"))) throw new AssertionError("No chunks were saved");
                } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
                client.gui.setScreen(null);
            });
        }
    }

    private static AbstractWidget find(Screen screen, String label) {
        return screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(widget -> widget.isVisible() && label.equals(widget.getMessage().getString())).findFirst().orElse(null);
    }

    private static void click(AbstractWidget widget) {
        if (widget == null || !widget.mouseClicked(new MouseButtonEvent(widget.getX() + widget.getWidth() / 2.0,
                widget.getY() + widget.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false))
            throw new AssertionError("Button missing or not clickable");
    }
}
