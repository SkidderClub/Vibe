package dev.vibe.auction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/** What to buy and craft for one product. Items are plain ids such as "white_wool". Steps are ordered, the product comes last. */
public record TradeRecipe(String product, List<Step> steps) {
    public static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "poplar");

    /** One use of the crafting grid. The grid has nine ids, empty cells are "". */
    public record Step(String output, int count, List<String> grid) {
        public Step {
            if (output.isBlank() || count < 1 || grid.size() != 9 || grid.stream().allMatch(String::isEmpty))
                throw new IllegalArgumentException("Not a crafting recipe");
            grid = List.copyOf(grid);
        }

        public Map<String, Integer> ingredients() {
            var out = new LinkedHashMap<String, Integer>();
            for (String id : grid) if (!id.isEmpty()) out.merge(id, 1, Integer::sum);
            return out;
        }
    }

    /** A step and how often it can be crafted right now. */
    public record Work(Step step, int crafts) { }

    /** Planks are crafted from logs and sticks from planks of the given wood. Everything else is bought. */
    public static TradeRecipe of(Step product, String wood) {
        var steps = new ArrayList<Step>();
        expand(product, wood, steps, 0);
        return new TradeRecipe(product.output, List.copyOf(steps));
    }

    private static void expand(Step step, String wood, List<Step> steps, int depth) {
        if (depth < 4) for (String id : step.ingredients().keySet()) {
            Step source = source(id, wood);
            if (source != null && steps.stream().noneMatch(known -> known.output.equals(id))) expand(source, wood, steps, depth + 1);
        }
        steps.add(step);
    }

    private static Step source(String id, String wood) {
        if (id.equals("stick")) return new Step(id, 4, grid(wood + "_planks", "", "", wood + "_planks"));
        if (!id.endsWith("_planks")) return null;
        String kind = id.substring(0, id.length() - "_planks".length());
        return WOODS.contains(kind) ? new Step(id, 4, grid(kind + "_log")) : null;
    }

    public static List<String> grid(String... cells) {
        var out = new ArrayList<String>(9);
        for (int i = 0; i < 9; i++) out.add(i < cells.length ? cells[i] : "");
        return out;
    }

    /** Rows are separated by "/", cells by spaces, "-" is an empty cell. Null when the text is not a 3x3 grid. */
    public static List<String> readGrid(String text) {
        String[] rows = text.trim().split("/", -1);
        if (rows.length > 3) return null;
        String[] out = new String[9];
        java.util.Arrays.fill(out, "");
        boolean any = false;
        for (int y = 0; y < rows.length; y++) {
            String[] cells = rows[y].trim().split("[\\s,]+");
            if (cells.length > 3) return null;
            for (int x = 0; x < cells.length; x++) if (!cells[x].isEmpty() && !cells[x].equals("-")) {
                out[y * 3 + x] = id(cells[x]);
                any = true;
            }
        }
        return any ? List.of(out) : null;
    }

    public static String id(String text) {
        String id = text.trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    /** Ingredients that no step makes. */
    public List<String> bought() {
        return steps.stream().flatMap(step -> step.ingredients().keySet().stream()).distinct()
                .filter(id -> steps.stream().noneMatch(step -> step.output.equals(id))).toList();
    }

    /** Crafts still needed for each step, given what is already held. Missing bought items are added to {@code missing}. */
    private int[] demand(int products, ToIntFunction<String> held, Map<String, Integer> missing) {
        var need = new LinkedHashMap<String, Integer>();
        need.put(product, products);
        int[] crafts = new int[steps.size()];
        for (int i = steps.size() - 1; i >= 0; i--) {
            Step step = steps.get(i);
            int amount = Math.max(0, need.getOrDefault(step.output, 0) - held.applyAsInt(step.output));
            crafts[i] = Math.ceilDiv(amount, step.count);
            int times = crafts[i];
            step.ingredients().forEach((id, count) -> need.merge(id, count * times, Integer::sum));
        }
        for (String id : bought()) {
            int amount = need.getOrDefault(id, 0) - held.applyAsInt(id);
            if (amount > 0) missing.put(id, amount);
        }
        return crafts;
    }

    public Map<String, Integer> missing(int products, ToIntFunction<String> held) {
        var out = new LinkedHashMap<String, Integer>();
        demand(products, held, out);
        return out;
    }

    /** The first step that is still needed and has its ingredients, or null. */
    public Work next(int products, ToIntFunction<String> held) {
        int[] crafts = demand(products, held, new LinkedHashMap<>());
        for (int i = 0; i < crafts.length; i++) {
            Step step = steps.get(i);
            int possible = crafts[i];
            for (var part : step.ingredients().entrySet()) possible = Math.min(possible, held.applyAsInt(part.getKey()) / part.getValue());
            if (possible > 0) return new Work(step, possible);
        }
        return null;
    }

    /** What one product costs when the bought items have these unit prices. NaN prices make the result NaN. */
    public double unitCost(ToDoubleFunction<String> price) { return unitCost(product, price); }

    private double unitCost(String id, ToDoubleFunction<String> price) {
        for (Step step : steps) if (step.output.equals(id)) {
            double sum = 0;
            for (var part : step.ingredients().entrySet()) sum += part.getValue() * unitCost(part.getKey(), price);
            return sum / step.count;
        }
        return price.applyAsDouble(id);
    }
}
