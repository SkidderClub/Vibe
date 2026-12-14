package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.ArrayListSettings;
import dev.vibe.hud.ArrayListStyle;
import dev.vibe.language.LanguageManager;
import dev.vibe.setting.BooleanSetting;
import dev.vibe.setting.ColorSetting;
import dev.vibe.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/** Individually measured Legacy Array List rows and presets. */
final class HudArrayList {
    private static final LegacyMenuFont SMOOTH = LegacyMenuFont.arrayFace(java.awt.Font.PLAIN);
    private static final LegacyMenuFont BOLD = LegacyMenuFont.arrayFace(java.awt.Font.BOLD);
    private static final FontDescription PIXEL = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "novoline"));
    final HudLayout.Element element = new HudLayout.Element("Array List", -2, 9, 94, 92, true, "Vibe",
            "Vibe", "Skeet", "LiquidGlass", "Lavalamp");
    private final Map<Setting<?>, Option> bindings = new LinkedHashMap<>();
    private final BooleanSetting outline = new BooleanSetting("ArrayList Outline", true);
    private final ColorSetting background = new ColorSetting("Array Background", 0xd9141e34);
    private final ColorSetting primary = new ColorSetting("ArrayList Primary Color", 0xff2de2c2);
    private final ColorSetting secondary = new ColorSetting("ArrayList Secondary Color", 0xffa855f7);
    private final ArrayListSettings style = new ArrayListSettings(this::register);
    final List<Option> options;
    private final List<Row> rows = new ArrayList<>();
    private float rowHeight, padding, textScale, textHeight;
    private boolean right;
    private Font font;
    private List<Label> measured = List.of();
    private List<List<Point>> outlinePaths = List.of(), railPaths = List.of();
    private long nextScan;
    private int height, guiScale;
    private float scale;
    private boolean preview, anchored, dirty = true;

    HudArrayList() {
        register(outline);
        register(primary);
        register(secondary);
        register(background);
        options = List.copyOf(bindings.values());
        options.forEach(option -> option.onChange(ignored -> dirty = true));
        bindings.get(style.preset).onChange(ignored -> {
            dirty = true;
            applyPreset();
        });
    }

    private void register(Setting<?> setting) { bindings.put(setting, Option.legacy(setting)); }

    private void applyPreset() {
        if (!ArrayListStyle.applyPreset(style, outline, background, primary, secondary)) return;
        bindings.forEach((setting, option) -> option.set(switch (setting) {
            case BooleanSetting flag -> flag.isEnabled() ? "On" : "Off";
            case ColorSetting color -> color.getHex();
            default -> setting.getValue().toString();
        }));
    }

    void measure(Font font, int viewportWidth, int viewportHeight, boolean preview) {
        // Module state can change on each tick. Keep layout and glyphs until the display
        // text or its metrics change, while still animating colors at full frame rate.
        long now = System.nanoTime();
        int currentScale = (int)net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        boolean resize = dirty || this.font != font || height != viewportHeight || this.preview != preview
                || scale != element.scale() || anchored != element.rightAnchored(viewportWidth) || guiScale != currentScale;
        if (!resize && now < nextScan) return;
        nextScan = now + 50_000_000L;
        var modules = VibeFabric.MODULES;
        var labels = new ArrayList<Label>();
        for (Module module : modules.all) if (module.active() && modules.arrayVisible(module)) {
            String name = ArrayListStyle.name(LanguageManager.translate(module.name()), style);
            labels.add(new Label(name, suffix(module), Modules.CATEGORIES.indexOf(module.category())));
        }
        if (preview && labels.isEmpty()) {
            labels.add(new Label(ArrayListStyle.name("Inventory Manager", style), ArrayListStyle.decorate("Normal", style), 0));
            labels.add(new Label(ArrayListStyle.name("Custom Cosmetics", style), "", 0));
            labels.add(new Label(ArrayListStyle.name("Sprint", style), ArrayListStyle.decorate("Legit", style), 0));
        }
        if (!resize && labels.equals(measured)) return;
        measured = labels;
        dirty = false;
        this.font = font;
        this.preview = preview;
        guiScale = currentScale;
        height = viewportHeight;
        anchored = element.rightAnchored(viewportWidth);
        scale = element.scale();
        rows.clear();
        textScale = style.scale.getFloat();
        textHeight = smooth() ? face().height("Agjpqy") : font.lineHeight;
        padding = Math.max(style.padding.getFloat(), Math.max(outline.isEnabled() ? style.outlineWidth.getFloat() + 1 : 1,
                style.rail.is("None") ? 0 : style.railWidth.getFloat() + 1));
        rowHeight = Math.max(style.rowHeight.getFloat(), textHeight + 2 * (outline.isEnabled() ? style.outlineWidth.getFloat() + 1 : 1))
                * textScale;
        float gap = style.gap.getFloat() * textScale;
        int maxRows = Math.max(1, (int)(viewportHeight / (element.scale() * (rowHeight + gap))));
        float maximum = 12;
        for (Label label : labels) {
            Row row = new Row(label, run(label.name, false), run(label.suffix, true));
            row.textWidth = width(label.name + label.suffix);
            row.width = (row.textWidth + 2 * padding) * textScale;
            maximum = Math.max(maximum, row.width);
            rows.add(row);
        }
        maximum = (float)Math.ceil(maximum);
        var byWidth = Comparator.<Row>comparingDouble(row -> -row.width).thenComparing(row -> row.label.name);
        rows.sort(switch (style.sorting.getValue()) {
            case "Alphabetical" -> Comparator.comparing(row -> row.label.name);
            case "Category" -> Comparator.<Row>comparingInt(row -> row.label.category).thenComparing(byWidth);
            default -> byWidth;
        });
        if (rows.size() > maxRows) rows.subList(maxRows, rows.size()).clear();
        if (rows.isEmpty()) {
            element.setSize(12, 1);
            return;
        }
        right = style.alignment.is("Right") || style.alignment.is("Auto") && element.rightAnchored(viewportWidth);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (style.background.is("Rectangle")) row.width = maximum;
            row.x = right ? maximum - row.width : 0;
            row.y = i * (rowHeight + gap);
        }
        outlinePaths = outline.isEnabled() ? paths(style.outline.getValue()) : List.of();
        railPaths = style.rail.is("Full") ? paths(style.background.is("Rectangle") ? "Rectangle" : "Steps") : List.of();
        element.setSize((int)maximum, (int)Math.ceil(Math.max(1, rows.size() * (rowHeight + gap) - gap)));
    }

    private String suffix(Module module) {
        if (style.suffix.is("None")) return "";
        if (module == VibeFabric.MODULES.autoFish.module)
            return ArrayListStyle.decorate(VibeFabric.MODULES.autoFish.status(), style);
        boolean all = style.suffix.is("All Modes");
        String first = null;
        var values = all ? new java.util.StringJoiner(" / ") : null;
        for (Option option : module.options()) {
            if (option.multi() || option.color() || option.choices().isEmpty()
                    || option.choices().equals(List.of("Off", "On")) || !option.visible()) continue;
            if (all) values.add(option.value());
            else if (option.label().equalsIgnoreCase("Mode")) return ArrayListStyle.decorate(option.value(), style);
            else if (first == null) first = option.value();
        }
        String value = all ? values.toString() : first;
        return value == null || value.isEmpty() ? "" : ArrayListStyle.decorate(value, style);
    }

    void draw(GuiGraphicsExtractor graphics) {
        if (rows.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < rows.size(); i++) rows.get(i).color = color(i, 0, now);
        int back = ArrayListStyle.alpha(background.getArgb(), style.opacity.getFloat());
        if (style.background.is("Rectangle")) panel(graphics, 0, 0, element.baseWidth(), element.baseHeight(), back, "arraylist".hashCode());
        else if (style.background.is("Steps")) for (Row row : rows)
            panel(graphics, row.x, row.y, row.width, rowHeight, back, "arraylist".hashCode() * 31 + row.label.name.hashCode());
        if (outline.isEnabled()) perimeter(graphics, outlinePaths, style.outlineWidth.getFloat() * textScale, false);
        if (style.rail.is("Full")) perimeter(graphics, railPaths,
                style.railWidth.getFloat() * textScale, true);
        float rail = style.railWidth.getFloat() * textScale;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (style.rail.is("Both") || style.rail.is("Outer"))
                rect(graphics, right ? row.x + row.width - rail : row.x, row.y, rail, rowHeight, row.color);
            if (style.rail.is("Both") || style.rail.is("Inner"))
                rect(graphics, right ? row.x : row.x + row.width - rail, row.y, rail, rowHeight, row.color);
            float x = right ? row.x + row.width - (padding + row.textWidth) * textScale : row.x + padding * textScale;
            float y = row.y + (rowHeight - textHeight * textScale) / 2;
            drawRun(graphics, row.name, x, y, i, false, now);
            drawRun(graphics, row.suffix, x + row.name.width * textScale, y, i, true, now);
        }
    }

    private void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color, int seed) {
        int left = Math.round(x), top = Math.round(y), width = Math.round(x + w) - left, height = Math.round(y + h) - top;
        if (element.theme().equals("Lavalamp") || element.theme().equals("LiquidGlass")) {
            var theme = Glass.Theme.from(element.theme());
            LegacyMenuPaint.hudGlass(graphics, left, top, width, height, Math.round(style.radius.getFloat() * textScale),
                    Glass.activeAccent(theme), style.opacity.getFloat(), theme == Glass.Theme.LAVALAMP, seed);
        } else Glass.round(graphics, left, top, width, height, Math.round(style.radius.getFloat() * textScale), color);
    }

    // Follow the same closed perimeter and quadratic corners as Legacy ArrayListOutline.
    private List<List<Point>> paths(String shape) {
        var result = new ArrayList<List<Point>>();
        boolean separate = shape.equals("Rows"), rectangle = shape.equals("Rectangle");
        float left = Float.MAX_VALUE, right = -Float.MAX_VALUE;
        for (Row row : rows) {
            left = Math.min(left, row.x);
            right = Math.max(right, row.x + row.width);
        }
        for (int first = 0; first < rows.size(); first += separate ? 1 : rows.size()) {
            int last = separate ? first : rows.size() - 1;
            var path = new ArrayList<Point>();
            for (int side = 0; side < 2; side++) {
                for (int k = 0; k <= last - first; k++) {
                    int i = side == 0 ? first + k : last - k;
                    Row row = rows.get(i);
                    float l = rectangle ? left : row.x, r = rectangle ? right : row.x + row.width;
                    float top = i == first ? row.y : (rows.get(i - 1).y + rowHeight + row.y) / 2;
                    float bottom = i == last ? row.y + rowHeight : (row.y + rowHeight + rows.get(i + 1).y) / 2;
                    add(path, side == 0 ? l : r, side == 0 ? top : bottom, i);
                    add(path, side == 0 ? l : r, side == 0 ? bottom : top, i);
                }
            }
            result.add(rounded(path, style.radius.getFloat() * textScale));
        }
        return result;
    }

    private static void add(List<Point> path, float x, float y, int row) {
        if (path.isEmpty() || path.getLast().distance(x, y) > .001f) path.add(new Point(x, y, row));
    }

    private static List<Point> rounded(List<Point> path, float radius) {
        if (radius <= .05f) return path;
        var result = new ArrayList<Point>();
        int n = path.size();
        for (int i = 0; i < n; i++) {
            var a = path.get((i + n - 1) % n);
            var b = path.get(i);
            var c = path.get((i + 1) % n);
            float before = a.distance(b.x, b.y), after = c.distance(b.x, b.y);
            float r = Math.min(radius, Math.min(before, after) * .45f);
            if (r < .05f || a.x == c.x || a.y == c.y) {
                result.add(b);
                continue;
            }
            float sx = b.x + (a.x - b.x) * r / before, sy = b.y + (a.y - b.y) * r / before;
            float ex = b.x + (c.x - b.x) * r / after, ey = b.y + (c.y - b.y) * r / after;
            for (int j = 0; j <= 6; j++) {
                float t = j / 6f, u = 1 - t;
                add(result, u*u*sx + 2*u*t*b.x + t*t*ex, u*u*sy + 2*u*t*b.y + t*t*ey, b.row);
            }
        }
        return result;
    }

    private void perimeter(GuiGraphicsExtractor graphics, List<List<Point>> paths, float stroke, boolean accent) {
        for (List<Point> path : paths) {
            var previous = path.getLast();
            for (Point point : path) {
                var row = rows.get(point.row);
                int color = accent || style.outlineAccent.isEnabled() ? row.color
                        : ArrayListStyle.alpha(style.outlineColor.getArgb(), (row.color >>> 24) / 255f);
                edge(graphics, previous.x, previous.y, point.x, point.y, stroke, color);
                previous = point;
            }
        }
    }

    private void edge(GuiGraphicsExtractor graphics, float x, float y, float toX, float toY, float width, int color) {
        if (style.glow.isEnabled()) for (int pass = 4; pass > 0; pass--) {
            float q = pass / 4f;
            HudPrimitives.line(graphics, x, y, toX, toY, width + style.glowRadius.getFloat() * q,
                    ArrayListStyle.alpha(color, style.glowStrength.getFloat() * .055f * (1 - q * .7f)));
        }
        HudPrimitives.line(graphics, x, y, toX, toY, width, color);
    }

    private Run run(String value, boolean suffix) {
        if (value.isEmpty()) return new Run(List.of(), 0);
        boolean gradient = style.horizontal.isEnabled() && (!suffix || style.suffixAccent.isEnabled());
        float total = width(value), cursor = 0;
        var glyphs = new ArrayList<Glyph>();
        for (int i = 0; i < value.length();) {
            int end = gradient ? value.offsetByCodePoints(i, 1) : value.length();
            String text = value.substring(i, end);
            glyphs.add(new Glyph(text, smooth() ? null : component(text), cursor, cursor / Math.max(1, total)));
            if (gradient) cursor += width(text);
            i = end;
        }
        return new Run(glyphs, total);
    }

    private void drawRun(GuiGraphicsExtractor graphics, Run run, float x, float y, int row, boolean suffix, long now) {
        if (run.glyphs.isEmpty()) return;
        var pose = graphics.pose().pushMatrix();
        pose.translate(x, y).scale(textScale);
        try {
            boolean fullColor = !suffix || style.suffixAccent.isEnabled();
            for (int pass = 0; pass < 3; pass++) {
                if (pass == 0 && !style.textGlow.isEnabled() || pass == 1 && !style.shadow.isEnabled()) continue;
                for (Glyph text : run.glyphs) {
                    float cursor = text.x;
                    int color = fullColor ? text.x == 0 ? rows.get(row).color : color(row, text.phase, now)
                            : ArrayListStyle.alpha(style.suffixColor.getArgb(), ArrayListStyle.fade(style, row, rows.size()));
                    if (pass == 0) {
                        float radius = Math.min(1.25f, style.textGlowRadius.getFloat() * .35f);
                        int glow = ArrayListStyle.alpha(color, style.textGlowStrength.getFloat() * .18f);
                        ink(graphics, text, cursor - radius, 0, glow);
                        ink(graphics, text, cursor + radius, 0, glow);
                        ink(graphics, text, cursor, -radius, glow);
                        ink(graphics, text, cursor, radius, glow);
                    } else if (pass == 1) ink(graphics, text, cursor + 1, 1, color & 0xff000000 | (color & 0xfcfcfc) >> 2);
                    else ink(graphics, text, cursor, 0, color);
                }
            }
        } finally { pose.popMatrix(); }
    }

    private int color(int row, float x, long now) {
        return ArrayListStyle.color(style, primary.getArgb(), secondary.getArgb(), row, rows.size(), x, now);
    }

    private float width(String value) { return smooth() ? face().width(value) : font.width(component(value)); }
    private boolean smooth() { return style.font.getValue().startsWith("Smooth"); }
    private LegacyMenuFont face() { return style.font.is("Smooth Bold") ? BOLD : SMOOTH; }
    private Component component(String value) {
        return Component.literal(value).withStyle(text -> style.font.is("Novoline Client") ? text.withFont(PIXEL)
                : text.withBold(style.bold.isEnabled()));
    }

    private void ink(GuiGraphicsExtractor graphics, Glyph value, float x, float y, int color) {
        if ((color >>> 24) < 4) return;
        if (value.component == null) face().draw(graphics, value.text, x, y, color, "Agjpqy");
        else {
            var pose = graphics.pose();
            pose.pushMatrix().translate(x, y);
            graphics.text(font, value.component, 0, 0, color, false);
            pose.popMatrix();
        }
    }

    private static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        var pose = g.pose();
        pose.pushMatrix().translate(x, y).scale(w, h);
        g.fill(0, 0, 1, 1, color);
        pose.popMatrix();
    }

    private record Point(float x, float y, int row) {
        float distance(float x, float y) { return (float)Math.hypot(this.x - x, this.y - y); }
    }
    private record Label(String name, String suffix, int category) {}
    private record Glyph(String text, Component component, float x, float phase) {}
    private record Run(List<Glyph> glyphs, float width) {}

    private static final class Row {
        final Label label;
        final Run name, suffix;
        float width, textWidth, x, y;
        int color;

        Row(Label label, Run name, Run suffix) { this.label = label; this.name = name; this.suffix = suffix; }
    }
}
