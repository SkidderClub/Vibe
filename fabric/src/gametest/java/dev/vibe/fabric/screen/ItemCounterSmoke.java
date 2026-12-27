package dev.vibe.fabric.screen;

import com.google.gson.JsonObject;
import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.world.item.Items;

public final class ItemCounterSmoke {
    private ItemCounterSmoke() { }

    public static void verify(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("effect clear @a");
        server.runCommand("clear @a");
        server.runCommand("give @a minecraft:end_crystal 100");
        server.runCommand("give @a minecraft:glowstone 7");
        server.runCommand("item replace entity @a inventory.20 with minecraft:totem_of_undying");
        server.runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
        context.waitFor(c -> c.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && c.player.getInventory().countItem(Items.END_CRYSTAL) == 100, 100);
        var hud = VibeFabric.HUD;
        var element = hud.itemCounter.element;
        JsonObject before = context.computeOnClient(c -> hud.toJson());
        context.runOnClient(c -> {
            if (element.enabled()) throw new AssertionError("Item Counter is on by default");
            c.options.guiScale().set(3);
            element.shown.set("On");
        });
        for (String theme : hud.general.theme.choices()) {
            context.runOnClient(c -> hud.general.theme.set(theme));
            context.waitTicks(5);
            context.runOnClient(c -> { if (!element.theme().equals(theme)) throw new AssertionError("Item Counter ignored " + theme); });
            context.takeScreenshot("item-counter-" + theme.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
        }
        context.runOnClient(c -> hud.general.theme.set("Vibe"));
        int[] all = size(context, element);
        context.runOnClient(c -> set(hud, "Item Counter Hide Empty", "On"));
        int[] owned = size(context, element);
        context.runOnClient(c -> set(hud, "Item Counter Layout", "Vertical"));
        int[] column = size(context, element);
        context.takeScreenshot("item-counter-vertical");
        context.runOnClient(c -> set(hud, "Item Counter Items", "Totems"));
        int[] single = size(context, element);
        if (owned[0] >= all[0] || column[0] >= owned[0] || column[1] <= owned[1] || single[1] >= column[1])
            throw new AssertionError("Item Counter does not follow its content");
        context.runOnClient(c -> {
            set(hud, "Item Counter Items", "End Crystals,Totems,Respawn Anchors,Glowstone");
            c.gui.setScreen(new PreviewHudEditor(null, element));
        });
        context.waitTicks(10);
        context.takeScreenshot("item-counter-editor");
        context.runOnClient(c -> {
            c.gui.screen().onClose();
            hud.fromJson(before);
        });
        VibeFabric.LOGGER.info("Item Counter sizes: all {}x{}, owned {}x{}, column {}x{}, one {}x{}", all[0], all[1], owned[0], owned[1],
                column[0], column[1], single[0], single[1]);
    }

    private static int[] size(ClientGameTestContext context, HudLayout.Element element) {
        context.waitTicks(3);
        return context.computeOnClient(c -> new int[]{element.baseWidth(), element.baseHeight()});
    }

    private static void set(HudLayout hud, String label, String value) {
        hud.itemCounter.options.stream().filter(option -> option.label().equals(label)).findFirst().orElseThrow().set(value);
    }
}
