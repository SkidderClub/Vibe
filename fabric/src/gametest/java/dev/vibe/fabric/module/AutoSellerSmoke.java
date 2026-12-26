package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Runs AutoSeller through whole rounds on a copy of the server's auction house. */
public final class AutoSellerSmoke {
    private AutoSellerSmoke() { }

    public static void verify(ClientGameTestContext context) {
        FakeAuction.register();
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            var server = session.getServer();
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
            server.runCommand("gamemode survival @a");
            server.runCommand("tp @a 0.5 -60 0.5 180 10");
            server.runCommand("setblock 2 -60 2 minecraft:crafting_table");
            context.waitFor(c -> c.level.getBlockState(new BlockPos(2, -60, 2)).is(Blocks.CRAFTING_TABLE) && c.player.onGround(), 100);
            context.runOnClient(c -> {
                VibeFabric.MODULES.correction.set("Silent");
                var seller = VibeFabric.MODULES.autoSeller;
                seller.colors.set("White");
                seller.woods.set("Oak");
                seller.clickDelay.set("50;60");
                seller.commandDelay.set("200;250");
                // Both would ruin a sale if they touched its menus.
                VibeFabric.MODULES.world.inventory.csTitleCheck.set("Off");
                VibeFabric.MODULES.world.inventory.csSmart.set("Off");
                VibeFabric.MODULES.world.inventory.chestStealer.enabled().set("On");
                VibeFabric.MODULES.world.inventory.inventoryManager.enabled().set("On");
                var hud = VibeFabric.HUD.toJson();
                hud.getAsJsonObject("hud.money_graph").addProperty("shown", true);
                VibeFabric.HUD.fromJson(hud);
            });
            quickBuy(context, server);
            listings(context, server);
            prices(context, server);
            colors(context, server);
        }
    }

    private static ServerPlayer self(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

    private static void market(TestServerContext server, double money, double bed) {
        server.runCommand("clear @a");
        server.runOnServer(s -> {
            FakeAuction.reset(self(s), money);
            // Another colour and another log are cheaper, and a few single items look like a bargain.
            FakeAuction.offer(AuctionScreens.item("green_bed"), 1, bed * .4);
            FakeAuction.offer(Items.STRIPPED_OAK_LOG, 64, 900);
            FakeAuction.offer(wool(), 1, 700);
            FakeAuction.offer(wool(), 64, 69_345);
            FakeAuction.offer(wool(), 64, 71_000);
            FakeAuction.offer(wool(), 16, 17_500);
            FakeAuction.offer(Items.OAK_LOG, 64, 32_345);
            FakeAuction.offer(Items.OAK_LOG, 16, 9_100);
            FakeAuction.offer(bed(), 1, bed * 1.06);
            FakeAuction.offer(bed(), 1, bed);
        });
    }

    private static net.minecraft.world.item.Item wool() { return AuctionScreens.item("white_wool"); }
    private static net.minecraft.world.item.Item bed() { return AuctionScreens.item("white_bed"); }

    private static void await(ClientGameTestContext context, TestServerContext server, String what, int limit,
                              java.util.function.Predicate<MinecraftServer> done) {
        for (int ticks = 0; !server.computeOnServer(done::test); ticks += 5) {
            context.waitTicks(5);
            if (ticks > limit) {
                context.takeScreenshot("auto-seller-stuck");
                String state = server.computeOnServer(s -> FakeAuction.sales.size() + " sales, balance " + FakeAuction.balance + ", "
                        + self(s).getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).toList() + ", "
                        + FakeAuction.log.subList(Math.max(0, FakeAuction.log.size() - 25), FakeAuction.log.size()));
                throw new AssertionError("AutoSeller did not " + what + ": " + state);
            }
        }
    }

    private static void quickBuy(ClientGameTestContext context, TestServerContext server) {
        market(server, 1_250_000, 13_149);
        server.runOnServer(s -> {
            FakeAuction.confirmSale = true;
            FakeAuction.limit = 17;
        });
        context.waitTicks(10);
        context.runOnClient(c -> VibeFabric.MODULES.autoSeller.module.enabled().set("On"));
        boolean[] pictured = {false};
        for (int i = 0; i < 400 && !pictured[0]; i++) {
            context.waitTicks(1);
            pictured[0] = context.computeOnClient(c -> c.player.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu menu
                    && menu.getSlot(0).getItem().is(bed()));
        }
        if (pictured[0]) context.takeScreenshot("auto-seller-crafting");
        await(context, server, "sell the first batch", 2400, s -> FakeAuction.sales.size() >= 16);
        context.takeScreenshot("auto-seller-money-graph");
        server.runOnServer(s -> {
            // 64 wool and 64 logs were bought, 48 and 12 of them are in the beds.
            double cost = (69_345 * 48 / 64.0 + 32_345 * 12 / 64.0) * 1.004 / 16;
            for (var sale : FakeAuction.sales) {
                if (sale.item() != bed() || sale.count() != 1) throw new AssertionError("Sold " + sale);
                if (sale.price() * .98 < cost * 1.1 || sale.price() >= 13_149 || sale.price() < 12_800)
                    throw new AssertionError("Sold for " + sale.price() + " at a cost of " + cost);
            }
            if (FakeAuction.quickBuy.size() != 2) throw new AssertionError("Quick Buy holds " + FakeAuction.quickBuy);
        });
        await(context, server, "reach the listing limit", 2400, s -> FakeAuction.sales.size() == 17);
        context.waitTicks(80);
        server.runOnServer(s -> {
            long tries = FakeAuction.log.stream().filter(line -> line.startsWith("/ah sell")).count();
            if (tries > 18) throw new AssertionError("Kept trying to sell in a full auction house: " + tries);
            if (self(s).getInventory().countItem(bed()) < 5) throw new AssertionError("Lost beds in the full auction house");
        });
        finish(context, "Basic");
        VibeFabric.LOGGER.info("AutoSeller bought with Quick Buy, crafted, sold 17 beds and paused at the limit");
    }

    /** Listings with a confirmation menu, a hotbar without space and Silent switching. */
    private static void listings(ClientGameTestContext context, TestServerContext server) {
        market(server, 400_000, 13_149);
        server.runOnServer(s -> FakeAuction.confirmPurchase = true);
        for (int i = 0; i < 9; i++) server.runCommand("item replace entity @a hotbar." + i + " with minecraft:stone " + (i + 1));
        context.waitFor(c -> c.player.getInventory().getItem(8).getCount() == 9, 60);
        context.runOnClient(c -> {
            var seller = VibeFabric.MODULES.autoSeller;
            seller.buyWith.set("Auction");
            seller.batch.set("6");
            seller.smallest.set("16");
            seller.maxCost.set("40K");
            seller.switching.mode.setValue("Silent");
            seller.module.enabled().set("On");
        });
        await(context, server, "sell beds from listings", 3000, s -> FakeAuction.sales.size() >= 6);
        server.runOnServer(s -> {
            if (FakeAuction.market.stream().noneMatch(entry -> entry.item() == wool() && entry.count() == 1))
                throw new AssertionError("Bought a single wool instead of a stack");
            if (FakeAuction.market.stream().noneMatch(entry -> entry.item() == Items.STRIPPED_OAK_LOG)) throw new AssertionError("Bought stripped logs");
        });
        context.runOnClient(c -> VibeFabric.MODULES.autoSeller.module.enabled().set("Off"));
        context.waitTicks(20);
        server.runOnServer(s -> {
            for (int i = 0; i < 9; i++) {
                ItemStack stack = self(s).getInventory().getItem(i);
                if (!stack.is(Items.STONE) || stack.getCount() != i + 1) throw new AssertionError("Hotbar slot " + i + " holds " + stack);
            }
        });
        finish(context, "Silent");
        VibeFabric.LOGGER.info("AutoSeller bought listings, crafted and sold with a full hotbar");
    }

    private static void prices(ClientGameTestContext context, TestServerContext server) {
        // Beds sell for less than their ingredients cost, so nothing may be bought.
        market(server, 400_000, 3_300);
        context.runOnClient(c -> {
            var seller = VibeFabric.MODULES.autoSeller;
            seller.buyWith.set("Quick Buy");
            seller.maxCost.set("");
            seller.refresh.set("15");
            seller.module.enabled().set("On");
        });
        await(context, server, "check the prices", 1200, s -> FakeAuction.quickBuy.size() == 2);
        context.waitTicks(400);
        server.runOnServer(s -> {
            if (FakeAuction.spent > 0 || !FakeAuction.sales.isEmpty()) throw new AssertionError("Bought at a loss for " + FakeAuction.spent);
        });
        context.runOnClient(c -> {
            if (!VibeFabric.MODULES.autoSeller.module.active() || c.gui.screen() != null) throw new AssertionError("AutoSeller isn't waiting for better prices");
            VibeFabric.MODULES.autoSeller.module.enabled().set("Off");
        });
        // Beds that are already there keep to the minimum too.
        server.runCommand("give @a minecraft:white_bed 2");
        context.waitFor(c -> c.player.getInventory().countItem(bed()) == 2, 60);
        context.runOnClient(c -> VibeFabric.MODULES.autoSeller.module.enabled().set("On"));
        context.waitTicks(300);
        server.runOnServer(s -> {
            if (!FakeAuction.sales.isEmpty()) throw new AssertionError("Sold below cost: " + FakeAuction.sales);
        });
        context.runOnClient(c -> {
            var seller = VibeFabric.MODULES.autoSeller;
            seller.module.enabled().set("Off");
            seller.tooCheap.set("List At Minimum");
            seller.minPrice.set("chest: 90K, white bed: 11K");
        });
        context.waitTicks(3);
        context.runOnClient(c -> VibeFabric.MODULES.autoSeller.module.enabled().set("On"));
        await(context, server, "list at the minimum", 1200, s -> FakeAuction.sales.size() == 2);
        server.runOnServer(s -> {
            if (!FakeAuction.sales.stream().allMatch(sale -> sale.price() == 11_000)) throw new AssertionError("Minimum ignored: " + FakeAuction.sales);
            if (FakeAuction.spent > 0) throw new AssertionError("Bought at a loss");
        });
        finish(context, "Silent");
        VibeFabric.LOGGER.info("AutoSeller waited while prices were too low and kept to the minimum price");
    }

    /** Every color and wood is for sale. The cheapest pair is taken unless its bed brings too little. */
    private static void colors(ClientGameTestContext context, TestServerContext server) {
        for (String way : List.of("Quick Buy", "Auction", "Best Profit")) {
            server.runCommand("clear @a");
            server.runOnServer(s -> {
                FakeAuction.reset(self(s), 900_000);
                FakeAuction.confirmPurchase = true;
                // Cheap beds of one color push the others to a later page.
                for (int i = 0; i < 50; i++) FakeAuction.offer(AuctionScreens.item("brown_bed"), 1, 900 + i);
                for (String color : VibeFabric.MODULES.autoSeller.colors.choices()) {
                    String id = dev.vibe.auction.TradeRecipe.id(color);
                    double wool = switch (id) { case "lime" -> 30_000; case "brown" -> 20_000; case "pink" -> 60_000; default -> 69_000; };
                    FakeAuction.offer(AuctionScreens.item(id + "_wool"), 1, 300);
                    FakeAuction.offer(AuctionScreens.item(id + "_wool"), 64, wool);
                    if (!id.equals("brown")) FakeAuction.offer(AuctionScreens.item(id + "_bed"), 1, id.equals("pink") ? 30_000 : 13_000);
                }
                for (String wood : VibeFabric.MODULES.autoSeller.woods.choices()) {
                    String id = dev.vibe.auction.TradeRecipe.id(wood);
                    FakeAuction.offer(AuctionScreens.item(id + "_log"), 64, id.equals("birch") ? 15_000 : 32_000);
                }
            });
            context.runOnClient(c -> {
                var seller = VibeFabric.MODULES.autoSeller;
                seller.colors.set(String.join(",", seller.colors.choices()));
                seller.woods.set(String.join(",", seller.woods.choices()));
                seller.chooseBy.set(way.equals("Best Profit") ? way : "Cheapest Ingredients");
                seller.buyWith.set(way.equals("Auction") ? way : "Quick Buy");
                seller.tooCheap.set("Wait");
                seller.minPrice.set("");
                seller.refresh.set("90");
                seller.batch.set("6");
                if (seller.colors.choices().stream().filter(seller.colors::selected).count() != 16) throw new AssertionError("Colors: " + seller.colors.value());
                seller.module.enabled().set("On");
            });
            await(context, server, "choose a color with " + way, 6000, s -> FakeAuction.sales.size() >= 6);
            var wanted = AuctionScreens.item(way.equals("Best Profit") ? "pink_bed" : "lime_bed");
            server.runOnServer(s -> {
                if (!FakeAuction.sales.stream().allMatch(sale -> sale.item() == wanted)) throw new AssertionError(way + " sold " + FakeAuction.sales);
                var stacks = self(s).getInventory().getNonEquipmentItems();
                if (stacks.stream().noneMatch(stack -> stack.is(AuctionScreens.item("birch_log")))) throw new AssertionError(way + " did not use birch: " + stacks);
                if (way.equals("Quick Buy") && FakeAuction.quickBuy.size() != 26) throw new AssertionError("Quick Buy holds " + FakeAuction.quickBuy);
                VibeFabric.LOGGER.info("AutoSeller chose {} with {} after {} searches", wanted, way,
                        FakeAuction.log.stream().filter(line -> line.startsWith("/ah ") && !line.startsWith("/ah sell")).count());
            });
            finish(context, "Silent");
        }
    }

    private static void finish(ClientGameTestContext context, String mode) {
        context.runOnClient(c -> VibeFabric.MODULES.autoSeller.module.enabled().set("Off"));
        context.waitTicks(10);
        context.runOnClient(c -> {
            if (c.gui.screen() != null) throw new AssertionError("AutoSeller left " + c.gui.screen() + " open");
            if (c.player.getInventory().getSelectedSlot() != 0) throw new AssertionError(mode + " switching kept another slot");
            if (Math.abs(net.minecraft.util.Mth.wrapDegrees(c.player.getYRot() - 180)) > .01) throw new AssertionError("AutoSeller moved the camera to " + c.player.getYRot() + " " + c.player.getXRot());
        });
    }
}
