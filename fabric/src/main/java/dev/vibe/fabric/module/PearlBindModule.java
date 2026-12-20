package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;

/** One activation attempts a single pearl throw. */
public final class PearlBindModule {
    public final ItemSwitching switching;
    public final Module module;

    public PearlBindModule() {
        var options = new ArrayList<Option>();
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        module = Modules.toggle("PearlBind", "Combat", "Throws one ender pearl and restores your hotbar slot", false,
                options.toArray(Option[]::new));
    }

    public void activate(Minecraft client, boolean allowThrow) {
        try {
            if (allowThrow) throwPearl(client);
        } finally {
            module.enabled().set("Off");
        }
    }

    private void throwPearl(Minecraft client) {
        if (client == null || !client.isSameThread() || client.gameMode == null || client.level == null) return;
        LocalPlayer player = client.player;
        if (player == null || client.getCameraEntity() != player || !player.isAlive()
                || player.isSpectator() || player.isUsingItem()) return;

        var inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        int pearlSlot = inventory.getItem(selected).is(Items.ENDER_PEARL) ? selected : -1;
        for (int i = 0; pearlSlot < 0 && i < Inventory.getSelectionSize(); i++) {
            if (inventory.getItem(i).is(Items.ENDER_PEARL)) pearlSlot = i;
        }
        if (pearlSlot < 0) {
            var offhand = player.getOffhandItem();
            if (offhand.is(Items.ENDER_PEARL) && !player.getCooldowns().isOnCooldown(offhand)) {
                use(client, player, InteractionHand.OFF_HAND);
            }
            return;
        }
        if (player.getCooldowns().isOnCooldown(inventory.getItem(pearlSlot))) return;
        try (var lease = HotbarSwitches.acquirePriority(client, switching, pearlSlot)) {
            if (lease != null) {
                lease.perform(() -> {
                    use(client, player, InteractionHand.MAIN_HAND);
                    return null;
                });
            }
        }
    }

    private static void use(Minecraft client, LocalPlayer player, InteractionHand hand) {
        if (client.gameMode.useItem(player, hand).consumesAction()) {
            player.swing(hand, SwingAnimation.DEFAULT, true);
        }
    }
}
