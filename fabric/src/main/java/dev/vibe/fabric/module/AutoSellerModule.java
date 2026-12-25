package dev.vibe.fabric.module;

import dev.vibe.auction.CostBook;
import dev.vibe.auction.Money;
import dev.vibe.auction.TradeRecipe;
import dev.vibe.auction.TradeRecipe.Step;
import dev.vibe.combat.RotationMath;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.mixin.LocalPlayerRotationAccess;
import dev.vibe.fabric.module.AuctionScreens.Offer;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.rotation.MoveFix;
import dev.vibe.fabric.screen.SidebarMoney;
import dev.vibe.inventory.ItemSwitching;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Buys ingredients in the auction house, crafts them at a nearby table and lists the result again.
 * The next step always follows from the inventory, so a closed menu or a lost click only repeats that step.
 */
public final class AutoSellerModule {
    private static final String OWNER = "auto_seller";
    private static final long TIMEOUT = 8000;
    private static final int STACK = 64, MAX_FAILURES = 5;

    public final Option recipe = Option.choice("Recipe", "Bed", "Bed", "Straw Bed", "Planks", "Chest", "Bookshelf", "Custom");
    public final Option color = Option.choice("Bed Color", "White", "White", "Light Gray", "Gray", "Black", "Brown", "Red", "Orange",
            "Yellow", "Lime", "Green", "Cyan", "Light Blue", "Blue", "Purple", "Magenta", "Pink").when(() -> recipe.value().equals("Bed"));
    public final Option wood = Option.choice("Wood", "Oak", "Oak", "Spruce", "Birch", "Jungle", "Acacia", "Dark Oak", "Mangrove",
            "Cherry", "Pale Oak", "Poplar").when(() -> !recipe.value().equals("Straw Bed"));
    public final Option customItem = Option.edit("Custom Item", "white_carpet", 64).when(() -> recipe.value().equals("Custom"));
    public final Option customAmount = Option.number("Custom Amount", 3, 1, 64, 1).when(() -> recipe.value().equals("Custom"));
    public final Option customGrid = Option.edit("Custom Grid", "white_wool white_wool", 300).when(() -> recipe.value().equals("Custom"));
    public final Option batch = Option.number("Items Per Batch", 16, 1, 64, 1);
    public final Option buyWith = Option.choice("Buy With", "Quick Buy", "Quick Buy", "Auction");
    public final Option smallest = Option.number("Smallest Stack To Buy", 16, 1, 64, 1).when(() -> buyWith.value().equals("Auction"));
    public final Option maxCost = Option.edit("Max Batch Cost", "", 16);
    public final Option minPrice = Option.edit("Min Sell Price", "", 200);
    public final Option minProfit = Option.number("Min Profit (%)", 10, 0, 500, 1);
    public final Option undercut = Option.decimal("Undercut (%)", 1, 0, 50, .5);
    public final Option tooCheap = Option.choice("When Prices Are Too Low", "Wait", "Wait", "List At Minimum");
    public final Option ownItems = Option.toggle("Use Own Items", true);
    public final Option tableRange = Option.decimal("Table Range", 4.5, 1, 5, .1);
    public final Option rotationSpeed = Option.number("Rotation Speed", 90, 5, 180, 1);
    public final Option clickDelay = Option.range("Click Delay (ms)", 110, 190, 50, 1000, 10);
    public final Option commandDelay = Option.range("Command Delay (ms)", 900, 1400, 200, 10000, 50);
    public final Option refresh = Option.number("Price Refresh (s)", 90, 15, 900, 5);
    public final Option fullDelay = Option.range("Full Auction Delay (s)", 45, 75, 5, 900, 5);
    public final ItemSwitching switching;
    public final Module module;

    private enum Stage { PLAN, PRICE, BUY, QUICK_BUY, TABLE, CRAFT, SELL }
    /** The cheapest listing of an item, for one item. NaN when nobody sells it. */
    private record Quote(double unit, double highest, boolean own, long time) { }
    private record Listing(double total, int count) { }
    private record Purchase(String id, int count, Money price, boolean whole, int held, Money balance) { }
    private record Settlement(String id, double cost, Money balance, long at) { }
    private record Displaced(int hotbar, int slot, ItemStack stack) { }

    private final CostBook costs = new CostBook();
    private final Map<String, Quote> market = new HashMap<>();
    private final Map<String, Integer> reserved = new HashMap<>();
    private final ArrayDeque<Listing> listings = new ArrayDeque<>();
    private final Set<String> addedToQuickBuy = new HashSet<>();
    private final BulkCrafting crafting = new BulkCrafting(AutoSellerModule::plain);

    private Stage stage = Stage.PLAN;
    private int step, attempts, failures, craftedBefore;
    private long due, deadline, nextCommand, nextClick, fullUntil;
    private String subject = "", lastNotice = "";
    private boolean running, opened, partial;
    private double tax = .02;
    private TradeRecipe plan;
    private Step craftStep;
    private Purchase purchase;
    private Settlement settlement;
    private Displaced displaced;
    private Listing selling;
    private HotbarSwitches.Lease held;
    private LocalPlayer player;
    private ClientLevel world;
    private BlockPos table;

    public AutoSellerModule() {
        var options = new ArrayList<>(List.of(recipe, color, wood, customItem, customAmount, customGrid, batch, buyWith, smallest, maxCost,
                minPrice, minProfit, undercut, tooCheap, ownItems, tableRange, rotationSpeed, clickDelay, commandDelay, refresh, fullDelay));
        switching = new ItemSwitching(setting -> options.add(Option.legacy(setting)), "Basic");
        module = Modules.toggle("AutoSeller", "SMP", "Buys ingredients in the auction house, crafts them and sells the result", false,
                options.toArray(Option[]::new));
    }

    /** Other modules leave menus and the inventory alone while this runs. */
    public boolean busy() { return module.active() && running; }

    /** Prices are for one server, so nothing carries over. Buying never starts by itself after joining. */
    public void disconnected() {
        if (module.active()) module.enabled().set("Off");
        running = opened = false;
        costs.clear();
        market.clear();
        listings.clear();
        addedToQuickBuy.clear();
        settlement = null;
        displaced = null;
        reset();
    }

    public void onMessage(String message) {
        if (!busy() || stage != Stage.SELL) return;
        if (Money.tooManyListings(message)) {
            fullUntil = now() + InventoryAutomationModules.sample(fullDelay) * 1000;
            if (selling != null) notice("The auction house is full. Selling continues when a listing is gone.");
            plan(InventoryAutomationModules.sample(clickDelay));
        } else if (Money.listed(message) > 0) learnTax(Money.tax(message), Money.find(message));
    }

    private void learnTax(Money amount, Money price) {
        if (amount == null || price == null || price.value() <= 0) return;
        tax = Math.clamp(amount.value() / price.value(), 0, .9);
    }

    public void tick(Minecraft client) {
        if (!module.active() || !MovementSupport.playing(client) || client.gameMode == null || client.getConnection() == null) {
            if (running) stopRunning(client);
            return;
        }
        if (!running || player != client.player || world != client.level) {
            boolean first = !running;
            reset();
            running = true;
            opened = false;
            player = client.player;
            world = client.level;
            due = now() + 500;
            if (first) {
                failures = 0;
                fullUntil = 0;
                lastNotice = "";
                market.clear();
                reserved.clear();
                addedToQuickBuy.clear();
                if (!ownItems.on() && build() != null) {
                    for (Step part : plan.steps()) reserved.put(part.output(), count(part.output()));
                    for (String id : plan.bought()) reserved.put(id, count(id));
                }
            }
            return;
        }
        if (RewoundPitModule.reservesActions() || VibeFabric.MODULES.movement.elytraSwap.busy()) return;
        if (now() < due) return;
        switch (stage) {
            case PLAN -> decide(client);
            case PRICE -> price(client);
            case BUY -> buy(client);
            case QUICK_BUY -> quickBuy(client);
            case TABLE -> table(client);
            case CRAFT -> craft(client);
            case SELL -> sell(client);
        }
    }

    // Deciding

    private void decide(Minecraft client) {
        if (client.gui.screen() != null) {
            if (opened) closeOpened(client);
            pause(250);
            return;
        }
        opened = false;
        if (build() == null) {
            stop(client, "The recipe is not valid. Check the item names.");
            return;
        }
        if (settlement != null) {
            if (now() < settlement.at) return;
            settle(client);
        }
        costs.forgetMissing(this::count);
        String product = plan.product();
        int stock = held(product);
        if (stock > 0) {
            if (now() < fullUntil) return;
            if (stale(product)) {
                go(Stage.PRICE, product);
                return;
            }
            if (Double.isNaN(costs.unit(product))) for (String id : plan.bought()) if (Double.isNaN(cost(id))) {
                go(Stage.PRICE, id);
                return;
            }
            double unit = sellPrice();
            if (Double.isNaN(unit)) idle(noPriceReason());
            else {
                go(Stage.SELL, product);
                lastNotice = "";
            }
            return;
        }
        restoreDisplaced(client);
        if (findTable(client) == null) {
            notice("Stand next to a crafting table.");
            pause(1000);
            return;
        }
        int free = freeSlots();
        if (free < 2) {
            notice("The inventory is full.");
            pause(2000);
            return;
        }
        int goal = goal();
        var missing = plan.missing(goal, this::held);
        if (missing.isEmpty()) {
            go(Stage.TABLE, product);
            return;
        }
        if (stale(product)) {
            go(Stage.PRICE, product);
            return;
        }
        boolean quick = buyWith.value().equals("Quick Buy");
        for (String id : plan.bought()) {
            // Quick Buy shows its own prices. What is already owned only needs a price when its cost is unknown.
            if (missing.containsKey(id) ? !quick && stale(id) : Double.isNaN(cost(id))) {
                go(Stage.PRICE, id);
                return;
            }
        }
        if (quick) go(Stage.QUICK_BUY, "");
        else if (worthBuying(client, missing, 0)) go(Stage.BUY, missing.keySet().iterator().next());
    }

    /** Products that don't stack need a slot each, and one slot stays free for leftovers. */
    private int goal() {
        int space = (freeSlots() - 1) * AuctionScreens.item(plan.product()).getDefaultMaxStackSize();
        return Math.clamp(space, 1, batch.number());
    }

    /** Compares the whole purchase with the price the products can be sold for. */
    private boolean worthBuying(Minecraft client, Map<String, Integer> missing, double known) {
        double total = known, unit = plan.unitCost(id -> {
            Quote quote = market.get(id);
            return missing.containsKey(id) ? quote == null ? Double.NaN : quote.highest : cost(id);
        });
        if (known == 0) for (var part : missing.entrySet()) {
            Quote quote = market.get(part.getKey());
            total += quote == null ? Double.NaN : quote.highest * part.getValue();
        }
        if (Double.isNaN(unit) || Double.isNaN(total)) {
            idle("Nobody sells the ingredients right now.");
            return false;
        }
        double target = target();
        if (Double.isNaN(target)) {
            idle(noPriceReason());
            return false;
        }
        double lowest = lowest(unit);
        if (target < lowest) {
            idle(name(plan.product()) + " sells for " + Money.format(target) + " and has to bring " + Money.format(lowest) + ".");
            return false;
        }
        Money limit = Money.parse(maxCost.value()), balance = SidebarMoney.read(client);
        if (limit != null && total > limit.value()) {
            idle("A batch costs " + Money.format(total) + ", more than the limit.");
            return false;
        }
        if (balance != null && total > balance.max()) {
            idle("A batch costs " + Money.format(total) + " and you have " + Money.format(balance.value()) + ".");
            return false;
        }
        return true;
    }

    /** What the next product should be listed for, or NaN when it is better to wait. */
    private double sellPrice() {
        double target = target(), lowest = lowest(productCost());
        if (Double.isNaN(target) || Double.isNaN(lowest)) return Double.NaN;
        return target >= lowest ? target : tooCheap.value().equals("List At Minimum") ? lowest : Double.NaN;
    }

    private double target() {
        Quote quote = market.get(plan.product());
        if (quote == null || Double.isNaN(quote.unit)) return minimum() > 0 ? minimum() : Double.NaN;
        return quote.own ? quote.unit : quote.unit * (1 - undercut.decimal() / 100);
    }

    private String noPriceReason() {
        String name = name(plan.product());
        double target = target();
        return Double.isNaN(target) ? "Nobody sells " + name + ". Set a Min Sell Price to list it anyway."
                : name + " sells for " + Money.format(target) + ", which is too low.";
    }

    /** One amount for every product, or amounts for single items such as "white bed: 10K, chest: 2K". */
    private double minimum() {
        String text = minPrice.value();
        if (!text.contains(":")) {
            Money all = Money.parse(text);
            return all == null ? 0 : all.value();
        }
        for (String part : text.split("[;,](?!\\d)")) {
            String[] entry = part.split(":", 2);
            Money amount = entry.length < 2 ? null : Money.parse(entry[1]);
            if (amount != null && TradeRecipe.id(entry[0]).equals(plan.product())) return amount.value();
        }
        return 0;
    }

    private double cost(String id) {
        double paid = costs.unit(id);
        Quote quote = market.get(id);
        return Double.isNaN(paid) && quote != null ? quote.highest : paid;
    }

    private boolean stale(String id) {
        Quote quote = market.get(id);
        return quote == null || now() - quote.time > refresh.number() * 1000L;
    }

    private TradeRecipe build() {
        plan = null;
        String kind = TradeRecipe.id(wood.value()), planks = kind + "_planks";
        List<String> grid = switch (recipe.value()) {
            case "Bed" -> {
                String wool = TradeRecipe.id(color.value()) + "_wool";
                yield TradeRecipe.grid(wool, wool, wool, planks, planks, planks);
            }
            case "Straw Bed" -> TradeRecipe.grid("hay_block", "hay_block", "hay_block");
            case "Planks" -> TradeRecipe.grid(kind + "_log");
            case "Chest" -> TradeRecipe.grid(planks, planks, planks, planks, "", planks, planks, planks, planks);
            case "Bookshelf" -> TradeRecipe.grid(planks, planks, planks, "book", "book", "book", planks, planks, planks);
            default -> TradeRecipe.readGrid(customGrid.value());
        };
        if (grid == null) return null;
        String product = switch (recipe.value()) {
            case "Bed" -> TradeRecipe.id(color.value()) + "_bed";
            case "Straw Bed" -> "straw_bed";
            case "Planks" -> planks;
            case "Chest" -> "chest";
            case "Bookshelf" -> "bookshelf";
            default -> TradeRecipe.id(customItem.value());
        };
        int count = switch (recipe.value()) {
            case "Straw Bed", "Planks" -> 4;
            case "Custom" -> customAmount.number();
            default -> 1;
        };
        if (product.isEmpty() || grid.contains(product)) return null;
        var next = TradeRecipe.of(new Step(product, count, grid), kind);
        for (Step part : next.steps()) if (AuctionScreens.item(part.output()) == Items.AIR) return null;
        for (String id : next.bought()) if (AuctionScreens.item(id) == Items.AIR) return null;
        return plan = next;
    }

    // Prices

    private void price(Minecraft client) {
        ChestMenu menu = search(client, subject);
        if (menu == null) return;
        var offers = AuctionScreens.offers(menu, subject);
        if (!subject.equals(plan.product())) {
            // One cheap item says little about what a whole batch costs.
            var stacks = offers.stream().filter(offer -> offer.count() >= smallest.number()).toList();
            if (!stacks.isEmpty()) offers = stacks;
        }
        market.put(subject, quote(offers));
        plan(InventoryAutomationModules.sample(clickDelay));
    }

    /** Runs "/ah item" and returns the menu once it is sorted by the lowest price. */
    private ChestMenu search(Minecraft client, String id) {
        if (step == 0) {
            if (command(client, "ah " + AuctionScreens.searchName(id))) step = 1;
            return null;
        }
        ChestMenu menu = AuctionScreens.auction(client);
        if (menu == null) {
            expire("The auction house did not open.", client);
            return null;
        }
        if (step == 1) {
            // Listings can arrive in more than one packet.
            step = 2;
            pause(InventoryAutomationModules.sample(clickDelay) + 150);
            return null;
        }
        if (step == 2 && attempts < 4 && AuctionScreens.wrongOrder(menu)) {
            attempts++;
            click(client, menu, AuctionScreens.FILTER);
            pause(InventoryAutomationModules.sample(clickDelay) + 350);
            return null;
        }
        return menu;
    }

    private Quote quote(List<Offer> offers) {
        Offer best = offers.stream().min(Comparator.comparingDouble(Offer::unit)).orElse(null);
        if (best == null) return new Quote(Double.NaN, Double.NaN, false, now());
        // Your own listing is no competition, so it is matched instead of undercut.
        for (Listing own : listings) if (own.count == best.count() && best.price().shows(own.total))
            return new Quote(own.total / own.count, best.highestUnit(), true, now());
        return new Quote(best.unit(), best.highestUnit(), false, now());
    }

    // Buying

    private void buy(Minecraft client) {
        if (purchase != null) {
            awaitPurchase(client);
            return;
        }
        ChestMenu menu = search(client, subject);
        if (menu == null) return;
        var missing = plan.missing(goal(), this::held);
        Integer wanted = missing.get(subject);
        if (wanted == null) {
            plan(100);
            return;
        }
        int least = Math.min(wanted, smallest.number());
        var offers = AuctionScreens.offers(menu, subject);
        Offer best = offers.stream().filter(offer -> offer.count() >= least).min(Comparator.comparingDouble(Offer::unit)).orElse(null);
        if (best == null) {
            market.put(subject, new Quote(Double.NaN, Double.NaN, false, now()));
            idle("Nobody sells " + least + " " + name(subject) + " at once.");
            return;
        }
        market.put(subject, new Quote(best.unit(), best.highestUnit(), false, now()));
        if (!worthBuying(client, missing, 0)) return;
        Money balance = SidebarMoney.read(client);
        if (balance != null && best.price().value() > balance.max()) {
            idle("Not enough money for " + best.count() + " " + name(subject) + ".");
            return;
        }
        purchase(client, menu, best, true);
    }

    private void purchase(Minecraft client, ChestMenu menu, Offer offer, boolean whole) {
        purchase = new Purchase(subject, offer.count(), offer.price(), whole, count(subject), SidebarMoney.read(client));
        partial = false;
        attempts = 0;
        click(client, menu, offer.slot());
        deadline = now() + TIMEOUT;
        pause(InventoryAutomationModules.sample(clickDelay));
    }

    /** A click may buy at once or ask again in a menu or dialog. The items in the inventory decide when it is done. */
    private void awaitPurchase(Minecraft client) {
        int gained = count(purchase.id) - purchase.held;
        if (gained > 0 && (gained >= purchase.count || partial)) {
            double paid = purchase.price.max() * (purchase.whole ? 1 : gained / (double)purchase.count);
            costs.add(purchase.id, gained, paid, purchase.held);
            settlement = new Settlement(purchase.id, paid, purchase.balance, now() + 1500);
            failures = 0;
            lastNotice = "";
            plan(InventoryAutomationModules.sample(clickDelay));
            return;
        }
        if (gained > 0) {
            partial = true;
            pause(700);
            return;
        }
        if (now() > deadline) {
            market.remove(purchase.id);
            failed(client, name(purchase.id) + " could not be bought.");
            return;
        }
        if (attempts > 0) return;
        ChestMenu menu = AuctionScreens.menu(client, title -> !title.startsWith("Auction") && !title.equals("Quick Buy"));
        Dialog dialog = AuctionScreens.dialog(client);
        if (menu != null) {
            int button = AuctionScreens.confirmButton(menu, purchase.id, purchase.price.max());
            if (button < 0) return;
            click(client, menu, button);
        } else if (dialog != null) {
            var item = AuctionScreens.item(dialog);
            Money price = Money.find(AuctionScreens.text(dialog));
            var button = AuctionScreens.button(dialog, AuctionScreens::accepts);
            if (button == null || item == null || item.item().create().getItem() != AuctionScreens.item(purchase.id)
                    || price != null && price.value() > purchase.price.max()) return;
            AuctionScreens.press(client, button, Map.of());
        } else return;
        attempts++;
        pause(InventoryAutomationModules.sample(clickDelay));
    }

    /** The scoreboard shows when a purchase cost more than its listing said. */
    private void settle(Minecraft client) {
        Money after = SidebarMoney.read(client);
        if (after != null && settlement.balance != null)
            costs.raise(settlement.id, settlement.balance.value() - after.max() - settlement.cost, count(settlement.id));
        settlement = null;
    }

    private void quickBuy(Minecraft client) {
        if (purchase != null) {
            awaitPurchase(client);
            return;
        }
        if (step == 0) {
            if (command(client, "ah")) step = 1;
            return;
        }
        if (step >= 10) {
            addToQuickBuy(client);
            return;
        }
        ChestMenu menu = AuctionScreens.quickBuy(client);
        if (menu == null) {
            ChestMenu auction = AuctionScreens.auction(client);
            int button = auction == null ? -1 : AuctionScreens.named(auction, "Quick Buy");
            if (step == 1 && button >= 0) {
                click(client, auction, button);
                step = 2;
                pause(InventoryAutomationModules.sample(clickDelay));
            } else expire("Quick Buy did not open.", client);
            return;
        }
        if (step < 3) {
            step = 3;
            pause(InventoryAutomationModules.sample(clickDelay) + 250);
            return;
        }
        var missing = plan.missing(goal(), this::held);
        if (missing.isEmpty()) {
            plan(100);
            return;
        }
        double total = 0;
        Offer first = null;
        String firstId = null;
        for (var part : missing.entrySet()) {
            Offer offer = AuctionScreens.offers(menu, part.getKey()).stream().min(Comparator.comparingDouble(Offer::unit)).orElse(null);
            if (offer == null) {
                subject = part.getKey();
                int empty = AuctionScreens.named(menu, "Empty");
                if (empty < 0 || !addedToQuickBuy.add(subject)) {
                    stop(client, "Add " + name(subject) + " to Quick Buy in the auction house.");
                    return;
                }
                click(client, menu, empty);
                step = 10;
                deadline = now() + TIMEOUT;
                pause(InventoryAutomationModules.sample(clickDelay));
                return;
            }
            market.put(part.getKey(), new Quote(offer.unit(), offer.highestUnit(), false, now()));
            total += offer.price().max() * Math.ceilDiv(part.getValue(), offer.count());
            if (first == null) {
                first = offer;
                firstId = part.getKey();
            }
        }
        if (!worthBuying(client, missing, total)) return;
        subject = firstId;
        purchase(client, menu, first, false);
    }

    /** Fills in the two dialogs behind an empty Quick Buy slot. */
    private void addToQuickBuy(Minecraft client) {
        Dialog dialog = AuctionScreens.dialog(client);
        String title = dialog == null ? "" : AuctionScreens.title(dialog), name = AuctionScreens.searchName(subject);
        if (step <= 11 && title.startsWith("Choose Item")) {
            var result = AuctionScreens.result(dialog, name);
            var search = AuctionScreens.button(dialog, "Search"::equalsIgnoreCase);
            if (result != null) {
                AuctionScreens.press(client, result, Map.of("search", name));
                step = 12;
            } else if (step == 10 && search != null) {
                AuctionScreens.press(client, search, Map.of("search", name));
                step = 11;
            } else {
                expire(name(subject) + " was not found for Quick Buy.", client);
                return;
            }
            deadline = now() + TIMEOUT;
            pause(InventoryAutomationModules.sample(clickDelay) + 150);
        } else if (step == 12 && title.startsWith("How many")) {
            var add = AuctionScreens.button(dialog, "Add to Quick Buy"::equalsIgnoreCase);
            var item = AuctionScreens.item(dialog);
            var wanted = AuctionScreens.item(subject);
            if (add == null || item == null || item.item().create().getItem() != wanted) {
                expire(name(subject) + " could not be added to Quick Buy.", client);
                return;
            }
            AuctionScreens.press(client, add, Map.of("amount", Integer.toString(Math.min(STACK, wanted.getDefaultMaxStackSize()))));
            plan(600);
        } else expire(name(subject) + " could not be added to Quick Buy.", client);
    }

    // Crafting

    /** Turns toward the table. The click follows once the server has the rotation. */
    public void prepare(Minecraft client) {
        table = null;
        if (!busy() || stage != Stage.TABLE || now() < nextClick || !canUseTable(client) || MoveFix.hasOtherRotationOwner(OWNER)) {
            MoveFix.release(OWNER);
            return;
        }
        Vec3 aim = findTable(client);
        if (aim == null) {
            MoveFix.release(OWNER);
            return;
        }
        var current = MoveFix.angles(client.player);
        float[] wanted = CombatSupport.rotationsTo(client.player.getEyePosition(), aim);
        float limit = rotationSpeed.number();
        if (!MoveFix.requestFallback(client.player, OWNER,
                current.yaw() + Math.clamp(RotationMath.difference(wanted[0], current.yaw()), -limit, limit),
                current.pitch() + Math.clamp(wanted[1] - current.pitch(), -limit, limit))) table = null;
    }

    /** Clicks during input handling with the rotation from the previous movement packet. */
    public void input(Minecraft client) {
        BlockPos pos = table;
        table = null;
        if (pos == null || world != client.level || stage != Stage.TABLE || !MoveFix.ownsRotation(OWNER) || !canUseTable(client)) return;
        var sent = (LocalPlayerRotationAccess)client.player;
        Vec3 eyes = client.player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(sent.vibe$lastSentPitch(), sent.vibe$lastSentYaw());
        BlockHitResult hit = trace(client, pos, eyes, eyes.add(look.scale(reach(client.player))));
        if (hit == null) return;
        NativeInput.withSentRotation(client.player, () -> NativeInput.use(client, client.player, InteractionHand.MAIN_HAND, hit));
        MoveFix.release(OWNER);
        opened = true;
        // Click again when the table did not open.
        nextClick = now() + 1500;
    }

    private boolean canUseTable(Minecraft client) {
        LocalPlayer player = client.player;
        var modules = VibeFabric.MODULES;
        return MovementSupport.playing(client) && client.gui.screen() == null && client.gameMode != null && client.getCameraEntity() == player
                && !VibeFabric.CAMERA.flying() && player.containerMenu == player.inventoryMenu && !player.isPassenger()
                && !player.isUsingItem() && !player.isHandsBusy() && !player.isSecondaryUseActive()
                && !client.options.keyAttack.isDown() && !client.options.keyUse.isDown() && !client.gameMode.isDestroying()
                && !RewoundPitModule.reservesActions() && !modules.movement.elytraSwap.busy() && !modules.ownsMining(client)
                && !modules.world.scaffoldAndBlockIn.scaffold.active();
    }

    private Vec3 findTable(Minecraft client) {
        LocalPlayer player = client.player;
        Vec3 eyes = player.getEyePosition(), aim = null;
        double range = reach(player), nearest = range * range;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(eyes.subtract(range, range, range)),
                BlockPos.containing(eyes.add(range, range, range)))) {
            if (!client.level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) continue;
            Vec3 point = aimPoint(client, pos, eyes);
            if (point == null || eyes.distanceToSqr(point) > nearest) continue;
            nearest = eyes.distanceToSqr(point);
            aim = point;
            table = pos.immutable();
        }
        return aim;
    }

    private static Vec3 aimPoint(Minecraft client, BlockPos pos, Vec3 eyes) {
        Vec3 center = Vec3.atCenterOf(pos);
        var hit = trace(client, pos, eyes, center);
        if (hit != null) return hit.getLocation();
        for (Direction side : Direction.values()) {
            hit = trace(client, pos, eyes, center.add(side.getStepX() * .4, side.getStepY() * .4, side.getStepZ() * .4));
            if (hit != null) return hit.getLocation();
        }
        return null;
    }

    private static BlockHitResult trace(Minecraft client, BlockPos pos, Vec3 eyes, Vec3 end) {
        var hit = client.level.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
    }

    private double reach(LocalPlayer player) { return Math.min(tableRange.decimal(), player.blockInteractionRange()); }

    private void table(Minecraft client) {
        if (client.gui.screen() instanceof CraftingScreen screen && client.player.containerMenu == screen.getMenu()) {
            stage = Stage.CRAFT;
            craftStep = null;
            crafting.clear();
            opened = true;
            pause(InventoryAutomationModules.sample(clickDelay) + 150);
        } else if (client.gui.screen() == null && now() > deadline) plan(500);
    }

    private void craft(Minecraft client) {
        if (!(client.gui.screen() instanceof CraftingScreen) || !(client.player.containerMenu instanceof CraftingMenu menu)) {
            plan(500);
            return;
        }
        if (!crafting.idle()) {
            var status = crafting.tick(client, menu);
            pause(InventoryAutomationModules.sample(clickDelay));
            if (status == BulkCrafting.Status.FAILED) {
                craftStep = null;
                failed(client, "The crafting table did not accept the recipe.");
            } else if (status == BulkCrafting.Status.DONE && craftStep != null) {
                int made = count(craftStep.output()) - craftedBefore;
                if (made > 0) {
                    costs.craft(craftStep, made, craftedBefore, this::cost);
                    failures = 0;
                }
                craftStep = null;
            }
            return;
        }
        var next = plan.next(goal(), this::held);
        int limit = next == null ? 0 : craftLimit(next.step());
        if (limit <= 0) {
            plan(InventoryAutomationModules.sample(clickDelay));
            return;
        }
        craftStep = next.step();
        craftedBefore = count(craftStep.output());
        crafting.start(new TradeRecipe.Work(craftStep, Math.min(limit, next.crafts())));
    }

    /** One stack for each cell, and never more than the inventory can take. */
    private int craftLimit(Step next) {
        int limit = STACK;
        for (String id : next.ingredients().keySet()) limit = Math.min(limit, AuctionScreens.item(id).getDefaultMaxStackSize());
        return Math.min(limit, (freeSlots() - 1) * AuctionScreens.item(next.output()).getDefaultMaxStackSize() / next.count());
    }

    // Selling

    private void sell(Minecraft client) {
        if (step == 0) {
            if (client.gui.screen() != null) {
                pause(250);
                return;
            }
            int slot = productSlot(client);
            if (slot < 0) {
                plan(100);
                return;
            }
            if (slot > 8) {
                moveToHotbar(client, slot);
                pause(InventoryAutomationModules.sample(clickDelay));
                return;
            }
            if (held == null || !held.valid() || held.slot() != slot) {
                if (held != null) held.close();
                held = HotbarSwitches.acquire(client, switching, slot);
                pause(InventoryAutomationModules.sample(clickDelay));
                return;
            }
            if (now() < nextCommand) return;
            double unit = sellPrice();
            if (Double.isNaN(unit)) {
                plan(100);
                return;
            }
            int count = client.player.getInventory().getItem(slot).getCount();
            long total = Math.max(1, listPrice(unit, count));
            selling = new Listing(total, count);
            if (command(client, "ah sell " + total)) step = 1;
            return;
        }
        ItemStack stack = held == null ? ItemStack.EMPTY : client.player.getInventory().getItem(held.slot());
        if (!stack.is(AuctionScreens.item(plan.product())) || stack.getCount() < selling.count) {
            listings.addFirst(selling);
            if (listings.size() > 64) listings.removeLast();
            failures = 0;
            plan(InventoryAutomationModules.sample(clickDelay));
            return;
        }
        Dialog dialog = AuctionScreens.dialog(client);
        if (step == 1 && dialog != null && AuctionScreens.title(dialog).startsWith("Are you sure you want to sell")) {
            step = 2;
            pause(InventoryAutomationModules.sample(clickDelay));
        } else if (step == 2 && dialog != null) {
            confirmSale(client, dialog);
        } else expire(name(plan.product()) + " could not be listed.", client);
    }

    /** What one product cost to make, including the ingredients that were already there. */
    private double productCost() {
        double cost = costs.unit(plan.product());
        return Double.isNaN(cost) ? plan.unitCost(this::cost) : cost;
    }

    private double lowest(double cost) { return Math.max(CostBook.floor(cost, minProfit.number() / 100.0, tax), minimum()); }

    /** Whole amounts only. The minimum is rounded up, a market price down. */
    private long listPrice(double unit, int count) {
        return Math.max((long)Math.ceil(lowest(productCost()) * count - 1e-6), (long)Math.floor(unit * count + 1e-6));
    }

    private void confirmSale(Minecraft client, Dialog dialog) {
        var body = AuctionScreens.item(dialog);
        String text = AuctionScreens.text(dialog);
        Money price = Money.find(text), fee = Money.tax(text);
        boolean same = body != null && body.item().create().is(AuctionScreens.item(plan.product())) && body.item().count() == selling.count
                && price != null && price.shows(selling.total);
        boolean loss = fee != null && selling.total - fee.value() < productCost() * selling.count - 1;
        learnTax(fee, price);
        var button = AuctionScreens.button(dialog, (same && !loss ? "Yes" : "No")::equalsIgnoreCase);
        if (button == null) {
            failed(client, "The sale dialog has changed.");
            return;
        }
        AuctionScreens.press(client, button, Map.of());
        if (!same) failed(client, "The sale dialog showed another item or price.");
        else if (loss) plan(500);
        else {
            step = 3;
            deadline = now() + TIMEOUT;
        }
    }

    private int productSlot(Minecraft client) {
        var inventory = client.player.getInventory();
        var item = AuctionScreens.item(plan.product());
        for (int i = 0; i < 36; i++) if (inventory.getItem(i).is(item) && plain(inventory.getItem(i))) return i;
        return -1;
    }

    private void moveToHotbar(Minecraft client, int slot) {
        var inventory = client.player.getInventory();
        int target = inventory.getSelectedSlot();
        for (int i = 0; i < 9; i++) if (inventory.getItem(i).isEmpty()) {
            target = i;
            break;
        }
        ItemStack replaced = inventory.getItem(target);
        if (!replaced.isEmpty() && displaced == null) displaced = new Displaced(target, slot, replaced.copy());
        client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId, slot, target, ContainerInput.SWAP, client.player);
    }

    /** Puts the item back that had to leave the hotbar for selling. */
    private void restoreDisplaced(Minecraft client) {
        if (displaced == null) return;
        var inventory = client.player.getInventory();
        if (inventory.getItem(displaced.hotbar).isEmpty() && ItemStack.matches(inventory.getItem(displaced.slot), displaced.stack))
            client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId, displaced.slot, displaced.hotbar, ContainerInput.SWAP, client.player);
        displaced = null;
    }

    // Shared steps

    private boolean command(Minecraft client, String command) {
        if (client.gui.screen() != null) {
            pause(250);
            return false;
        }
        if (now() < nextCommand) return false;
        client.getConnection().sendCommand(command);
        nextCommand = now() + InventoryAutomationModules.sample(commandDelay);
        deadline = now() + TIMEOUT;
        opened = true;
        pause(150);
        return true;
    }

    private static void click(Minecraft client, ChestMenu menu, int slot) {
        client.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, client.player);
    }

    private void closeOpened(Minecraft client) {
        if (client.gui.screen() instanceof ContainerScreen || client.gui.screen() instanceof CraftingScreen) client.player.closeContainer();
        else if (client.gui.screen() instanceof DialogScreen<?> screen) {
            var cancel = AuctionScreens.button(AuctionScreens.dialog(client), label -> label.equalsIgnoreCase("No") || label.equalsIgnoreCase("Cancel"));
            if (cancel != null) AuctionScreens.press(client, cancel, Map.of());
            if (client.gui.screen() == screen) screen.onClose();
        }
        opened = false;
    }

    private void go(Stage next, String about) {
        stage = next;
        subject = about;
        step = attempts = 0;
        purchase = null;
        selling = null;
        deadline = now() + TIMEOUT;
    }

    private void plan(long delay) {
        if (stage == Stage.SELL && held != null) {
            held.close();
            held = null;
        }
        go(Stage.PLAN, "");
        pause(delay);
    }

    private void expire(String problem, Minecraft client) { if (now() > deadline) failed(client, problem); }

    private void failed(Minecraft client, String problem) {
        if (++failures >= MAX_FAILURES) stop(client, problem);
        else plan(1000L * failures);
    }

    /** Waits until the prices are checked again. */
    private void idle(String reason) {
        notice(reason);
        plan(refresh.number() * 1000L + 100);
        // The menu that led here is closed right away instead of after the wait.
        var client = Minecraft.getInstance();
        if (opened && client.gui.screen() != null) closeOpened(client);
    }

    private void notice(String detail) {
        if (detail.equals(lastNotice)) return;
        lastNotice = detail;
        VibeFabric.HUD.notice(OWNER, module.name(), detail);
    }

    private void stop(Minecraft client, String reason) {
        notice(reason);
        dev.vibe.fabric.command.FabricCommands.say(module.name() + " stopped. " + reason);
        stopRunning(client);
        module.enabled().set("Off");
        VibeFabric.saveSettings();
    }

    private void stopRunning(Minecraft client) {
        if (client.player != null && client.player == player) {
            if (opened && client.gui.screen() != null) closeOpened(client);
            if (client.player.containerMenu == client.player.inventoryMenu && client.gameMode != null) restoreDisplaced(client);
        }
        running = opened = false;
        reset();
    }

    private void reset() {
        if (held != null) held.close();
        held = null;
        MoveFix.release(OWNER);
        go(Stage.PLAN, "");
        due = 0;
    }

    private void pause(long millis) { due = now() + millis; }

    private int count(String id) {
        var item = AuctionScreens.item(id);
        var inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < 36; i++) if (inventory.getItem(i).is(item) && plain(inventory.getItem(i))) total += inventory.getItem(i).getCount();
        return total;
    }

    private int held(String id) { return Math.max(0, count(id) - reserved.getOrDefault(id, 0)); }

    private int freeSlots() {
        int free = 0;
        for (int i = 0; i < 36; i++) if (player.getInventory().getItem(i).isEmpty()) free++;
        return free;
    }

    /** Renamed or enchanted items are never used or sold. */
    private static boolean plain(ItemStack stack) { return !stack.has(DataComponents.CUSTOM_NAME) && !stack.isEnchanted(); }
    private static String name(String id) { return new ItemStack(AuctionScreens.item(id)).getHoverName().getString(); }
    private static long now() { return System.nanoTime() / 1_000_000L; }
}
