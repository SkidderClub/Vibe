package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Legacy MenuFont's shaped Segoe UI lines and ink bounds, uploaded through RenderPearl. */
public final class LegacyMenuFont {
    public static final LegacyMenuFont BODY = new LegacyMenuFont(Font.PLAIN, 12);
    public static final LegacyMenuFont SMALL = new LegacyMenuFont(Font.PLAIN, 10);
    public static final LegacyMenuFont SMALL_BOLD = new LegacyMenuFont(Font.BOLD, 10);
    public static final LegacyMenuFont TINY = new LegacyMenuFont(Font.PLAIN, 8);
    public static final LegacyMenuFont TINY_BOLD = new LegacyMenuFont(Font.BOLD, 8);
    public static final LegacyMenuFont COMPACT = new LegacyMenuFont(Font.PLAIN, 9);
    public static final LegacyMenuFont COMPACT_BOLD = new LegacyMenuFont(Font.BOLD, 9);
    public static final LegacyMenuFont BOLD = new LegacyMenuFont(Font.BOLD, 12);
    public static final LegacyMenuFont LARGE_BOLD = new LegacyMenuFont(Font.BOLD, 16);
    public static final LegacyMenuFont TITLE = new LegacyMenuFont(Font.BOLD, 18);
    /** The face of {@link Glass#label}, for text that has to sit exactly in the middle. */
    public static final LegacyMenuFont MENU = asset("font/nunito-semibold.ttf", 10).adaptive(Font.PLAIN);
    // A readable medium-weight face for compact server information at every GUI scale.
    public static final LegacyMenuFont SERVER = asset("codex/Inter-SemiBold.ttf", 10);
    public static final LegacyMenuFont SERVER_BOLD = new LegacyMenuFont(SERVER.font.deriveFont(Font.BOLD), 10);
    public static final LegacyMenuFont SERVER_ITALIC = new LegacyMenuFont(SERVER.font.deriveFont(Font.ITALIC), 10);
    public static final LegacyMenuFont SERVER_BOLD_ITALIC = new LegacyMenuFont(SERVER.font.deriveFont(Font.BOLD | Font.ITALIC), 10);
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private final Font font;
    private final float size;
    private final boolean pixelAligned;
    /** The style a chosen typeface takes over with, or -1 for text whose font belongs to its design. */
    private final int adaptive;
    private final LinkedHashMap<String, Label> labels = new LinkedHashMap<>(64, .75f, true);
    private static long nextTexture;

    private LegacyMenuFont(int style, int size) {
        this(new Font("Segoe UI", style, size), size, false, style);
    }

    private LegacyMenuFont(Font font, int size) {
        this(font, size, false);
    }

    private LegacyMenuFont(Font font, float size, boolean pixelAligned) { this(font, size, pixelAligned, -1); }

    private LegacyMenuFont(Font font, float size, boolean pixelAligned, int adaptive) {
        this.adaptive = adaptive;
        this.font = font;
        this.size = size;
        this.pixelAligned = pixelAligned;
    }

    public LegacyMenuFont pixelAligned(float size) {
        return new LegacyMenuFont(font, size, true, adaptive);
    }

    private LegacyMenuFont adaptive(int style) { return new LegacyMenuFont(font, size, pixelAligned, style); }

    /** A face for the typeface list that ignores the current choice. */
    public static LegacyMenuFont sample(String typeface) { return new LegacyMenuFont(Typefaces.face(typeface).plain(), 12); }

    /** Segoe UI Light, or the plain bundled face on systems without it. */
    public static LegacyMenuFont light(int size) {
        var font = new Font("Segoe UI Light", Font.PLAIN, size);
        return font.getFamily(java.util.Locale.ROOT).startsWith("Segoe UI") ? new LegacyMenuFont(font, size) : asset("codex/Inter-Regular.ttf", size);
    }

    public static LegacyMenuFont arrayFace(int style) {
        return new LegacyMenuFont(new Font(Font.SANS_SERIF, style, 18), 9);
    }

    public static LegacyMenuFont desktop(String family, int style, int size) {
        return new LegacyMenuFont(new Font(family, style, size), size, true);
    }

    public static LegacyMenuFont asset(String path, int size) { return asset(LegacyMenuFont.class, path, size); }

    /** A font from assets/vibe in the JAR of the owner. */
    public static LegacyMenuFont asset(Class<?> owner, String path, int size) {
        try (var stream = owner.getResourceAsStream("/assets/vibe/" + path)) {
            if (stream != null) return new LegacyMenuFont(Font.createFont(Font.TRUETYPE_FONT, stream), size);
        } catch (java.io.IOException | java.awt.FontFormatException error) {
            dev.vibe.fabric.VibeFabric.LOGGER.warn("Could not load GUI font {}", path, error);
        }
        return new LegacyMenuFont(Font.PLAIN, size);
    }

    private static int scale() { return Math.max(1, (int)Minecraft.getInstance().getWindow().getGuiScale()); }
    private static String clean(String value) { return value.indexOf('§') < 0 ? value : value.replaceAll("§.", ""); }

    public float width(String value) {
        return value.isEmpty() ? 0 : label(value, scale()).advance;
    }

    public String fit(String value, int width) {
        if (width <= 0) return "";
        if (width(value) <= width) return value;
        if (width("…") > width) return "";
        int[] points = clean(value).codePoints().toArray();
        int low = 0, high = points.length;
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (width(new String(points, 0, middle) + "…") <= width) low = middle;
            else high = middle - 1;
        }
        return new String(points, 0, low) + "…";
    }

    public float height(String value) { return label(value, scale()).height; }

    public List<String> wrap(String value, int width) {
        List<String> lines = new ArrayList<>();
        if (value.isBlank()) return List.of("");
        BreakIterator breaks = BreakIterator.getLineInstance();
        breaks.setText(value);
        int start = 0, lastFit = 0;
        for (int end = breaks.first(); (end = breaks.next()) != BreakIterator.DONE;) {
            if (width(value.substring(start, end).strip()) > width && lastFit > start) {
                lines.add(value.substring(start, lastFit).strip());
                start = lastFit;
            }
            lastFit = end;
        }
        if (start < value.length()) lines.add(value.substring(start).strip());
        return lines;
    }

    public void centered(GuiGraphicsExtractor graphics, String value, float x, float y, int width, float height, int color) {
        Label label = label(value, scale());
        draw(graphics, value, x + (width - label.inkWidth) / 2 - label.bearing,
                top(label, y + height / 2, scale()), color, null, false);
    }

    public void aligned(GuiGraphicsExtractor graphics, String value, float x, float centerY, int color) {
        if (!value.isBlank()) draw(graphics, value, x, top(label(value, scale()), centerY, scale()), color, null, false);
    }

    /** Centers capitals, so labels with and without descenders share a baseline. Symbols center on their ink. */
    private float top(Label label, float centerY, int scale) {
        if (!label.text) return centerY - label.height / 2;
        Label capital = label("A", scale);
        return centerY - capital.height / 2 + (label.ink.y - capital.ink.y) / (float)scale;
    }

    /** The top of the capitals sits at y, so lines keep their baseline whatever letters they contain. */
    public void draw(GuiGraphicsExtractor graphics, String value, float x, float y, int color) {
        draw(graphics, value, x, y, color, value.codePoints().anyMatch(Character::isLetterOrDigit) ? "A" : null);
    }

    public void draw(GuiGraphicsExtractor graphics, String value, float x, float y, int color, String baselineSample) {
        draw(graphics, value, x, y, color, baselineSample, false);
    }

    public void outlined(GuiGraphicsExtractor graphics, String value, float x, float centerY, int color) {
        if (value.isBlank()) return;
        draw(graphics, value, x, top(label(value, scale()), centerY, scale()), color, null, true);
    }

    private void draw(GuiGraphicsExtractor graphics, String value, float x, float y, int color, String baselineSample, boolean outline) {
        if (value.isBlank()) return;
        color = Wii.ink(color);
        int guiScale = scale();
        float projectedScale = (float)Math.hypot(graphics.pose().m00(), graphics.pose().m01());
        int rasterScale = Math.clamp(Math.round(guiScale * Math.max(1f, projectedScale)), 1, 12);
        Label label = label(value, rasterScale);
        // Match the reference line's baseline even for separate gradient glyphs and suffixes.
        if (baselineSample != null) y += (label.ink.y - label(baselineSample, rasterScale).ink.y) / (float)rasterScale;
        if (pixelAligned) {
            x = Math.round(x * rasterScale) / (float)rasterScale;
            y = Math.round(y * rasterScale) / (float)rasterScale;
        }
        var matrix = graphics.pose();
        if (matrix.m01() == 0 && Math.abs(guiScale * projectedScale - rasterScale) < .01f) {
            // Texels line up with screen pixels. A fractional position would blur every stem.
            float originX = matrix.m20() * guiScale, originY = matrix.m21() * guiScale;
            x = (Math.round(originX + x * rasterScale) - originX) / rasterScale;
            y = (Math.round(originY + y * rasterScale) - originY) / rasterScale;
        }
        if (label.texture == null) label.upload();
        var pose = graphics.pose().pushMatrix();
        pose.translate(x + label.bearing - 2f / rasterScale, y - 2f / rasterScale).scale(1f / rasterScale);
        graphics.blit(outline ? LegacyMenuPaint.OUTLINED_GLYPH : LegacyMenuPaint.GLYPH,
                label.texture, 0, 0, 0, 0, label.pixelWidth, label.pixelHeight,
                label.pixelWidth, label.pixelHeight, color);
        pose.popMatrix();
    }

    public void scroll(GuiGraphicsExtractor graphics, String value, int x, int y, int w, int h, int color, boolean center) {
        if (w < 1 || value.isBlank()) return;
        float overflow = width(value) - w;
        if (overflow <= 0) {
            if (center) centered(graphics, value, x, y, w, h, color);
            else aligned(graphics, value, x, y + h / 2f, color);
            return;
        }
        double travel = overflow / 24;
        double phase = (System.nanoTime() % 86_400_000_000_000L) / 1e9 % (travel * 2 + 2);
        double offset = phase < 1 ? 0 : phase < travel + 1 ? (phase - 1) * 24
                : phase < travel + 2 ? overflow : overflow - (phase - travel - 2) * 24;
        graphics.enableScissor(x, y, x + w, y + h);
        try { aligned(graphics, value, x - (float)offset, y + h / 2f, color); }
        finally { graphics.disableScissor(); }
    }

    private Label label(String text, int scale) {
        String clean = clean(text);
        String typeface = adaptive < 0 ? Typefaces.CLASSIC : Typefaces.selected();
        Font font = typeface.equals(Typefaces.CLASSIC) ? this.font : Typefaces.face(typeface).style(adaptive);
        String key = typeface.charAt(0) + ":" + scale + ":" + clean;
        Label label = labels.get(key);
        if (label == null) {
            Font derived = font.deriveFont(size * scale);
            if (derived.canDisplayUpTo(clean) >= 0) derived = new Font(Font.DIALOG, font.getStyle(), Math.round(size * scale));
            label = new Label(clean, derived, scale);
            labels.put(key, label);
        }
        long now = System.nanoTime();
        label.lastUsed = now;
        if (labels.size() > 384) {
            var iterator = labels.values().iterator();
            while (labels.size() > 384 && iterator.hasNext()) {
                Label oldest = iterator.next();
                if (oldest == label) break;
                if (oldest.texture != null && now - oldest.lastUsed < 1_000_000_000L) continue;
                if (oldest.texture != null) Minecraft.getInstance().getTextureManager().release(oldest.texture);
                iterator.remove();
            }
        }
        return label;
    }

    private static final class Label {
        final TextLayout layout;
        final Rectangle ink;
        final boolean text;
        final float advance, bearing, inkWidth, height;
        final int pixelWidth, pixelHeight;
        Identifier texture;
        long lastUsed;

        Label(String value, Font font, int scale) {
            layout = new TextLayout(value.isEmpty() ? " " : value, font, CONTEXT);
            ink = layout.getPixelBounds(CONTEXT, 0, 0);
            text = value.codePoints().anyMatch(Character::isLetterOrDigit);
            advance = value.isEmpty() ? 0 : layout.getAdvance() / scale;
            bearing = ink.x / (float)scale;
            inkWidth = ink.width / (float)scale;
            height = ink.height / (float)scale;
            pixelWidth = Math.max(1, ink.width + 4);
            pixelHeight = Math.max(1, ink.height + 4);
        }

        void upload() {
            BufferedImage image = new BufferedImage(pixelWidth, pixelHeight, BufferedImage.TYPE_INT_ARGB);
            var graphics = image.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            graphics.setColor(Color.WHITE);
            layout.draw(graphics, 2 - ink.x, 2 - ink.y);
            graphics.dispose();
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            texture = Identifier.fromNamespaceAndPath("vibe", "menu_font/" + nextTexture++);
            try (NativeImage pixels = new NativeImage(pixelWidth, pixelHeight, false)) {
                for (int y = 0; y < pixelHeight; y++) for (int x = 0; x < pixelWidth; x++) {
                    int coverage = image.getRGB(x, y) >>> 24;
                    pixels.setPixel(x, y, coverage * 0x01010101);
                }
                var resource = TextureResources.from2dImage(() -> texture.toString(), pixels, sampler);
                Minecraft.getInstance().getTextureManager().registerProvider(texture, new ExternalTextureProvider(resource));
            }
        }
    }
}
