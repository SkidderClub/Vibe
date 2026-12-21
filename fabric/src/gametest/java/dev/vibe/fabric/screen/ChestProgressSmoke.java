package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ChestProgressSmoke {
    private ChestProgressSmoke() { }

    public static void verify(ClientGameTestContext context, TestSingleplayerContext session) {
        var server = session.getServer();
        var inventory = VibeFabric.MODULES.world.inventory;
        var bar = VibeFabric.HUD.elements.stream().filter(e -> e.name.equals("Bar")).findFirst().orElseThrow();
        server.runCommand("fill 56 5 35 64 5 43 minecraft:stone");
        server.runCommand("tp @p 60.5 6 39.5 0 0");
        context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getX() - 60.5) < .02, 100);
        for (boolean silent : new boolean[]{false, true}) {
            server.runCommand("setblock 60 6 41 minecraft:air");
            server.runCommand("setblock 60 6 41 minecraft:chest");
            for (int i = 0; i < 4; i++)
                server.runCommand("item replace block 60 6 41 container." + i + " with minecraft:diamond");
            context.waitFor(c -> c.level.getBlockState(new BlockPos(60, 6, 41)).is(Blocks.CHEST), 100);
            context.runOnClient(c -> {
                var config = new java.util.Properties();
                config.setProperty("hud.bar.shown", "On");
                config.setProperty("hud.bar.Bar Sources", "ChestStealer");
                config.setProperty("hud.bar.Bar ChestStealer Percentage", "On");
                config.setProperty("hud.custom_guis.shown", "On");
                config.setProperty("hud.custom_guis.Custom GUIs Inventory Scale", "150");
                VibeFabric.HUD.load(config);
                inventory.csMode.set(silent ? "Advanced" : "Default");
                inventory.csSilent.set(silent ? "On" : "Off");
                inventory.csSmart.set("Off");
                inventory.csStartDelay.set("800;800");
                inventory.csStealDelay.set("500;500");
                inventory.csCursorSpeed.set("100;100");
                inventory.csCloseDelay.set("1000;1000");
                inventory.csMisses.set("0");
                inventory.csAutoClose.set("On");
                inventory.chestStealer.enabled().set("On");
                c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, new BlockHitResult(
                        new Vec3(60.5, 6.5, 41), Direction.NORTH, new BlockPos(60, 6, 41), false));
            });
            context.waitFor(c -> c.player.containerMenu instanceof ChestMenu && inventory.lootProgress(c) == 0, 100);
            context.runOnClient(c -> {
                if (silent ? c.gui.screen() != null : !(c.gui.screen() instanceof ContainerScreen))
                    throw new AssertionError("Wrong screen for silent=" + silent);
            });
            context.waitFor(c -> inventory.lootProgress(c) >= .25f && inventory.lootProgress(c) < 1, 200);
            context.waitTicks(2);
            context.runOnClient(c -> {
                float fraction = inventory.lootProgress(c);
                if (fraction <= 0 || fraction >= 1 || bar.baseHeight() <= 4)
                    throw new AssertionError("Missing HUD percentage during looting: " + fraction + ", height " + bar.baseHeight());
            });
            context.takeScreenshot(silent ? "chest-progress-silent" : "chest-progress-visible");
            context.waitFor(c -> inventory.lootProgress(c) == 1, 240);
            context.waitFor(c -> c.player.containerMenu == c.player.inventoryMenu && inventory.lootProgress(c) < 0, 100);
            context.runOnClient(c -> inventory.chestStealer.enabled().set("Off"));
        }
    }
}
