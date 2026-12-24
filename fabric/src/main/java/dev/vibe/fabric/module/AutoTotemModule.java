package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Items;

public final class AutoTotemModule {
    public final ItemSwitching switching;
    public final Module module;
    private LocalPlayer pendingPlayer;
    private int retryTick;

    public AutoTotemModule() {
        var options = new ArrayList<Option>();
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Silent");
        module = Modules.toggle("AutoTotem", "Crystal PVP", "Keeps a Totem of Undying in the offhand", false,
                options.toArray(Option[]::new));
    }

    public void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (!module.active() || player == null || !player.isAlive() || player.isSpectator()
                || client.gameMode == null || client.getConnection() == null) {
            pendingPlayer = null;
            return;
        }
        if (player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            pendingPlayer = null;
            return;
        }
        if (player == pendingPlayer && player.tickCount < retryTick) return;
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || client.gui.screen() != null && !(client.gui.screen() instanceof InventoryScreen)) return;

        var inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        int slot = inventory.getItem(selected).is(Items.TOTEM_OF_UNDYING) ? selected : -1;
        for (int i = 0; slot < 0 && i < Inventory.getSelectionSize(); i++) {
            if (inventory.getItem(i).is(Items.TOTEM_OF_UNDYING)) slot = i;
        }
        if (slot >= 0) {
            try (var lease = HotbarSwitches.acquirePriority(client, switching, slot)) {
                if (lease == null) return;
                client.getConnection().send(new ServerboundPlayerActionPacket(
                        ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
                // The native swap is confirmed by the server, so don't send it repeatedly while waiting.
                pendingPlayer = player;
                var info = client.getConnection().getPlayerInfo(player.getUUID());
                retryTick = player.tickCount + Math.max(6, info == null ? 6 : (info.getLatency() + 49) / 50 + 4);
            }
            return;
        }
        for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++) {
            var source = player.inventoryMenu.getSlot(i);
            if (!source.getItem().is(Items.TOTEM_OF_UNDYING) || !source.mayPickup(player)
                    || !source.mayPlace(player.getOffhandItem())) continue;
            client.gameMode.handleContainerInput(player.inventoryMenu.containerId, i, Inventory.SLOT_OFFHAND,
                    ContainerInput.SWAP, player);
            pendingPlayer = player;
            retryTick = player.tickCount + 6;
            return;
        }
    }
}
