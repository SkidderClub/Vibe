package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class LegacyVisualsSmoke {
    private LegacyVisualsSmoke() {}

    public static void verify(ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.setScreen(ToolScreen.profilesScreen(client.gui.screen())));
        context.waitForScreen(ConfigEditorScreen.class);
        context.runOnClient(client -> {
            Screen screen = client.gui.screen();
            var fields = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
            fields.getFirst().setValue("Legacy smoke");
            click(screen, "New");
            fields.get(1).setValue("Legacy smoke");
            click(screen, "Legacy smoke.json");
            click(screen, "Load");
            if (!"Legacy smoke".equals(VibeFabric.activeProfile())) throw new AssertionError("Profile load failed");
            if (VibeFabric.profileInfo("Legacy smoke").creator().isBlank()) throw new AssertionError("Missing profile metadata");
        });
        context.waitTicks(2);
        context.takeScreenshot("legacy-config-editor");
        context.runOnClient(client -> client.gui.screen().onClose());
        context.runOnClient(client -> click(client.gui.screen(), "Singleplayer"));
        context.waitForScreen(VibeWorlds.class);
        context.waitFor(client -> PracticeWorldSmoke.practiceEntry(client.gui.screen()) != null, 120);
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            var list = screen.children().stream().filter(WorldSelectionList.class::isInstance)
                    .map(WorldSelectionList.class::cast).findFirst().orElseThrow();
            list.updateFilter("no-match-xy");
            if (PracticeWorldSmoke.practiceEntry(screen) != null) throw new AssertionError("Practice world ignored the search");
            list.updateFilter("Grim");
            var entry = PracticeWorldSmoke.practiceEntry(screen);
            if (entry == null) throw new AssertionError("Practice world was not found");
            list.setSelected(entry);
            if (entry.getLevelSummary().canDelete()) throw new AssertionError("Practice world can be deleted");
        });
        context.takeScreenshot("legacy-practice-world-entry");
        context.runOnClient(client -> click(client.gui.screen(), "Play Selected World"));
        context.waitForScreen(PracticeScreen.class);
        context.runOnClient(client -> client.gui.screen().onClose());
        context.runOnClient(client -> client.gui.screen().onClose());

        var visual = VibeFabric.MODULES.visuals;
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            server.runCommand("difficulty peaceful");
            server.runCommand("gamemode creative @p");
            server.runCommand("fill -2 -47 -2 2 -47 2 minecraft:stone");
            server.runCommand("fill -15 -60 8 15 -47 8 minecraft:stone");
            server.runCommand("fill -8 -60 24 8 -40 24 minecraft:bricks");
            server.runCommand("tp @p 0.5 -46 0.5 0 20");
            context.waitTicks(30);
            context.runOnClient(client -> {
                var animation = visual.animation;
                animation.itemTypes.setValue(Set.of("Swords", "Food"));
                animation.itemStyles.get("Swords").setValue("Orbit");
                animation.itemStyles.get("Food").setValue("Reverse");
                if (!animation.styleFor(new ItemStack(Items.DIAMOND_SWORD)).equals("Orbit")
                        || !animation.styleFor(new ItemStack(Items.APPLE)).equals("Reverse")
                        || !animation.styleFor(new ItemStack(Items.BOW)).equals("Vanilla")) {
                    throw new AssertionError("Per-item animation mode selection failed");
                }
                visual.chunkDuration.set("2000");
                visual.chunkDistance.set("48");
                visual.chunkAnimation.enabled().set("On");
            });
            for (String mode : new String[]{"Rise", "Drop", "Slide", "Grow"}) {
                context.runOnClient(client -> {
                    visual.chunkMode.set(mode);
                    client.levelRenderer.invalidateCompiledGeometry(client.level, client.options,
                            client.gameRenderer.mainCamera(), client.getBlockColors());
                });
                context.waitTicks(5);
                var moving = context.takeScreenshot("chunk-motion-" + mode.toLowerCase(java.util.Locale.ROOT));
                context.waitTicks(42);
                var settled = context.takeScreenshot("chunk-settled-" + mode.toLowerCase(java.util.Locale.ROOT));
                assertTerrainMoved(moving, settled);
            }
            context.runOnClient(client -> {
                visual.chunkAnimation.enabled().set("Off");
                client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                var effects = visual.effects;
                effects.effects.setValue(Set.of("China Hat"));
                effects.hatGlow.setEnabled(true);
                effects.hatHeight.setValue(.65);
                effects.followHeadPitch.setEnabled(false);
                visual.cosmetics.enabled().set("On");
            });
            context.waitTicks(10);
            context.takeScreenshot("china-hat-full-glow");
        }
    }

    private static void assertTerrainMoved(java.nio.file.Path moving, java.nio.file.Path settled) {
        try {
            var before = javax.imageio.ImageIO.read(moving.toFile());
            var after = javax.imageio.ImageIO.read(settled.toFile());
            int changed = 0;
            for (int y = before.getHeight() / 4; y < before.getHeight() * 2 / 3; y++) {
                for (int x = before.getWidth() / 6; x < before.getWidth() * 5 / 6; x++) {
                    if (before.getRGB(x, y) != after.getRGB(x, y)) changed++;
                }
            }
            if (changed < before.getWidth() * before.getHeight() / 50) throw new AssertionError("Terrain animation did not change the scene: " + moving);
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private static void click(Screen screen, String label) {
        var button = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(widget -> widget.isVisible() && widget.getMessage().getString().equals(label)).findFirst().orElseThrow();
        if (!button.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false)) {
            throw new AssertionError("Could not activate " + label);
        }
    }
}
