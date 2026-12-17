package dev.vibe.fabric.screen;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Native placement/return and real screen input regression checks for Autotrap and UI controls. */
public final class InteractionUiSmoke {
    private InteractionUiSmoke() { }
    public static void verify(ClientGameTestContext context) {
        verifyProtocol(context);
        context.runOnClient(c -> {
            VibeFabric.MODULES.theme.set("Lavalamp");
            c.gui.setScreen(new ClickGui(null));
        });
        context.waitTicks(3);
        context.runOnClient(c -> {
            EditBox box = c.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            box.setValue("blockfly");
        });
        context.waitTicks(3);
        context.takeScreenshot("vibe-alias-search");
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var server = session.getServer();
            session.getConnection().waitForChunksRender();
            server.runCommand("fill 8 -61 8 14 -61 15 minecraft:stone");
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a 10.5 -60 10.5 0 18");
            server.runCommand("give @a minecraft:cobweb 16");
            server.runCommand("give @a minecraft:lava_bucket");
            var target = server.computeOnServer(s -> {
                var profile = new GameProfile(UUID.randomUUID(), "TrapTarget");
                var player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
                new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), player,
                        CommonListenerCookie.createInitial(profile, false));
                player.setPos(10.5, -60, 12.5);
                s.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
                s.overworld().addNewPlayer(player);
                return player;
            });
            BlockPos feet = new BlockPos(10, -60, 12);
            context.waitFor(c -> c.level.getPlayerByUUID(target.getUUID()) != null && c.gui.screen() == null, 120);
            context.runOnClient(c -> {
                c.player.getInventory().setSelectedSlot(7);
                var trap = VibeFabric.MODULES.world.autoTrap;
                VibeFabric.MODULES.targets.players.set("On");
                VibeFabric.MODULES.targets.ignoreTeammates.set("Off");
                trap.modes.set("Cobweb");
                trap.startDelay.set("0;0");
                trap.placeDelay.set("150;150");
                trap.rotationSpeed.set("180;180");
                trap.piercing.set("Off");
                trap.module.enabled().set("On");
            });
            context.waitTicks(12);
            if (!server.computeOnServer(s -> s.overworld().getBlockState(feet).isAir())) throw new AssertionError("Piercing off placed through the player");
            for (String mode : List.of("Silent", "Basic")) {
                context.runOnClient(c -> {
                    VibeFabric.MODULES.world.autoTrap.switching.mode.setValue(mode);
                    VibeFabric.MODULES.world.autoTrap.piercing.set("On");
                });
                server.waitFor(s -> s.overworld().getBlockState(feet).is(Blocks.COBWEB), 100);
                context.runOnClient(c -> {
                    if (c.player.getInventory().getSelectedSlot() != 7) throw new AssertionError("Autotrap did not restore the selected slot");
                    VibeFabric.MODULES.world.autoTrap.module.enabled().set("Off");
                });
                server.runCommand("setblock 10 -60 12 minecraft:air");
                context.waitTicks(5);
                context.runOnClient(c -> VibeFabric.MODULES.world.autoTrap.module.enabled().set("On"));
            }
            context.runOnClient(c -> {
                var trap = VibeFabric.MODULES.world.autoTrap;
                trap.modes.set("Lava");
                trap.pickup.set("On");
                trap.pickupDelay.set("900;900");
            });
            server.waitFor(s -> s.overworld().getFluidState(feet).is(net.minecraft.tags.FluidTags.LAVA), 100);
            context.takeScreenshot("vibe-autotrap-lava");
            server.waitFor(s -> s.overworld().getFluidState(feet).isEmpty(), 100);
            context.runOnClient(c -> {
                VibeFabric.MODULES.world.autoTrap.module.enabled().set("Off");
                if (java.util.stream.IntStream.range(0, 9).noneMatch(i -> c.player.getInventory().getItem(i).is(Items.LAVA_BUCKET)))
                    throw new AssertionError("Lava pickup did not return the bucket");
                if (c.player.getInventory().getSelectedSlot() != 7) throw new AssertionError("Lava pickup changed selected slot");
                var properties = new java.util.Properties();
                properties.setProperty("hud.custom_guis.shown", "On");
                VibeFabric.HUD.load(properties);
                c.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(c.player));
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                var calc = calculator(c);
                if (calc.getHeight() < 166) calc.mouseClicked(mouse(calc.getX() + 8, calc.getY() + 7), false);
            });
            context.waitTicks(3);
            context.runOnClient(c -> {
                var calc = calculator(c);
                try {
                    var mode = CalcPanel.class.getDeclaredMethod("mode", Class.forName(CalcPanel.class.getName() + "$Mode"));
                    mode.setAccessible(true);
                    mode.invoke(calc, java.util.Arrays.stream(mode.getParameterTypes()[0].getEnumConstants()).filter(v -> v.toString().equals("Graphing")).findFirst().orElseThrow());
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                ((EditBox)get(calc, "input")).setValue("sin(x);x^2/4;1/x");
                calc.setFocused(true);
                c.gui.screen().setFocused(calc);
                calc.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0, false));
            });
            context.waitTicks(5);
            context.takeScreenshot("vibe-calculator-graph");
            context.runOnClient(c -> {
                var calc = calculator(c);
                if ((int)get((EditBox)get(calc, "input"), "displayPos") != 0)
                    throw new AssertionError("Expanded graph kept the narrow input's horizontal scroll");
                int x = (int)get(calc, "graphX") + 70, y = (int)get(calc, "graphY") + 60;
                var graph = (CalcGraph)get(calc, "viewport");
                double old = graph.centerX, units = graph.units;
                if (!c.gui.screen().mouseClicked(mouse(x, y), false)) throw new AssertionError("Graph click was not routed");
                if (!c.gui.screen().mouseDragged(mouse(x + 30, y), 30, 0)) throw new AssertionError("Graph drag was not routed");
                c.gui.screen().mouseReleased(mouse(x + 30, y));
                if (graph.centerX == old) throw new AssertionError("Graph did not pan");
                if (!c.gui.screen().mouseScrolled(x, y, 0, 2) || graph.units == units) throw new AssertionError("Graph did not zoom");
                c.player.getInventory().setItem(7, new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD));
                c.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD));
                var properties = new java.util.Properties();
                properties.setProperty("hud.custom_hotbar.shown", "On");
                properties.setProperty("hud.custom_hotbar.theme", "Lavalamp");
                VibeFabric.HUD.load(properties);
                c.gui.setScreen(null);
            });
            context.waitTicks(4);
            context.takeScreenshot("vibe-matching-offhand-hotbar");
            context.runOnClient(c -> c.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false)));
            context.waitTicks(4);
            context.takeScreenshot("vibe-lavalamp-chat-translation");
            server.runOnServer(s -> target.discard());
        }
        VibeFabric.LOGGER.info("Autotrap native web/lava/pickup, slot restoration, alias search, protocol dropdown and graph input checks passed");
    }

    public static void verifyProtocol(ClientGameTestContext context) {
        context.runOnClient(c -> { if (!(c.gui.screen() instanceof VibeMultiplayer)) c.gui.setScreen(new VibeMultiplayer(c.gui.screen())); });
        context.waitTicks(4);
        context.runOnClient(c -> c.gui.screen().children().stream().filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast).filter(b -> b.getMessage().getString().startsWith("Protocol "))
                .findFirst().orElseThrow().onPress(null));
        context.waitTicks(4);
        context.takeScreenshot("vibe-inline-protocol-dropdown");
        context.runOnClient(c -> {
            if (!(c.gui.screen() instanceof VibeMultiplayer screen)) throw new AssertionError("Protocol selection opened a new screen");
            var popup = (ProtocolDropdown)get(screen, "protocolDropdown");
            ((EditBox)get(popup, "search")).setValue("1.8");
            if (((List<?>)get(popup, "filtered")).isEmpty()) throw new AssertionError("Protocol search did not match 1.8");
            screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0, false));
            if (popup.open() || !ViaFabricProtocols.selectedName().contains("1.8")) throw new AssertionError("Protocol selection did not apply");
            ViaFabricProtocols.restore("Auto detect", false);
        });
    }
    private static CalcPanel calculator(net.minecraft.client.Minecraft c) {
        return c.gui.screen().children().stream().filter(CalcPanel.class::isInstance).map(CalcPanel.class::cast).findFirst().orElseThrow();
    }
    private static MouseButtonEvent mouse(double x, double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
    }
    private static Object get(Object instance, String name) {
        try { var field = instance.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(instance); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
}
