package dev.vibe.fabric;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.ClickGui;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Uses every extension without touching its classes, so it also runs with {@code -PisolatedExtensions}, where they come
 * from their JARs alone as they do for players. With {@code -PwithoutExtensions} Vibe has to work without them.
 */
final class ExtensionsSmoke {
    private static final List<String> THEMES = List.of("Futuristic", "NeverLose", "Xanax", "PacketV3", "SuizideX", "Wurst", "Diablo", "Fan", "Codex");
    private static final List<String> SCREENS = List.of("Slots", "GTA7", "GTA8", "Battlefront 3", "Cosmetics Editor");

    private ExtensionsSmoke() { }

    static void verify(ClientGameTestContext context) {
        boolean present = !System.getProperty("vibe.bundledExtensions", "").isEmpty();
        var modules = VibeFabric.MODULES;
        context.runOnClient(client -> {
            var extensions = VibeFabric.EXTENSIONS;
            VibeFabric.LOGGER.info("Extensions: {}", extensions.getStatus());
            if (extensions.getLoaded().size() != (present ? 10 : 0)) throw new AssertionError("Loaded " + extensions.getStatus());
            for (String theme : THEMES)
                if (modules.theme.choices().contains(theme) != present) throw new AssertionError("ClickGUI theme " + theme);
            for (String name : SCREENS)
                if (modules.all.stream().anyMatch(module -> module.name().equals(name)) != present) throw new AssertionError("Module " + name);
            for (String file : List.of("battlefront/command-icons.svg", "diablo/guiicons.ttf"))
                if (client.getResourceManager().getResource(Identifier.fromNamespaceAndPath("vibe", file)).isPresent() != present)
                    throw new AssertionError("Extension file " + file);
        });
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            world.getServer().runCommand("time set day");
            for (String theme : present ? THEMES : modules.theme.choices()) {
                context.runOnClient(client -> {
                    modules.theme.set(theme);
                    client.gui.setScreen(new ClickGui(null));
                });
                context.waitTicks(6);
                context.takeScreenshot("extensions-theme-" + theme.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
                context.runOnClient(client -> {
                    if (!(client.gui.screen() instanceof ClickGui)) throw new AssertionError(theme + " closed the ClickGUI");
                    client.gui.setScreen(null);
                });
            }
            if (!present) return;
            models(context);
            for (String name : SCREENS) {
                context.runOnClient(client -> {
                    // The Cosmetics Editor opens when its module is switched on.
                    if (name.equals("Cosmetics Editor")) module(name).enabled().set("On");
                    else VibeFabric.openModuleScreen(module(name), null);
                });
                context.waitTicks(name.equals("GTA8") ? 55 : 12);
                context.takeScreenshot("extensions-" + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
                context.runOnClient(client -> {
                    if (client.gui.screen() == null) throw new AssertionError(name + " did not open");
                    client.gui.setScreen(null);
                });
            }
        }
    }

    /** An OBJ file in the player's folder replaces the held sword. */
    private static void models(ClientGameTestContext context) {
        // The folder of Vibe Legacy, which players already have.
        var folder = FabricLoader.getInstance().getGameDir().resolve("vibe/models/swords");
        var players = FabricLoader.getInstance().getGameDir().resolve("vibe/models/players");
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve("Preview.obj"), box(.3, 2, .12));
            Files.createDirectories(players);
            Files.writeString(players.resolve("Preview.obj"), box(1, 2, .5));
        } catch (IOException error) { throw new UncheckedIOException(error); }
        context.runOnClient(client -> client.getSingleplayerServer().getPlayerList().getPlayers().getFirst()
                .getInventory().setItem(client.player.getInventory().getSelectedSlot(), new ItemStack(Items.DIAMOND_SWORD)));
        context.waitTicks(20);
        context.takeScreenshot("extensions-model-off");
        context.runOnClient(client -> module("Custom Model Renderer").enabled().set("On"));
        context.waitFor(client -> option("Sword Model").choices().contains("Preview"), 200);
        context.runOnClient(client -> {
            option("Sword Model").set("Preview");
            option("Character Model").set("Preview");
        });
        context.waitTicks(40);
        context.takeScreenshot("extensions-model-on");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(20);
        context.takeScreenshot("extensions-model-third-person");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    private static String box(double width, double height, double depth) {
        var text = new StringBuilder();
        for (int i = 0; i < 8; i++)
            text.append("v ").append((i & 1) * width).append(' ').append((i >> 1 & 1) * height).append(' ').append((i >> 2) * depth).append('\n');
        return text + "f 1 3 4 2\nf 5 6 8 7\nf 1 2 6 5\nf 3 7 8 4\nf 1 5 7 3\nf 2 4 8 6\n";
    }

    private static Modules.Option option(String label) {
        return module("Custom Model Renderer").options().stream().filter(option -> option.label().equals(label)).findFirst().orElseThrow();
    }

    private static Modules.Module module(String name) {
        return VibeFabric.MODULES.all.stream().filter(module -> module.name().equals(name)).findFirst().orElseThrow();
    }
}
