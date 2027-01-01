package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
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
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/** Individually measured Legacy Array List rows and presets. */
final class HudArrayList {
    private static final LegacyMenuFont SMOOTH = LegacyMenuFont.arrayFace(java.awt.Font.PLAIN);
    private static final LegacyMenuFont BOLD = LegacyMenuFont.arrayFace(java.awt.Font.BOLD);
    private static final FontDescription PIXEL = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vibe", "novoline"));
    final HudLayout.Element element = new HudLayout.Element("Array List", -2, 9, 94, 92, true, "Vibe",
            "Vibe", "Skeet", "LiquidGlass", "Lavalamp", "Windows 8", "Wii");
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
    private TextureResources silhouette;
    private long nextScan;
    private int height, guiScale;
    private float scale;
    private boolean preview, anchored, dirty = true, silhouetteDirty = true;

    HudArrayList() {
        element.style.onChange(ignored -> dirty = true);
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
        int currentScale = MenuScale.hud();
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
        if (Metro.on(element)) {
            // Whole screen pixels, with the same number left above and below the capitals.
            float pixels = guiScale * scale;
            int caps = Math.round((smooth() ? face().height("A") : 7) * textScale * pixels), tall = Math.round(rowHeight * pixels);
            rowHeight = (tall + (tall - caps & 1)) / pixels;
        }
        float gap = style.gap.getFloat() * textScale;
        int available = viewportHeight - (element.xp() ? Math.round((XpTheme.TITLE + XpTheme.BORDER) * element.scale()) : 0);
        int maxRows = Math.max(1, (int)(available / (element.scale() * (rowHeight + gap))));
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
        silhouetteDirty = true;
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
                    || option.choices().equals(List.of("Off", "On")) || option.parent() != null || !option.visible()) continue;
            if (all) values.add(option.value());
            else if (option.label().equalsIgnoreCase("Mode")) return ArrayListStyle.decorate(option.value(), style);
            else if (first == null) first = option.value();
        }
        String value = all ? values.toString() : first;
        return value == null || value.isEmpty() ? "" : ArrayListStyle.decorate(value, style);
    }

    void draw(GuiGraphicsExtractor graphics) {
        if (rows.isEmpty()) return;
        if (element.xp()) {
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if ((i & 1) == 0) rect(graphics, 0, row.y, element.baseWidth(), rowHeight, 0xfff9f9f7);
                float x = right ? element.baseWidth() - row.textWidth * textScale : 0;
                graphics.pose().pushMatrix().translate(x + (right ? -padding : padding) * textScale, row.y + rowHeight / 2).scale(textScale);
                XpTheme.TEXT.aligned(graphics, row.label.name, 0, 0, XpTheme.INK);
                XpTheme.TEXT.aligned(graphics, row.label.suffix, row.name.width, 0, XpTheme.LINK);
                graphics.pose().popMatrix();
            }
            return;
        }
        long now = System.currentTimeMillis();
        boolean metro = Metro.on(element);
        for (int i = 0; i < rows.size(); i++) rows.get(i).color = metro ? Wii.on(element) ? Wii.INK : 0xffffffff : color(i, 0, now);
        if (metro && !style.background.is("None")) tiles(graphics);
        if (silhouetteDirty) uploadSilhouette();
        if (!metro && !style.background.is("None")) background(graphics);
        if (metro) { /* Flat tiles have neither outline nor rail. */ }
        else if (outline.isEnabled() && style.outline.is("Rows")) outlineRows(graphics);
        else if (outline.isEnabled()) perimeter(graphics, style.outline.is("Rectangle"), style.outlineWidth.getFloat() * textScale, false);
        if (!metro && style.rail.is("Full")) perimeter(graphics, false,
                style.railWidth.getFloat() * textScale, true);
        float rail = style.railWidth.getFloat() * textScale;
        // Center the capitals, not the space for descenders, and keep the text on whole screen pixels.
        float capHeight = smooth() ? face().height("A") : 7;
        float pixels = (float)(Math.hypot(graphics.pose().m00(), graphics.pose().m01())
                * net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (!metro && (style.rail.is("Both") || style.rail.is("Outer")))
                rail(graphics, i, right, rail, true);
            if (!metro && (style.rail.is("Both") || style.rail.is("Inner")))
                rail(graphics, i, !right, rail, false);
            float x = right ? row.x + row.width - (padding + row.textWidth) * textScale : row.x + padding * textScale;
            // Center in the space the accent rail leaves free.
            if (metro) { /* Nothing to make room for. */ }
            else if (style.rail.is("Outer")) x += right ? -rail / 2 : rail / 2;
            else if (style.rail.is("Inner")) x += right ? rail / 2 : -rail / 2;
            float y = Math.round((row.y + (rowHeight - capHeight * textScale) / 2) * pixels) / pixels;
            drawRun(graphics, row.name, x, y, i, false, now);
            drawRun(graphics, row.suffix, x + row.name.width * textScale, y, i, true, now);
        }
    }

    /** On a background the rail runs through row gaps and stops where a corner starts to curve. */
    private void rail(GuiGraphicsExtractor graphics, int i, boolean rightEdge, float width, boolean outer) {
        Row row = rows.get(i);
        float top = row.y, bottom = row.y + rowHeight;
        if (!style.background.is("None")) {
            float pitch = totalHeight() / rows.size();
            top = pitch * i + cornerInset(i, i - 1, pitch, outer);
            bottom = pitch * (i + 1) - cornerInset(i, i + 1, pitch, outer);
        }
        rect(graphics, rightEdge ? row.x + row.width - width : row.x, top, width, bottom - top, row.color);
    }

    // Same radius limits as silhouette.glsl.
    private float cornerInset(int i, int next, float pitch, boolean outer) {
        float limit = Math.min(style.radius.getFloat() * textScale, pitch * .45f);
        if (next < 0 || next >= rows.size()) return limit;
        return outer ? 0 : Math.min(limit, .45f * Math.max(0, rows.get(i).width - rows.get(next).width));
    }

    /** All rows share one stepped shape. Its accent colour fades in from the aligned side. */
    private void background(GuiGraphicsExtractor graphics) {
        int width = element.baseWidth(), height = Math.round(totalHeight());
        float radius = style.radius.getFloat() * textScale;
        if (element.theme().equals("Lavalamp") || element.theme().equals("LiquidGlass")) {
            var theme = Glass.Theme.from(element.theme());
            LegacyMenuPaint.hudGlass(graphics, 0, 0, width, height, Math.round(radius), Glass.activeAccent(theme),
                    style.opacity.getFloat(), theme == Glass.Theme.LAVALAMP, "arraylist".hashCode(), silhouette);
            return;
        }
        int color = ArrayListStyle.alpha(background.getArgb(), style.opacity.getFloat());
        int top = tint(color, rows.getFirst()), bottom = tint(color, rows.getLast());
        LegacyMenuPaint.rows(graphics, width, height, radius, silhouette,
                right ? color : top, right ? color : bottom, right ? bottom : color, right ? top : color);
    }

    /** Windows 8 gives each module its own coloured tile, the Wii a white strip with a cyan edge. */
    private void tiles(GuiGraphicsExtractor graphics) {
        if (Wii.on(element)) {
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                rect(graphics, row.x, row.y, row.width, rowHeight, ArrayListStyle.alpha((i & 1) == 0 ? 0xfffbfcfd : 0xffeceef1, Math.max(.9f, style.opacity.getFloat())));
                rect(graphics, right ? row.x : row.x + row.width - 1.5f, row.y, 1.5f, rowHeight, Wii.CYAN);
            }
            return;
        }
        for (Row row : rows) {
            int color = ArrayListStyle.alpha(Metro.color(row.label.name), Math.max(.85f, style.opacity.getFloat()));
            rect(graphics, row.x, row.y, row.width, rowHeight, color);
            rect(graphics, right ? row.x : row.x + row.width - 1, row.y, 1, rowHeight, 0x26ffffff);
        }
    }

    private int tint(int color, Row row) {
        return ClickThemeDesign.mix(color, color & 0xff000000 | row.color & 0xffffff, style.backgroundTint.getFloat());
    }

    private float totalHeight() { return rows.getLast().y + rowHeight; }

    /** Store the row shapes for silhouette.glsl. This only runs after the layout changes. */
    private void uploadSilhouette() {
        silhouetteDirty = false;
        int count = rows.size();
        try (NativeImage image = new NativeImage(count, 1, false)) {
            for (int i = 0; i < count; i++) {
                float width = rows.get(i).width;
                int first = i, last = i;
                while (first > 0 && rows.get(first - 1).width >= width) first--;
                while (last + 1 < count && rows.get(last + 1).width >= width) last++;
                int size = Math.round(32767 * Math.min(1, width / element.baseWidth())) | (right ? 0x8000 : 0);
                image.setPixel(i, 0, last << 24 | size << 8 | first);
            }
            if (silhouette != null) silhouette.close();
            silhouette = TextureResources.from2dImage(() -> "Vibe array list rows", image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        }
    }

    private void perimeter(GuiGraphicsExtractor graphics, boolean rectangle, float stroke, boolean accent) {
        int[] colors = new int[rows.size()];
        for (int i = 0; i < colors.length; i++) colors[i] = accent ? rows.get(i).color : outlineColor(rows.get(i));
        LegacyMenuPaint.rowsOutline(graphics, element.baseWidth(), Math.round(totalHeight()), style.radius.getFloat() * textScale,
                silhouette, rectangle, stroke, style.glow.isEnabled() ? style.glowRadius.getFloat() : 0, style.glowStrength.getFloat(), colors);
    }

    private void outlineRows(GuiGraphicsExtractor graphics) {
        float stroke = style.outlineWidth.getFloat() * textScale, radius = style.radius.getFloat() * textScale;
        for (Row row : rows) {
            int color = outlineColor(row);
            if (style.glow.isEnabled()) for (int pass = 4; pass > 0; pass--)
                LegacyMenuPaint.espBox(graphics, row.x, row.y, row.width, rowHeight, radius, stroke + glowWidth(pass), 0, glow(color, pass));
            LegacyMenuPaint.espBox(graphics, row.x, row.y, row.width, rowHeight, radius, stroke, 0, color);
        }
    }

    private int outlineColor(Row row) {
        return style.outlineAccent.isEnabled() ? row.color
                : ArrayListStyle.alpha(style.outlineColor.getArgb(), (row.color >>> 24) / 255f);
    }

    private float glowWidth(int pass) { return style.glowRadius.getFloat() * pass / 4f; }
    private int glow(int color, int pass) {
        return ArrayListStyle.alpha(color, style.glowStrength.getFloat() * .055f * (1 - pass / 4f * .7f));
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
                if (pass == 0 && !style.textGlow.isEnabled() || pass == 1 && !style.shadow.isEnabled() || pass < 2 && Wii.on(element) || pass == 1 && Metro.flat(element)) continue;
                for (Glyph text : run.glyphs) {
                    float cursor = text.x;
                    int color = Wii.on(element) ? fullColor ? Wii.INK : 0xff1f9fd2 : Metro.on(element) ? fullColor ? 0xffffffff : 0xd0ffffff : fullColor ? text.x == 0 ? rows.get(row).color : color(row, text.phase, now)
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
    private boolean smooth() { return element.xp() || style.font.getValue().startsWith("Smooth"); }
    private LegacyMenuFont face() { return element.xp() ? XpTheme.TEXT : style.font.is("Smooth Bold") ? BOLD : SMOOTH; }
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
