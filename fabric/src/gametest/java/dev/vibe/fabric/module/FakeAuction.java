package dev.vibe.fabric.module;

import net.minecraft.commands.arguments.StringArgument;
import dev.vibe.auction.Money;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** The auction house from the server dumps: the same titles, slots, lore, dialogs and messages, with the prices of the test. */
public final class FakeAuction {
    record Listing(Item item, int count, double price, boolean own) { }
    record Sale(Item item, int count, long price) { }
    private static final String[] ORDERS = {"Lowest Price", "Highest Price", "Recently Listed"};

    static final List<Listing> market = new ArrayList<>();
    static final List<Sale> sales = new ArrayList<>();
    static final List<Item> quickBuy = new ArrayList<>();
    static final List<String> log = new ArrayList<>();
    static double balance, spent;
    static int order, limit;
    static boolean confirmSale, confirmPurchase;
    private static Item choosing;
    private static Sale pending;

    private FakeAuction() { }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("ah")
                .executes(context -> auction(context.getSource().getPlayerOrException(), "", 1))
                .then(Commands.argument("text", StringArgument.greedyString()).executes(context -> {
                    String text = StringArgument.getString(context, "text");
                    var player = context.getSource().getPlayerOrException();
                    log.add("/ah " + text);
                    return text.startsWith("sell ") ? sell(player, Long.parseLong(text.substring(5))) : auction(player, text, 1);
                }))));
    }

    static void reset(ServerPlayer player, double money) {
        market.clear();
        sales.clear();
        quickBuy.clear();
        log.clear();
        balance = money;
        spent = 0;
        order = 2;
        limit = 18;
        confirmSale = confirmPurchase = false;
        pending = null;
        showBalance(player);
    }

    static void offer(Item item, int count, double price) { market.add(new Listing(item, count, price, false)); }

    private static void showBalance(ServerPlayer player) {
        var board = player.level().getServer().getScoreboard();
        var old = board.getObjective("money");
        if (old != null) board.removeObjective(old);
        var objective = board.addObjective("money", ObjectiveCriteria.DUMMY, Component.literal("Someone"), ObjectiveCriteria.RenderType.INTEGER, false, null);
        board.setDisplayObjective(DisplaySlot.SIDEBAR, objective);
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("§a$§f" + Money.format(balance).substring(1)), objective).set(3);
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Shards 12"), objective).set(2);
    }

    private static void pay(ServerPlayer player, double amount) {
        balance -= amount;
        spent += amount;
        showBalance(player);
    }

    private static ItemStack button(Item item, String name, String... lore) {
        var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        stack.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lore).map(line -> (Component)Component.literal(line)).toList()));
        return stack;
    }

    private static Component price(String prefix, double amount) {
        return Component.empty().append(Component.literal(prefix + "$").withColor(0x00ff00))
                .append(Component.literal(Money.format(amount).substring(1)).withColor(0xffffff));
    }

    private static ItemStack priced(Item item, int count, String prefix, double price) {
        var stack = new ItemStack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(new ItemStack(item).getHoverName().getString()));
        stack.set(DataComponents.LORE, new ItemLore(List.of(price(prefix, price))));
        return stack;
    }

    private interface Click { void at(int slot); }

    private static final class Menu extends ChestMenu {
        private final Click click;
        Menu(MenuType<?> type, int id, Inventory inventory, SimpleContainer content, int rows, Click click) {
            super(type, id, inventory, content, rows);
            this.click = click;
        }
        @Override public void clicked(int slot, int button, ContainerInput input, Player player) {
            log.add("click " + slot);
            if (slot >= 0 && slot < getRowCount() * 9) click.at(slot);
            sendAllDataToRemote();
        }
    }

    private static void open(ServerPlayer player, String title, int rows, SimpleContainer content, Click click) {
        var type = rows == 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3;
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new Menu(type, id, inventory, content, rows, click), Component.literal(title)));
    }

    private static int auction(ServerPlayer player, String search, int page) {
        var content = new SimpleContainer(54);
        var shown = new ArrayList<>(market.stream().filter(entry -> new ItemStack(entry.item).getHoverName().getString()
                .toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))).toList());
        if (order < 2) shown.sort(Comparator.comparingDouble(Listing::price));
        if (order != 0) java.util.Collections.reverse(shown);
        int first = Math.min((page - 1) * 45, shown.size());
        shown.subList(0, first).clear();
        for (int i = 0; i < Math.min(45, shown.size()); i++) content.setItem(i, priced(shown.get(i).item, shown.get(i).count, "", shown.get(i).price));
        var filter = new ItemStack(Items.HOPPER);
        filter.set(DataComponents.CUSTOM_NAME, Component.literal("Filter"));
        var lines = new ArrayList<Component>();
        for (int i = 0; i < ORDERS.length; i++) lines.add(Component.empty().append(Component.literal("▪ " + ORDERS[i])
                .withStyle(i == order ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY)));
        filter.set(DataComponents.LORE, new ItemLore(lines));
        content.setItem(47, filter);
        content.setItem(48, button(Items.ENDER_CHEST, "Quick Buy", "Click to view"));
        content.setItem(49, button(Items.ANVIL, "Auction", "Click to refresh"));
        content.setItem(50, button(Items.SPYGLASS, "Search", "Click to search"));
        content.setItem(51, button(Items.CHEST, "Your Items", "Click to view"));
        content.setItem(53, button(Items.ARROW, "Next page"));
        open(player, "Auction (Page " + page + ")", 6, content, slot -> {
            if (slot == 47) {
                order = (order + 1) % ORDERS.length;
                auction(player, search, 1);
            } else if (slot == 53) auction(player, search, page + 1);
            else if (slot == 48) quickBuy(player);
            else if (slot < shown.size()) {
                if (confirmPurchase) confirm(player, shown.get(slot));
                else purchase(player, shown.get(slot));
            }
        });
        return 1;
    }

    private static void confirm(ServerPlayer player, Listing entry) {
        var content = new SimpleContainer(27);
        content.setItem(11, button(AuctionScreens.item("red_stained_glass_pane"), "CANCEL", "Click to cancel"));
        content.setItem(13, priced(entry.item, entry.count, "", entry.price));
        content.setItem(15, button(AuctionScreens.item("lime_stained_glass_pane"), "CONFIRM", "Click to buy"));
        open(player, "Confirm Purchase", 3, content, slot -> {
            if (slot == 11 || slot == 15) player.closeContainer();
            if (slot == 15) purchase(player, entry);
        });
    }

    private static void purchase(ServerPlayer player, Listing entry) {
        if (balance < entry.price || !market.remove(entry)) return;
        pay(player, entry.price);
        player.getInventory().add(new ItemStack(entry.item, entry.count));
    }

    private static Listing cheapest(Item item) {
        return market.stream().filter(entry -> entry.item == item && entry.count == 64).min(Comparator.comparingDouble(Listing::price)).orElseThrow();
    }

    private static void quickBuy(ServerPlayer player) {
        var content = new SimpleContainer(54);
        for (int i = 0; i < 45; i++) content.setItem(i, i < quickBuy.size() ? priced(quickBuy.get(i), 64, "~", cheapest(quickBuy.get(i)).price)
                : button(AuctionScreens.item("gray_stained_glass_pane"), "Empty", "Click to choose", "an item to buy"));
        content.setItem(48, button(Items.ENDER_CHEST, "Quick Buy", "Click to refresh prices"));
        content.setItem(49, button(Items.ANVIL, "Auction", "Click to view"));
        content.setItem(53, button(Items.DEBUG_STICK, "Edit", "Click to edit"));
        open(player, "Quick Buy", 6, content, slot -> {
            if (slot < quickBuy.size()) {
                var entry = cheapest(quickBuy.get(slot));
                // Quick Buy keeps selling, and costs a little more than it shows.
                if (balance < entry.price) return;
                pay(player, entry.price * 1.004);
                player.getInventory().add(new ItemStack(entry.item, 64));
            } else if (slot < 45) choose(player, "");
        });
    }

    private static ActionButton action(Component label, Component tooltip, String command, String args) {
        var extra = new CompoundTag();
        extra.putString("cmd", command);
        extra.putString("args", args);
        return new ActionButton(new CommonButtonData(label, Optional.ofNullable(tooltip), 150),
                Optional.of(new CustomAll(Identifier.fromNamespaceAndPath("donutdialogues", "action"), Optional.of(extra))));
    }

    private static void show(ServerPlayer player, String title, List<DialogBody> body, List<Input> inputs, List<ActionButton> buttons, DialogAction after) {
        player.openDialog(Holder.direct(new MultiActionDialog(new CommonDialogData(Component.literal(title), Optional.empty(), true, false,
                after, body, inputs), buttons, Optional.empty(), 2)));
    }

    private static List<Item> results(String search) {
        return BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR && !search.isEmpty()
                && new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))).limit(20).toList();
    }

    private static void choose(ServerPlayer player, String search) {
        var found = results(search);
        var buttons = new ArrayList<ActionButton>();
        buttons.add(action(Component.literal("Search"), null, "dialogquickbuy", "item $(search)"));
        for (int i = 0; i < found.size(); i++) {
            String name = new ItemStack(found.get(i)).getHoverName().getString();
            buttons.add(action(Component.literal("? " + name), Component.literal(name + "\nWorth: $ 48"), "dialogquickbuy", "select " + BuiltInRegistries.ITEM.getKey(found.get(i)).getPath()));
        }
        var input = new Input("search", new TextInput(220, Component.literal("Search"), true, search, 40, Optional.empty()));
        show(player, search.isEmpty() ? "Choose Item" : "Choose Item (" + found.size() + " results)", List.of(), List.of(input), buttons, DialogAction.NONE);
    }

    public static void dialog(MinecraftServer server, CompoundTag data) {
        var player = server.getPlayerList().getPlayers().getFirst();
        String command = data.getStringOr("cmd", ""), args = data.getStringOr("args", "");
        log.add("dialog " + data);
        if (command.equals("sellconfirm")) {
            if (args.endsWith(" yes") && pending != null) list(player, pending);
            pending = null;
        } else if (args.startsWith("item ")) choose(player, data.getStringOr("search", ""));
        else if (args.startsWith("select ")) {
            choosing = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(args.substring(7)));
            var body = new ItemBody(new ItemStackTemplate(choosing), Optional.empty(), true, true, 16, 16);
            var input = new Input("amount", new TextInput(100, Component.literal("Amount"), true, "64", 2, Optional.empty()));
            show(player, "How many to buy?", List.of(body, new PlainMessage(Component.literal("Max per purchase: 64"), 250)), List.of(input),
                    List.of(action(Component.literal("Cancel"), null, "dialogquickbuy", "cancel"),
                            action(Component.literal("Add to Quick Buy"), null, "dialogquickbuy", "setamount $(amount)")), DialogAction.NONE);
        } else if (args.startsWith("setamount ")) {
            if (!data.getStringOr("amount", "").equals("64")) throw new AssertionError("Quick Buy amount is " + data);
            quickBuy.add(choosing);
            quickBuy(player);
        }
    }

    private static int sell(ServerPlayer player, long price) {
        var stack = player.getMainHandItem();
        if (stack.isEmpty()) throw new AssertionError("Nothing in the hand to sell");
        var sale = new Sale(stack.getItem(), stack.getCount(), price);
        if (!confirmSale) {
            list(player, sale);
            return 1;
        }
        pending = sale;
        var text = Component.empty().append(price("", price)).append(Component.literal(" (+$ " + Money.format(tax(price)).substring(2) + " tax)"));
        show(player, "Are you sure you want to sell this?",
                List.of(new ItemBody(new ItemStackTemplate(sale.item, sale.count), Optional.of(new PlainMessage(text, 80)), true, true, 16, 16)), List.of(),
                List.of(action(Component.literal("No"), null, "sellconfirm", "2c761451 no"), action(Component.literal("Yes"), null, "sellconfirm", "2c761451 yes")),
                DialogAction.CLOSE);
        return 1;
    }

    private static double tax(long price) { return Math.round(price * .02); }

    private static void list(ServerPlayer player, Sale sale) {
        if (market.stream().filter(Listing::own).count() >= limit) {
            player.sendSystemMessage(Component.literal("You have too many listed items").withStyle(ChatFormatting.RED));
            return;
        }
        if (!player.getMainHandItem().is(sale.item)) throw new AssertionError("Another item is in the hand: " + player.getMainHandItem());
        player.getMainHandItem().shrink(sale.count);
        sales.add(sale);
        market.add(new Listing(sale.item, sale.count, sale.price, true));
        player.sendSystemMessage(Component.literal("You listed " + sale.count + " " + new ItemStack(sale.item).getHoverName().getString() + " for ")
                .append(price("", sale.price)).append(Component.literal(" (+$ " + Money.format(tax(sale.price)).substring(2) + " tax)").withStyle(ChatFormatting.GRAY)));
    }
}
