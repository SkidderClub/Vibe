package dev.vibe.fabric.module;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;

/** Per-block overrides shared by the editor and world renderer. */
public final class BlockPalette {
    public static final List<String> COLORS = List.of("Natural", "Cyan", "Mint", "Amber", "Rose", "Violet", "White");
    public record Layer(boolean enabled, String color, int alpha) {
        public Layer {
            if (!COLORS.contains(color) && !color.matches("#[a-fA-F0-9]{6}")) throw new IllegalArgumentException(color);
            alpha = Math.clamp(alpha, 0, 255);
        }
        public Layer toggle() { return new Layer(!enabled, color, alpha); }
        public Layer colored(int argb) { return new Layer(enabled, String.format("#%06X", argb & 0xffffff), argb >>> 24); }
        public int argb(int natural) {
            int rgb = color.equals("Natural") ? natural : color.startsWith("#")
                    ? Integer.parseInt(color.substring(1), 16) : VisualModules.tint(color);
            return alpha << 24 | rgb & 0xffffff;
        }
        private String encode() { return (enabled ? "1" : "0") + ":" + color + ":" + alpha; }
        private static Layer parse(String text) {
            var fields = text.split(":");
            if (fields.length != 3) throw new IllegalArgumentException(text);
            return new Layer(fields[0].equals("1"), fields[1], Integer.parseInt(fields[2]));
        }
    }

    public record Rule(Layer outline, Layer fill, Layer tracer, int width) {
        public Rule { width = Math.clamp(width, 1, 6); }
        public Layer layer(int i) { return i == 0 ? outline : i == 1 ? fill : tracer; }
        public Rule with(int i, Layer l) {
            return new Rule(i == 0 ? l : outline, i == 1 ? l : fill, i == 2 ? l : tracer, width);
        }
        public Rule nextWidth(int by) { return new Rule(outline, fill, tracer, width + by); }
    }

    public static Rule defaults(VisualModules.Paint paint) {
        return new Rule(new Layer(!paint.style.value().equals("Fill"), "Natural", 255),
                new Layer(!paint.style.value().equals("Outline"), "Natural", Math.round(paint.opacity.number() * 2.55f)),
                new Layer(false, "Natural", 255), paint.width.number());
    }

    /** Ore map colors often describe the host stone instead of the mineral. */
    public static int natural(Identifier id, int map) {
        String path = id.getPath();
        if (path.contains("diamond")) return 0x51e9ec;
        if (path.contains("emerald")) return 0x30df80;
        if (path.contains("gold") || path.equals("gilded_blackstone")) return 0xffce39;
        if (path.contains("redstone")) return 0xff393c;
        if (path.contains("lapis") || path.equals("water")) return 0x4284ff;
        if (path.contains("copper") && !path.contains("oxidized") && !path.contains("weathered")) return 0xe5895e;
        if (path.contains("iron")) return 0xe6c6af;
        if (path.contains("coal")) return 0x434751;
        if (path.contains("quartz")) return 0xffeee0;
        if (path.contains("amethyst")) return 0xc18aff;
        if (path.equals("ancient_debris")) return 0xc67c68;
        if (path.equals("lava") || path.contains("fire") && !path.contains("soul")) return 0xff7127;
        if (path.equals("glass") || path.equals("glass_pane")) return 0xb9edff;
        if (map != 0) return map & 0xffffff;
        return java.awt.Color.HSBtoRGB(Math.floorMod(path.hashCode(), 360) / 360f, .34f, .94f) & 0xffffff;
    }

    private String previous = "";
    private Map<Identifier, Rule> rules = Map.of();
    public Map<Identifier, Rule> rules(String value) {
        if (previous.equals(value)) return rules;
        var loaded = new LinkedHashMap<Identifier, Rule>();
        for (String line : value.split(";")) {
            String[] fields = line.split(",");
            if (fields.length != 5 && fields.length != 6) continue;
            Identifier block = Identifier.tryParse(fields[0]);
            if (block == null) continue;
            try {
                if (fields.length == 6) {
                    var fill = new Layer(true, fields[1], Math.round(Integer.parseInt(fields[3]) * 2.55f));
                    var outline = new Layer(true, fields[2], Math.round(Integer.parseInt(fields[4]) * 2.55f));
                    loaded.put(block, new Rule(outline, fill, new Layer(false, "Natural", 255), Integer.parseInt(fields[5])));
                } else loaded.put(block, new Rule(Layer.parse(fields[1]), Layer.parse(fields[2]),
                        Layer.parse(fields[3]), Integer.parseInt(fields[4])));
            } catch (IllegalArgumentException ignored) { }
        }
        previous = value;
        rules = Map.copyOf(loaded);
        return rules;
    }

    public String update(String current, Identifier block, Rule next) {
        var changed = new java.util.TreeMap<>(rules(current));
        if (next == null) changed.remove(block);
        else changed.put(block, next);
        var lines = new ArrayList<String>();
        changed.forEach((id, rule) -> lines.add(id + "," + rule.outline.encode() + "," + rule.fill.encode()
                + "," + rule.tracer.encode() + "," + rule.width));
        return String.join(";", lines);
    }
}
