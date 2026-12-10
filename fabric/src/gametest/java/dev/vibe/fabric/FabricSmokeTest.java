package dev.vibe.fabric;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.screen.HudEditor;
import dev.vibe.fabric.screen.VibeMultiplayer;
import net.minecraft.client.input.KeyEvent;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.AccountsScreen;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.VibeHome;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class FabricSmokeTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        context.waitForScreen(VibeHome.class);
        context.waitTicks(6);
        context.takeScreenshot("vibe-home");
        click(context, "Alt Manager");
        context.waitForScreen(AccountsScreen.class);
        click(context, "Random offline");
        context.waitTicks(6);
        context.takeScreenshot("vibe-accounts");
        click(context, "Back");
        context.waitForScreen(VibeHome.class);
        click(context, "Language");
        click(context, "Esc");
        context.waitForScreen(VibeHome.class);
        click(context, "Licenses");
        click(context, "Back");
        click(context, "Changelog");
        context.waitTicks(4);
        click(context, "Close");
        click(context, "Themes");
        for (String preset : VibeFabric.MODULES.menuBackground.choices()) {
            click(context, preset);
            context.waitTicks(2);
        }
        click(context, "Prestige");
        context.waitTicks(6);
        context.takeScreenshot("vibe-themes");
        click(context, "Done");
        context.runOnClient(client -> {
            client.options.skipMultiplayerWarning = true;
            var servers = new net.minecraft.client.multiplayer.ServerList(client);
            servers.load();
            servers.add(new net.minecraft.client.multiplayer.ServerData("Vibe Local Preview", "127.0.0.1:9",
                    net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
            servers.save();
        });
        click(context, "Multiplayer");
        context.waitForScreen(VibeMultiplayer.class);
        context.waitTicks(1);
        context.takeScreenshot("vibe-menu-transition");
        context.waitTicks(5);
        context.takeScreenshot("vibe-multiplayer");
        context.runOnClient(client -> {
            var screen = (VibeMultiplayer)client.gui.screen();
            var list = screen.children().stream().filter(net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.class::isInstance)
                    .map(net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.class::cast).findFirst().orElseThrow();
            var search = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                    .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
            search.setValue("A server that does not exist");
            if (!list.children().isEmpty()) throw new AssertionError("Search did not filter the server list");
            search.setValue("local preview");
            if (list.children().size() != 1) throw new AssertionError("Search did not restore the matching server");
            search.setValue("");
        });
        context.runOnClient(client -> client.gui.screen().onClose());
        context.waitForScreen(VibeHome.class);
        context.runOnClient(client -> client.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_RSHIFT, 0, 0, false)));
        context.waitForScreen(ClickGui.class);
        for (String choice : VibeFabric.MODULES.theme.choices()) {
            String current = VibeFabric.MODULES.theme.value();
            if (choice.equals(current)) continue;
            click(context, current);
            click(context, choice);
            if (!choice.equals(VibeFabric.MODULES.theme.value())) throw new AssertionError("ClickGUI theme: " + choice);
            context.waitTicks(2);
        }
        context.takeScreenshot("vibe-clickgui");
        click(context, "HUD Editor");
        context.waitForScreen(HudEditor.class);
        for (String widget : java.util.List.of("Custom Chat", "Custom Hotbar", "Custom Health", "Custom Tab",
                "Target HUD", "Scoreboard", "Notifications")) {
            click(context, widget);
            click(context, "Off");
        }
        click(context, "Custom Hotbar");
        click(context, "+");
        context.takeScreenshot("vibe-hud-editor");
        click(context, "Done");
        context.runOnClient(client -> client.gui.screen().onClose());

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(client -> client.player != null && client.level != null && client.gui.screen() == null, 300);
            session.getServer().runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~-1 ~8 minecraft:stone");
            session.getServer().runCommand("execute at @p run setblock ~1 ~ ~4 minecraft:chest");
            session.getServer().runCommand("give @p minecraft:diamond_sword[minecraft:enchantments={sharpness:1}]");
            session.getServer().runCommand("scoreboard objectives add vibe_port dummy \"Vibe scoreboard\"");
            session.getServer().runCommand("scoreboard players set Preview vibe_port 42");
            session.getServer().runCommand("scoreboard objectives setdisplay sidebar vibe_port");
            context.waitFor(client -> client.level.getScoreboard().getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR) != null, 120);
            context.waitFor(client -> client.player.getInventory().getItem(0).hasFoil(), 120);
            context.waitFor(client -> client.level.getBlockEntity(client.player.blockPosition().offset(1, 0, 4))
                    instanceof ChestBlockEntity, 160);
            context.runOnClient(client -> {
                VibeFabric.MODULES.players.module.enabled().set("On");
                VibeFabric.MODULES.chests.module.enabled().set("On");
                VibeFabric.MODULES.fullbright.enabled().set("On");
                VibeFabric.MODULES.noBob.enabled().set("On");
                VibeFabric.MODULES.noHurtCam.enabled().set("On");
                var dummy = new RemotePlayer(client.level, new GameProfile(
                        UUID.fromString("00000000-0000-4000-8000-000000000264"), "VibePreview"));
                dummy.setId(264000);
                dummy.setPos(client.player.position().add(-1.3, 0, 3.8));
                client.level.addEntity(dummy);
                client.player.setYRot(0);
                client.player.setXRot(10);
                if (!MoveFix.request(client.player, "vibe-test", 1, 90, 12)) throw new AssertionError("Rotation request was refused");
                if (MoveFix.angles(client.player).yaw() != 90 || client.player.getYRot() != 0)
                    throw new AssertionError("Rotation request changed the local camera");
            });
            context.waitTicks(20);
            context.takeScreenshot("vibe-world-esp");
            context.runOnClient(client -> {
                var target = client.level.getEntity(264000);
                if (target == null) throw new AssertionError("Missing target fixture");
                client.gameMode.attack(client.player, target);
                VibeFabric.MODULES.noBob.enabled().set("Off");
                VibeFabric.MODULES.noHurtCam.enabled().set("Off");
            });
            context.waitTicks(6);
            context.takeScreenshot("vibe-target-score-notifications");
            context.runOnClient(client -> {
                client.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("Vibe custom chat preview")
                        .withStyle(style -> style.withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand("/help"))));
                client.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-custom-chat");
            context.runOnClient(client -> {
                var screen = client.gui.screen();
                client.setLastInputType(InputType.MOUSE);
                int y = client.getWindow().getGuiScaledHeight() - 53;
                screen.mouseClicked(new MouseButtonEvent(20, y, new MouseButtonInfo(1, 0)), false);
                var input = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                if (!"/help".equals(input.getValue())) throw new AssertionError("Styled chat did not preserve the native click event");
                screen.onClose();
                client.options.keyPlayerList.setDown(true);
            });
            context.waitTicks(7);
            context.takeScreenshot("vibe-custom-tab");
            context.runOnClient(client -> client.options.keyPlayerList.setDown(false));
            context.runOnClient(client -> {
                VibeFabric.MODULES.players.glow.set("On");
                VibeFabric.MODULES.players.fire.set("On");
                VibeFabric.MODULES.chests.glass.set("On");
                VibeFabric.MODULES.chests.waves.set("On");
                VibeFabric.MODULES.items.module.enabled().set("On");
                VibeFabric.MODULES.items.glow.set("On");
                var item = new net.minecraft.world.entity.item.ItemEntity(client.level,
                        client.player.getX(), client.player.getY() + .5, client.player.getZ() + 2.8,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT), 0, 0, 0);
                item.setId(264001);
                client.level.addEntity(item);
            });
            context.waitTicks(20);
            context.takeScreenshot("vibe-world-shader-esp");
            context.runOnClient(client -> {
                var outline = client.getShaderManager().getPostChain(dev.vibe.fabric.render.ShaderEsp.CHAIN,
                        java.util.Set.of(net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGET_ID,
                                net.minecraft.client.renderer.LevelTargetBundle.ENTITY_OUTLINE_TARGET_ID));
                if (outline == null) throw new AssertionError("Vibe Shader ESP post effect was unavailable");
                long window = client.getWindow().handle();
                var left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                var right = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT, 0);
                client.mouseHandler.onButton(window, left, InputConstants.PRESS);
                client.mouseHandler.onButton(window, left, InputConstants.RELEASE);
                client.mouseHandler.onButton(window, right, InputConstants.PRESS);
                client.mouseHandler.onButton(window, right, InputConstants.RELEASE);
                if (dev.vibe.input.ClickStats.leftCps() != 1 || dev.vibe.input.ClickStats.rightCps() != 1) {
                    throw new AssertionError("Native click statistics did not count both mouse buttons");
                }
            });
        }
    }
    private static void click(ClientGameTestContext context, String label) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            for (var listener : screen.children()) {
                if (listener instanceof AbstractButton button && button.getMessage().getString().equals(label)) {
                    double x = button.getX() + button.getWidth() * .5;
                    double y = button.getY() + button.getHeight() * .5;
                    client.setLastInputType(InputType.MOUSE);
                    if (!button.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(1, 0)), false)) {
                        throw new AssertionError("Click refused: " + label);
                    }
                    return;
                }
            }
            throw new AssertionError("Missing control: " + label);
        });
    }
}
