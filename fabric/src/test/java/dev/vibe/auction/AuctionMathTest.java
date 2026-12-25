package dev.vibe.auction;

import dev.vibe.auction.TradeRecipe.Step;
import dev.vibe.hud.MoneyHistory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class AuctionMathTest {
    private static final Step BED = new Step("white_bed", 1, TradeRecipe.readGrid("white_wool white_wool white_wool / oak_planks oak_planks oak_planks"));

    @Test public void pricesAreReadAsTheServerPrintsThem() {
        assertEquals(new Money(48, 48), Money.find("$ 48"));
        assertEquals(13_100, Money.find("$ 13.1K").value(), .01);
        assertEquals(13_200, Money.find("$ 13.1K").max(), .01);
        assertEquals(69_300, Money.find("~$ 69.3K").value(), .01);
        assertEquals(204_100, Money.find("$ 204K").max(), .01);
        assertEquals(1_250_000, Money.find("§a$§f 1.25M").value(), .01);
        assertNull(Money.find("Time Left:"));
        String listed = "You listed 1 Oak Planks for $ 10K (+$ 200 tax)";
        assertEquals(1, Money.listed(listed));
        assertEquals(10_000, Money.find(listed).value(), 0);
        assertEquals(200, Money.tax(listed).value(), 0);
        assertEquals(4, Money.tax("$ 200 (+$ 4 tax)").value(), 0);
        assertEquals(0, Money.listed("Steve: You listed 1 Dirt for $ 1"));
        assertTrue(Money.tooManyListings("§cYou have too many listed items"));
        assertFalse(Money.tooManyListings("Steve: You have too many listed items"));
        assertEquals(10_000, Money.parse("10K").value(), 0);
        assertEquals(10_000, Money.parse(" $ 10,000").value(), 0);
        assertNull(Money.parse(""));
        assertNull(Money.parse("ten"));
        assertTrue(Money.find("$ 12.9K").shows(12_969));
        assertTrue(Money.find("$ 13K").shows(12_969));
        assertFalse(Money.find("$ 12.9K").shows(1_296));
        assertEquals("$ 12.9K", Money.format(12_969));
        assertEquals("$ 10K", Money.format(10_000));
        assertEquals("$ 48", Money.format(48));
        assertEquals("-$ 2.1M", Money.format(-2_100_000));
    }

    @Test public void balanceIsTheMoneyLineOfTheScoreboard() {
        assertEquals(2_100, Money.balance("$ 2.1K").value(), .01);
        assertEquals(500, Money.balance(" ♦ $500 ").value(), 0);
        assertNull(Money.balance("Shards 12"));
        assertNull(Money.balance("Kill reward $ 50"));
        assertEquals(1_204, Money.namedBalance("Balance: $1,204").value(), 0);
        assertNull(Money.namedBalance("Kills: 5"));
    }

    @Test public void bedsNeedWoolAndLogs() {
        var recipe = TradeRecipe.of(BED, "oak");
        assertEquals(List.of("white_wool", "oak_log"), recipe.bought().stream().sorted(java.util.Comparator.reverseOrder()).toList());
        Map<String, Integer> held = new HashMap<>();
        assertEquals(Map.of("white_wool", 48, "oak_log", 12), recipe.missing(16, id -> held.getOrDefault(id, 0)));
        held.put("oak_planks", 5);
        held.put("white_wool", 50);
        assertEquals(Map.of("oak_log", 11), recipe.missing(16, id -> held.getOrDefault(id, 0)));
        held.put("oak_log", 11);
        assertEquals("oak_planks", recipe.next(16, id -> held.getOrDefault(id, 0)).step().output());
        assertEquals(11, recipe.next(16, id -> held.getOrDefault(id, 0)).crafts());
        held.put("oak_log", 0);
        held.put("oak_planks", 49);
        assertEquals(new TradeRecipe.Work(BED, 16), recipe.next(16, id -> held.getOrDefault(id, 0)));
        held.put("white_bed", 16);
        assertNull(recipe.next(16, id -> held.getOrDefault(id, 0)));
        // Three wool at 1,000 and three planks from a log at 400.
        assertEquals(3_300, recipe.unitCost(id -> id.equals("oak_log") ? 400 : 1000), .001);
        assertTrue(Double.isNaN(recipe.unitCost(id -> id.equals("oak_log") ? Double.NaN : 1000)));
    }

    @Test public void sticksAreCraftedThroughPlanks() {
        var recipe = TradeRecipe.of(new Step("torch", 4, TradeRecipe.readGrid("coal / stick")), "birch");
        assertEquals(List.of("birch_planks", "stick", "torch"), recipe.steps().stream().map(Step::output).toList());
        assertEquals(Map.of("birch_log", 2, "coal", 16), recipe.missing(64, id -> 0));
    }

    @Test public void customGridsAreChecked() {
        assertEquals(List.of("a", "", "b", "", "", "", "", "", ""), TradeRecipe.readGrid("minecraft:A - b"));
        assertNull(TradeRecipe.readGrid(""));
        assertNull(TradeRecipe.readGrid("a b c d"));
        assertNull(TradeRecipe.readGrid("a/a/a/a"));
    }

    @Test public void costsFollowTheItemsIntoTheProduct() {
        var book = new CostBook();
        book.add("oak_log", 64, 32_000, 0);
        book.add("white_wool", 64, 64_000, 0);
        var recipe = TradeRecipe.of(BED, "oak");
        book.craft(recipe.steps().getFirst(), 48, 0, id -> Double.NaN);
        assertEquals(125, book.unit("oak_planks"), .001);
        book.craft(BED, 16, 0, id -> Double.NaN);
        assertEquals(3_375, book.unit("white_bed"), .001);
        // A dearer second purchase raises the average instead of replacing it.
        book.add("white_wool", 16, 32_000, 16);
        assertEquals(1_500, book.unit("white_wool"), .001);
        book.raise("white_wool", 3_200, 32);
        assertEquals(1_600, book.unit("white_wool"), .001);
        double floor = CostBook.floor(3_375, 0, .02);
        assertTrue(floor * .98 >= 3_374.99);
        book.forgetMissing(id -> 0);
        assertTrue(Double.isNaN(book.unit("white_bed")));
    }

    @Test public void moneyHistoryKeepsTheLastValueBetweenChanges() {
        var history = new MoneyHistory();
        history.add(1_000, 50);
        history.add(2_000, 50);
        history.add(3_000, 80);
        double[] values = history.sample(0, 4_000, 5);
        assertTrue(Double.isNaN(values[0]));
        assertArrayEquals(new double[]{50, 50, 80, 80}, java.util.Arrays.copyOfRange(values, 1, 5), 0);
        assertEquals(80, history.latest(), 0);
    }
}
