package dev.vibe.fabric;

import com.mojang.authlib.GameProfile;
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
        context.takeScreenshot("vibe-home");
        click(context, "Alt Manager");
        context.waitForScreen(AccountsScreen.class);
        click(context, "Random");
        context.takeScreenshot("vibe-accounts");
        click(context, "Back");
        context.waitForScreen(VibeHome.class);
        click(context, "ClickGUI");
        context.waitForScreen(ClickGui.class);
        click(context, "Lavalamp");
        if (!"Vibe".equals(VibeFabric.MODULES.theme.value())) throw new AssertionError("ClickGUI did not change theme");
        click(context, "Vibe");
        context.takeScreenshot("vibe-skeet");
        click(context, "Skeet");
        click(context, "Wurst");
        context.takeScreenshot("vibe-clickgui");
        click(context, "×");

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(client -> client.player != null && client.level != null && client.gui.screen() == null, 300);
            session.getServer().runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~-1 ~8 minecraft:stone");
            session.getServer().runCommand("execute at @p run setblock ~1 ~ ~4 minecraft:chest");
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
