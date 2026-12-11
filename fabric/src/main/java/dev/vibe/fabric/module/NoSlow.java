package dev.vibe.fabric.module;

import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;

/** Legacy's Vanilla item-use input policy, with 26.4 item components. */
public final class NoSlow {
    private final Option mode = Option.choice("Mode", "Vanilla", "Vanilla");
    private final Option items = Option.multi("Items", List.of("Swords", "Bow", "Consumables", "Food", "Potions", "Other"),
            List.of("Swords", "Bow", "Consumables", "Food", "Potions"));
    public final Module module = Modules.toggle("NoSlow", "Movement", "Preserve movement while using selected items", false, mode, items);

    public float multiplier(LocalPlayer player, float vanilla) {
        if (!module.active() || player.isPassenger() || !player.isUsingItem()) return vanilla;
        var item = player.getUseItem();
        if (item.isEmpty()) return vanilla;
        boolean selected;
        if (item.is(ItemTags.SWORDS)) selected = items.selected("Swords");
        else if (item.is(Items.BOW)) selected = items.selected("Bow");
        else if (item.has(DataComponents.FOOD)) selected = items.selected("Food") || items.selected("Consumables");
        else if (item.is(Items.POTION) || item.has(DataComponents.CONSUMABLE) && item.has(DataComponents.POTION_CONTENTS))
            selected = items.selected("Potions") || items.selected("Consumables");
        else selected = items.selected("Other");
        return selected ? 1 : vanilla;
    }
}
