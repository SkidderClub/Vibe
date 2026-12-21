package dev.vibe.fabric.screen;

import java.io.IOException;
import java.nio.file.Files;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;

public final class PracticeWorldSmoke {
    private PracticeWorldSmoke() { }

    public static void verify(ClientGameTestContext context) {
        context.runOnClient(client -> click(client.gui.screen(), "Singleplayer"));
        context.waitForScreen(VibeWorlds.class);
        context.waitFor(client -> practiceEntry(client.gui.screen()) != null, 120);
        context.takeScreenshot("vibe-practice-entry");
        context.runOnClient(client -> {
            practiceEntry(client.gui.screen()).joinWorld();
            if (!(client.gui.screen() instanceof PracticeScreen)) throw new AssertionError("Practice screen did not open");
            click(client.gui.screen(), "Accept EULA and start");
        });
        context.waitFor(client -> client.player != null && client.level != null && client.getCurrentServer() != null, 4200);
        context.waitFor(client -> client.gui.screen() == null
                && client.player.getY() < 66 && client.level.getBlockState(new BlockPos(0, 64, 0)).is(Blocks.SEA_LANTERN), 200);
        context.waitTicks(20);
        context.takeScreenshot("vibe-practice-hub");

        context.runOnClient(client -> client.getConnection().sendCommand("trigger vibe_lab set 3"));
        context.waitFor(client -> client.player.getX() < -29 && client.player.getZ() < -13, 100);
        context.waitFor(client -> client.level.players().stream().anyMatch(player -> player.getName().getString().equals("VibeGuard")
                && player.getOffhandItem().is(Items.SHIELD)), 200);
        context.waitTicks(8);
        context.takeScreenshot("vibe-practice-combat");

        context.runOnClient(client -> client.getConnection().sendCommand("trigger vibe_lab set 4"));
        context.waitFor(client -> client.player.getX() > 29 && client.player.getZ() < -13
                && client.level.getBlockState(new BlockPos(31, 65, -31)).is(Blocks.COBBLESTONE), 100);
        context.waitTicks(8);
        context.takeScreenshot("vibe-practice-builder");

        context.runOnClient(client -> client.getConnection().sendCommand("trigger vibe_lab set 5"));
        context.waitFor(client -> client.player.getX() < -29 && client.player.getZ() > 13
                && client.level.getBlockState(new BlockPos(-36, 65, 34)).getBlock() instanceof BedBlock, 100);
        context.runOnClient(client -> client.getConnection().sendCommand("trigger vibe_lab set 15"));
        context.waitTicks(8);
        context.takeScreenshot("vibe-practice-beds");

        context.runOnClient(client -> client.getConnection().sendCommand("trigger vibe_lab set 6"));
        context.waitFor(client -> client.player.getX() > 29 && client.player.getZ() > 13
                && client.level.getBlockState(new BlockPos(24, 65, 35)).getBlock() instanceof ShulkerBoxBlock, 100);
        context.waitTicks(8);
        context.takeScreenshot("vibe-practice-esp");

        context.runOnClient(client -> client.disconnect(new VibeHome(), false));
        context.waitFor(client -> {
            try {
                String log = Files.readString(PracticeServer.directory().resolve("server-console.log"));
                return log.contains("Grim Version: 2.3.75-5a12216") && log.contains("set value to 15")
                        && log.contains("Stopping server");
            } catch (IOException error) { throw new AssertionError(error); }
        }, 200);
    }

    static net.minecraft.client.gui.screens.worldselection.WorldSelectionList.WorldListEntry practiceEntry(Screen screen) {
        return screen.children().stream().filter(net.minecraft.client.gui.screens.worldselection.WorldSelectionList.class::isInstance)
                .map(net.minecraft.client.gui.screens.worldselection.WorldSelectionList.class::cast)
                .flatMap(list -> list.children().stream())
                .filter(net.minecraft.client.gui.screens.worldselection.WorldSelectionList.WorldListEntry.class::isInstance)
                .map(net.minecraft.client.gui.screens.worldselection.WorldSelectionList.WorldListEntry.class::cast)
                .filter(entry -> entry.getLevelSummary() instanceof PracticeLevelSummary).findFirst().orElse(null);
    }

    private static void click(Screen screen, String label) {
        var button = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(widget -> widget.getMessage().getString().equals(label)).findFirst().orElseThrow();
        if (!button.mouseClicked(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(1, 0)), false)) {
            throw new AssertionError("Could not activate " + label);
        }
    }
}
