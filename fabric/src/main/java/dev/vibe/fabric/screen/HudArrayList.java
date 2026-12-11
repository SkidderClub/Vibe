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

    HudArrayList() {
        register(outline);
        register(primary);
        register(secondary);
        register(background);
        options = List.copyOf(bindings.values());
        bindings.get(style.preset).onChange(ignored -> applyPreset());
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

    void measure(Font font, int viewportHeight, boolean preview) {
        this.font = font;
        rows.clear();
        var modules = VibeFabric.MODULES;
        for (Module module : modules.all) if (module.active() && modules.arrayVisible(module)) {
            String name = ArrayListStyle.name(LanguageManager.translate(module.name()), style);
            rows.add(new Row(name, suffix(module), Modules.CATEGORIES.indexOf(module.category())));
        }
        if (preview && rows.isEmpty()) {
            rows.add(new Row(ArrayListStyle.name("Inventory Manager", style), ArrayListStyle.decorate("Normal", style), 0));
            rows.add(new Row(ArrayListStyle.name("Custom Cosmetics", style), "", 0));
            rows.add(new Row(ArrayListStyle.name("Sprint", style), ArrayListStyle.decorate("Legit", style), 0));
        }
        textScale = style.scale.getFloat();
        textHeight = smooth() ? face().height("Agjpqy") : font.lineHeight;
        padding = Math.max(style.padding.getFloat(), Math.max(outline.isEnabled() ? style.outlineWidth.getFloat() + 1 : 1,
                style.rail.is("None") ? 0 : style.railWidth.getFloat() + 1));
        rowHeight = Math.max(style.rowHeight.getFloat(), textHeight + 2 * (outline.isEnabled() ? style.outlineWidth.getFloat() + 1 : 1))
                * textScale;
        float gap = style.gap.getFloat() * textScale;
        int maxRows = Math.max(1, (int)(viewportHeight / (element.scale() * (rowHeight + gap))));
        for (Row row : rows) row.width = (width(row.name + row.suffix) + 2 * padding) * textScale;
        var byWidth = Comparator.<Row>comparingDouble(row -> -row.width).thenComparing(row -> row.name);
        rows.sort(switch (style.sorting.getValue()) {
            case "Alphabetical" -> Comparator.comparing(row -> row.name);
            case "Category" -> Comparator.<Row>comparingInt(row -> row.category).thenComparing(byWidth);
            default -> byWidth;
        });
        if (rows.size() > maxRows) rows.subList(maxRows, rows.size()).clear();
        float maximum = 12;
        for (Row row : rows) maximum = Math.max(maximum, row.width);
        right = style.alignment.is("Right") || style.alignment.is("Auto") && element.rightAnchored();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (style.background.is("Rectangle")) row.width = maximum;
            row.x = right ? maximum - row.width : 0;
            row.y = i * (rowHeight + gap);
        }
        element.setSize((int)Math.ceil(maximum), (int)Math.ceil(Math.max(1, rows.size() * (rowHeight + gap) - gap)));
    }

    private String suffix(Module module) {
        if (style.suffix.is("None")) return "";
        if (module == VibeFabric.MODULES.autoFish.module)
            return ArrayListStyle.decorate(VibeFabric.MODULES.autoFish.status(), style);
        var modes = module.options().stream().filter(Option::visible)
                .filter(option -> !option.multi() && !option.color() && !option.choices().isEmpty()
                        && !option.choices().equals(List.of("Off", "On"))).toList();
        if (modes.isEmpty()) return "";
        if (style.suffix.is("All Modes"))
            return ArrayListStyle.decorate(String.join(" / ", modes.stream().map(Option::value).toList()), style);
        var preferred = modes.stream().filter(option -> option.label().equalsIgnoreCase("Mode")).findFirst().orElse(modes.getFirst());
        return ArrayListStyle.decorate(preferred.value(), style);
    }

    void draw(GuiGraphicsExtractor graphics) {
        if (rows.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < rows.size(); i++) rows.get(i).color = color(i, 0, now);
        int back = ArrayListStyle.alpha(background.getArgb(), style.opacity.getFloat());
        if (style.background.is("Rectangle")) panel(graphics, 0, 0, element.baseWidth(), element.baseHeight(), back);
        else if (style.background.is("Steps")) for (Row row : rows)
            panel(graphics, row.x, row.y, row.width, rowHeight, back);
        if (outline.isEnabled()) perimeter(graphics, style.outline.getValue(), style.outlineWidth.getFloat() * textScale, false);
        if (style.rail.is("Full")) perimeter(graphics, style.background.is("Rectangle") ? "Rectangle" : "Steps",
                style.railWidth.getFloat() * textScale, true);
        float rail = style.railWidth.getFloat() * textScale;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (style.rail.is("Both") || style.rail.is("Outer"))
                rect(graphics, right ? row.x + row.width - rail : row.x, row.y, rail, rowHeight, row.color);
            if (style.rail.is("Both") || style.rail.is("Inner"))
                rect(graphics, right ? row.x : row.x + row.width - rail, row.y, rail, rowHeight, row.color);
            float x = right ? row.x + row.width - (padding + width(row.name + row.suffix)) * textScale : row.x + padding * textScale;
            float y = row.y + (rowHeight - textHeight * textScale) / 2;
            drawRun(graphics, row.name, x, y, i, false, now);
            drawRun(graphics, row.suffix, x + width(row.name) * textScale, y, i, true, now);
        }
    }

    private void panel(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color) {
        int left = Math.round(x), top = Math.round(y), width = Math.round(x + w) - left, height = Math.round(y + h) - top;
        if (element.theme().equals("Lavalamp") || element.theme().equals("LiquidGlass")) {
            Glass.field(graphics, Glass.Theme.from(element.theme()), left, top, width, height, false);
        } else Glass.round(graphics, left, top, width, height, Math.round(style.radius.getFloat() * textScale), color);
    }

    private void perimeter(GuiGraphicsExtractor graphics, String shape, float stroke, boolean accent) {
        float left = 0, right = rows.stream().map(row -> row.x + row.width).max(Float::compare).orElse(0f);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int color = accent || style.outlineAccent.isEnabled() ? row.color
                    : ArrayListStyle.alpha(style.outlineColor.getArgb(), (row.color >>> 24) / 255f);
            float l = shape.equals("Rectangle") ? left : row.x, r = shape.equals("Rectangle") ? right : row.x + row.width;
            float top = i == 0 || shape.equals("Rows") ? row.y : (rows.get(i - 1).y + rowHeight + row.y) / 2;
            float bottom = i + 1 == rows.size() || shape.equals("Rows") ? row.y + rowHeight
                    : (row.y + rowHeight + rows.get(i + 1).y) / 2;
            edge(graphics, l, top, l, bottom, stroke, color);
            edge(graphics, r, top, r, bottom, stroke, color);
            if (i == 0 || shape.equals("Rows")) edge(graphics, l, top, r, top, stroke, color);
            if (i + 1 == rows.size() || shape.equals("Rows")) edge(graphics, l, bottom, r, bottom, stroke, color);
            else if (shape.equals("Steps")) {
                Row next = rows.get(i + 1);
                edge(graphics, l, bottom, next.x, bottom, stroke, color);
                edge(graphics, r, bottom, next.x + next.width, bottom, stroke, color);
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

    private void drawRun(GuiGraphicsExtractor graphics, String value, float x, float y, int row, boolean suffix, long now) {
        if (value.isEmpty()) return;
        var pose = graphics.pose().pushMatrix();
        pose.translate(x, y).scale(textScale);
        try {
            boolean fullColor = !suffix || style.suffixAccent.isEnabled();
            boolean gradient = fullColor && style.horizontal.isEnabled();
            float total = Math.max(1, width(value));
            for (int pass = 0; pass < 3; pass++) {
                if (pass == 0 && !style.textGlow.isEnabled() || pass == 1 && !style.shadow.isEnabled()) continue;
                float cursor = 0;
                for (int i = 0; i < (gradient ? value.length() : 1); i++) {
                    String text = gradient ? value.substring(i, i + 1) : value;
                    int color = fullColor ? color(row, gradient ? cursor / total : 0, now)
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
                    cursor += width(text);
                }
            }
        } finally { pose.popMatrix(); }
    }

    private int color(int row, float x, long now) {
        return ArrayListStyle.color(style, primary.getArgb(), secondary.getArgb(), row, rows.size(), x, now);
    }

    private float width(String value) { return smooth() ? face().width(value) : font.width(component(value)); }
    private boolean smooth() { return style.font.getValue().startsWith("Smooth"); }
    private LegacyMenuFont face() { return style.font.is("Smooth Bold") ? LegacyMenuFont.COMPACT_BOLD : LegacyMenuFont.COMPACT; }
    private Component component(String value) {
        return Component.literal(value).withStyle(text -> style.font.is("Novoline Client") ? text.withFont(PIXEL)
                : text.withBold(style.bold.isEnabled()));
    }

    private void ink(GuiGraphicsExtractor graphics, String value, float x, float y, int color) {
        if ((color >>> 24) < 4) return;
        if (smooth()) face().draw(graphics, value, x, y, color);
        else {
            var pose = graphics.pose();
            pose.pushMatrix().translate(x, y);
            graphics.text(font, component(value), 0, 0, color, false);
            pose.popMatrix();
        }
    }

    private static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        var pose = g.pose();
        pose.pushMatrix().translate(x, y).scale(w, h);
        g.fill(0, 0, 1, 1, color);
        pose.popMatrix();
    }

    private static final class Row {
        final String name, suffix;
        final int category;
        float width, x, y;
        int color;

        Row(String name, String suffix, int category) { this.name = name; this.suffix = suffix; this.category = category; }
    }
}
