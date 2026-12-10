package dev.vibe.fabric.module;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;

/** Per-block overrides shared by the editor and world renderer. */
public final class BlockPalette {
    public static final List<String> COLORS = List.of("Natural", "Cyan", "Mint", "Amber", "Rose", "Violet", "White");
    public record Rule(String fill, String outline, int fillOpacity, int outlineOpacity, int width) {
        public Rule nextColor(boolean filling) {
            String old = filling ? fill : outline;
            String selected = COLORS.get((COLORS.indexOf(old) + 1) % COLORS.size());
            return filling ? new Rule(selected, outline, fillOpacity, outlineOpacity, width)
                    : new Rule(fill, selected, fillOpacity, outlineOpacity, width);
        }

        public Rule nextOpacity(boolean filling, int by) {
            return filling ? new Rule(fill, outline, Math.clamp(fillOpacity + by, 0, 100), outlineOpacity, width)
                    : new Rule(fill, outline, fillOpacity, Math.clamp(outlineOpacity + by, 0, 100), width);
        }

        public Rule nextWidth(int by) { return new Rule(fill, outline, fillOpacity, outlineOpacity, Math.clamp(width + by, 1, 6)); }
        public int fillColor(int natural) { return argb(fill, natural, fillOpacity); }
        public int strokeColor(int natural) { return argb(outline, natural, outlineOpacity); }

        private static int argb(String selected, int natural, int alpha) {
            int color = selected.equals("Natural") ? natural : VisualModules.tint(selected);
            if ((color & 0x00ffffff) == 0) color = 0xffa0b7bc;
            return (color & 0x00ffffff) | Math.round(alpha * 2.55f) << 24;
        }
    }

    public static final Rule DEFAULT = new Rule("Natural", "Natural", 22, 100, 2);
    private String previous = "";
    private Map<Identifier, Rule> rules = Map.of();

    public Map<Identifier, Rule> rules(String value) {
        if (previous.equals(value)) return rules;
        var loaded = new LinkedHashMap<Identifier, Rule>();
        for (String line : value.split(";")) {
            if (loaded.size() >= 128) break;
            String[] fields = line.split(",");
            if (fields.length != 6 || !COLORS.contains(fields[1]) || !COLORS.contains(fields[2])) continue;
            Identifier block = Identifier.tryParse(fields[0]);
            if (block == null) continue;
            try {
                loaded.put(block, new Rule(fields[1], fields[2], Math.clamp(Integer.parseInt(fields[3]), 0, 100),
                        Math.clamp(Integer.parseInt(fields[4]), 0, 100), Math.clamp(Integer.parseInt(fields[5]), 1, 6)));
            } catch (NumberFormatException ignored) { }
        }
        previous = value;
        rules = Map.copyOf(loaded);
        return rules;
    }

    public String update(String current, Identifier block, Rule next) {
        var changed = new LinkedHashMap<>(rules(current));
        if (next.equals(DEFAULT)) changed.remove(block);
        else if (changed.size() < 128 || changed.containsKey(block)) changed.put(block, next);
        var lines = new ArrayList<String>();
        changed.forEach((id, rule) -> lines.add(id + "," + rule.fill + "," + rule.outline + "," + rule.fillOpacity + "," + rule.outlineOpacity + "," + rule.width));
        return String.join(";", lines);
    }
}
