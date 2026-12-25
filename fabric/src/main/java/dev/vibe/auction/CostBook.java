package dev.vibe.auction;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/** What the items in the inventory cost on average, followed from the purchase through every crafting step. */
public final class CostBook {
    private final Map<String, Double> units = new HashMap<>();

    /** The average cost of one item, or NaN when it was never bought or crafted here. */
    public double unit(String id) { return units.getOrDefault(id, Double.NaN); }

    /** Adds items to the {@code held} ones that were there before. */
    public void add(String id, int amount, double total, int held) {
        if (amount <= 0 || !Double.isFinite(total)) return;
        double known = unit(id);
        // Items of unknown origin don't make the bought ones look cheaper.
        units.put(id, Double.isNaN(known) || held <= 0 ? total / amount : (known * held + total) / (held + amount));
    }

    /** Raises the cost of a purchase whose real price turned out higher. */
    public void raise(String id, double extra, int held) {
        if (extra > 0 && held > 0 && units.containsKey(id)) units.merge(id, extra / held, Double::sum);
    }

    /** Moves the cost of the ingredients to the crafted items. */
    public void craft(TradeRecipe.Step step, int produced, int heldBefore, ToDoubleFunction<String> fallback) {
        double each = 0;
        for (var part : step.ingredients().entrySet()) {
            double cost = unit(part.getKey());
            each += part.getValue() * (Double.isNaN(cost) ? fallback.applyAsDouble(part.getKey()) : cost);
        }
        if (Double.isFinite(each)) add(step.output(), produced, each / step.count() * produced, heldBefore);
    }

    /** The lowest price for one item that still leaves the given profit after tax. */
    public static double floor(double cost, double profit, double tax) { return cost * (1 + profit) / (1 - Math.clamp(tax, 0, .9)); }

    /** Forgets items that are gone, so that a later purchase starts fresh. */
    public void forgetMissing(ToIntFunction<String> held) { units.keySet().removeIf(id -> held.applyAsInt(id) <= 0); }

    public void clear() { units.clear(); }
}
