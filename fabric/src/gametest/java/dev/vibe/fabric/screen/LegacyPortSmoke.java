package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.item.Items;

final class LegacyPortSmoke {
    static void menus(ClientGameTestContext context) {
        context.runOnClient(client -> {
            VibeFabric.MODULES.theme.set("Lavalamp");
            var gui = new ClickGui(client.gui.screen());
            client.gui.setScreen(gui);
            var search = gui.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            search.setValue("Killaura");
        });
        context.waitTicks(4);
        context.takeScreenshot("legacy-scroll-before");
        context.runOnClient(client -> {
            var gui = (ClickGui)client.gui.screen();
            try {
                var limitsField = ClickGui.class.getDeclaredField("scrollLimits");
                limitsField.setAccessible(true);
                var areas = (Map<?, ?>)limitsField.get(gui);
                var area = areas.entrySet().stream().filter(entry -> entry.getKey().toString().contains("Settings:")
                        && (int)entry.getValue() > 0).findFirst().orElseThrow().getKey();
                double x = coordinate(area, "x") + 5, y = coordinate(area, "y") - 40;
                gui.mouseScrolled(x, y, 0, -1);
                var stateField = ClickGui.class.getDeclaredField("state");
                stateField.setAccessible(true);
                Object state = stateField.get(gui);
                var scrollField = state.getClass().getDeclaredField("scroll");
                scrollField.setAccessible(true);
                if (((Map<?, Integer>)scrollField.get(state)).values().stream().noneMatch(value -> value > 0))
                    throw new AssertionError("Lavalamp discarded scrolling while rebuilding the search");
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
        context.waitTicks(4);
        context.takeScreenshot("legacy-scroll-after");
        context.runOnClient(client -> {
            client.gui.screen().onClose();
            client.gui.setScreen(new ChatterScreen(client.gui.screen()));
        });
        context.waitTicks(5);
        context.takeScreenshot("legacy-chatter-rules");
        context.runOnClient(client -> client.gui.screen().onClose());
    }

    private static int coordinate(Object area, String name) throws ReflectiveOperationException {
        var field = area.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(area);
    }

    static void autoblock(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var dummy = new net.minecraft.client.player.RemotePlayer(client.level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "AutoblockTest"));
            dummy.setId(264000);
            dummy.setPos(client.player.position().add(0, 0, 3.9));
            dummy.setNoGravity(true);
            dummy.setOnGround(true);
            client.level.addEntity(dummy);
            var aura = VibeFabric.MODULES.combat.killAura;
            aura.autoblock.set("Rewound");
            aura.blockingRange.set("4");
            aura.clickingRange.set("4.2");
            aura.lockView.set("On");
            aura.rotationSpeed.set("180;180");
            aura.module.enabled().set("On");
        });
        context.waitFor(client -> client.player.isUsingItem() && client.player.getUseItem().is(Items.DIAMOND_SWORD), 100);
        for (int i = 0; i < 16; i++) {
            context.waitTicks(1);
            context.runOnClient(client -> {
                if (!client.player.isUsingItem())
                    throw new AssertionError("Released the 1.8.9 sword block outside vanilla attack range: aura="
                            + VibeFabric.MODULES.combat.killAura.blocking() + " target="
                            + VibeFabric.MODULES.combat.killAura.target() + " use="
                            + client.options.keyUse.isDown() + " hand=" + client.player.getUseItem());
            });
        }
        context.runOnClient(client -> {
            client.level.getEntity(264000).setPos(client.player.position().add(0, 0, 2.7));
            var aura = VibeFabric.MODULES.combat.killAura;
            aura.autoblock.set("Vanilla");
            aura.blockingRange.set("3");
            aura.clickingRange.set("3");
        });
        context.waitTicks(20);
        context.waitFor(client -> client.player.isUsingItem() && VibeFabric.MODULES.combat.killAura.blocking(), 60);
        context.takeScreenshot("legacy-aura-sword-block");
        context.runOnClient(client -> {
            VibeFabric.MODULES.combat.killAura.module.enabled().set("Off");
            VibeFabric.MODULES.combat.killAura.clear();
        });
        context.waitFor(client -> !client.player.isUsingItem() && !client.options.keyUse.isDown(), 60);
        double groundY = context.computeOnClient(client -> client.player.getY());
        context.runOnClient(client -> {
            var criticals = VibeFabric.MODULES.combat.critAndReset;
            criticals.critMode.set("Jump");
            criticals.criticals.enabled().set("On");
        });
        context.waitTicks(2);
        context.runOnClient(client -> VibeFabric.MODULES.combat.critAndReset.onAttack(client, client.level.getEntity(264000)));
        context.waitFor(client -> client.player.getY() >= groundY + .2, 20);
        context.runOnClient(client -> {
            VibeFabric.MODULES.combat.critAndReset.criticals.enabled().set("Off");
            client.level.removeEntity(264000, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
        context.waitFor(client -> client.player.onGround(), 20);
    }

    static void silentChest(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var inventory = VibeFabric.MODULES.world.inventory;
            var menu = net.minecraft.world.inventory.ChestMenu.threeRows(88, client.player.getInventory());
            var screen = new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu,
                    client.player.getInventory(), net.minecraft.network.chat.Component.literal("Chest"));
            client.player.containerMenu = menu;
            inventory.csSilent.set("On");
            inventory.chestStealer.enabled().set("On");
            client.gui.setScreen(screen);
            if (client.gui.screen() != null) throw new AssertionError("Silent chest opened a visible screen");
            inventory.chestStealer.enabled().set("Off");
            inventory.tick(client);
            if (client.gui.screen() != screen) throw new AssertionError("Silent chest did not reveal on disable");
            client.player.containerMenu = client.player.inventoryMenu;
            client.gui.setScreen(null);
        });
    }
}
