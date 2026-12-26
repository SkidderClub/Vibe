package dev.vibe.fabric.module;

import dev.vibe.auction.Money;
import dev.vibe.fabric.mixin.DialogAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Reads the auction house menus and dialogs. Nothing here clicks on its own. */
final class AuctionScreens {
    static final int FILTER = 47;
    static final String LOWEST_PRICE = "Lowest Price";
    private static final int LISTINGS = 45;

    private AuctionScreens() { }

    /** One stack for sale. The price is for the whole stack. */
    record Offer(int slot, int count, Money price) {
        double unit() { return price.value() / count; }
        double highestUnit() { return price.max() / count; }
    }

    static Item item(String id) {
        var key = Identifier.tryParse(id);
        return key == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(key).orElse(Items.AIR);
    }

    /** The English item name that the server's search understands, whatever language the game uses. */
    static String searchName(String id) { return id.equals("hay_block") ? "hay bale" : id.replace('_', ' '); }

    static String title(Minecraft client) { return client.gui.screen() == null ? "" : client.gui.screen().getTitle().getString(); }

    /** The open chest menu, once its contents have arrived. */
    static ChestMenu menu(Minecraft client, Predicate<String> title) {
        if (!(client.gui.screen() instanceof ContainerScreen screen) || !(screen.getMenu() instanceof ChestMenu menu)
                || client.player.containerMenu != menu || !title.test(screen.getTitle().getString())) return null;
        for (int i = 0; i < menu.getRowCount() * 9; i++) if (menu.getSlot(i).hasItem()) return menu;
        return null;
    }

    static ChestMenu auction(Minecraft client) { return full(menu(client, title -> title.startsWith("Auction (Page"))); }
    static ChestMenu quickBuy(Minecraft client) { return full(menu(client, "Quick Buy"::equals)); }
    /** The buttons are in the last row. A menu without them is still being filled. */
    private static ChestMenu full(ChestMenu menu) { return menu != null && menu.getRowCount() == 6 && menu.getSlot(49).hasItem() ? menu : null; }

    static List<String> lore(ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        return lore == null ? List.of() : lore.lines().stream().map(Component::getString).toList();
    }

    static Money price(ItemStack stack) {
        for (String line : lore(stack)) {
            Money price = Money.find(line);
            if (price != null) return price;
        }
        return null;
    }

    static List<Offer> offers(ChestMenu menu, String id) {
        Item wanted = item(id);
        var out = new ArrayList<Offer>();
        for (int i = 0; i < LISTINGS; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (stack.isEmpty() || !stack.is(wanted)) continue;
            Money price = price(stack);
            if (price != null && price.value() > 0) out.add(new Offer(i, stack.getCount(), price));
        }
        return out;
    }

    static boolean contains(ChestMenu menu, String id) {
        Item wanted = item(id);
        for (int i = 0; i < LISTINGS; i++) if (menu.getSlot(i).getItem().is(wanted)) return true;
        return false;
    }

    static int named(ChestMenu menu, String name) {
        for (int i = 0; i < menu.getRowCount() * 9; i++)
            if (menu.getSlot(i).hasItem() && menu.getSlot(i).getItem().getHoverName().getString().trim().equalsIgnoreCase(name)) return i;
        return -1;
    }

    /** True when the filter button shows another order as selected. The selected line is white, the others are gray. */
    static boolean wrongOrder(ChestMenu menu) {
        var lore = menu.getSlot(FILTER).getItem().get(DataComponents.LORE);
        if (lore == null) return false;
        boolean offered = false, other = false;
        for (Component line : lore.lines()) {
            boolean lowest = line.getString().contains(LOWEST_PRICE);
            offered |= lowest;
            if (!white(line)) continue;
            if (lowest) return false;
            other = true;
        }
        return offered && other;
    }

    private static boolean white(Component line) {
        return line.visitUnbounded((style, text) -> !text.isBlank() && style.getColor() != null && style.getColor().getValue() == 0xffffff
                ? Optional.of(true) : Optional.<Boolean>empty(), Style.EMPTY).isPresent();
    }

    /** The button that accepts a purchase in a small confirmation menu that shows the bought item, or -1. */
    static int confirmButton(ChestMenu menu, String id, double highest) {
        boolean shown = false;
        int button = -1;
        for (int i = 0; i < menu.getRowCount() * 9; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (stack.isEmpty()) continue;
            if (stack.is(item(id))) {
                shown = true;
                Money price = price(stack);
                if (price != null && price.value() > highest) return -1;
            } else if (accepts(stack.getHoverName().getString())) button = i;
        }
        return shown ? button : -1;
    }

    static boolean accepts(String label) {
        String word = label.trim().toLowerCase(Locale.ROOT).split("[^a-z]+", 2)[0];
        return List.of("yes", "confirm", "buy", "purchase", "accept").contains(word);
    }

    static Dialog dialog(Minecraft client) {
        return client.gui.screen() instanceof DialogScreen<?> screen ? ((DialogAccess)screen).vibe$dialog() : null;
    }

    static String title(Dialog dialog) { return dialog.common().title().getString(); }

    static ItemBody item(Dialog dialog) {
        for (var body : dialog.common().body()) if (body instanceof ItemBody item) return item;
        return null;
    }

    /** All text in a dialog's body, one line for each part. */
    static String text(Dialog dialog) {
        var out = new StringBuilder();
        for (var body : dialog.common().body()) {
            if (body instanceof PlainMessage message) out.append(message.contents().getString()).append('\n');
            else if (body instanceof ItemBody item) item.description().ifPresent(text -> out.append(text.contents().getString()).append('\n'));
        }
        return out.toString();
    }

    static List<ActionButton> buttons(Dialog dialog) {
        return switch (dialog) {
            case MultiActionDialog many -> many.actions();
            case ConfirmationDialog two -> List.of(two.yesButton(), two.noButton());
            default -> List.of();
        };
    }

    static ActionButton button(Dialog dialog, Predicate<String> label) {
        for (var button : buttons(dialog)) if (label.test(button.button().label().getString().trim())) return button;
        return null;
    }

    /** The search result for exactly this item. The first line of its tooltip is the plain name. */
    static ActionButton result(Dialog dialog, String name) {
        for (var button : buttons(dialog)) {
            var tooltip = button.button().tooltip();
            if (tooltip.isPresent() && tooltip.get().getString().split("\n", 2)[0].trim().equalsIgnoreCase(name)) return button;
        }
        return null;
    }

    /** Presses a dialog button the way its widget does, with the given values for the text fields. */
    static void press(Minecraft client, ActionButton button, Map<String, String> inputs) {
        if (!(client.gui.screen() instanceof DialogScreen<?> screen)) return;
        var values = new java.util.HashMap<String, Action.ValueGetter>();
        inputs.forEach((key, value) -> values.put(key, Action.ValueGetter.of(value)));
        screen.runAction(button.action().flatMap(action -> action.createAction(values)));
    }
}
