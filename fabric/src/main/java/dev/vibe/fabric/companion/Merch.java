package dev.vibe.fabric.companion;

import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** The color of the shirt and what is written on it. A | starts a new line. */
public record Merch(int shirt, String front, String back, int ink, float size, String font) {
    public static final Merch NONE = new Merch(-1, "", "", 0xff000000, 1, "Bold");
    public static final String[] FONTS = {"Comic Sans", "Bold", "Clean", "Serif", "Typewriter"};
    static final int PIXELS = 512;
    private static final int EDGE = 6;

    public boolean plain() { return (shirt | 0xff000000) == -1 && front.isBlank() && back.isBlank(); }

    RiggedModel.Texture[] textures(boolean behind, int levels) {
        var image = picture(behind);
        if (image == null) return new RiggedModel.Texture[0];
        var result = new RiggedModel.Texture[levels];
        for (int i = 0; i < levels; i++) {
            if (i > 0) image = half(image);
            result[i] = RiggedModel.Texture.from(image);
        }
        return result;
    }

    /** The print of one side on a clear square, null without a text. */
    BufferedImage picture(boolean behind) {
        String text = (behind ? back : front).strip();
        if (text.replace("|", "").isBlank()) return null;
        var image = new BufferedImage(PIXELS, PIXELS, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            int room = PIXELS - 2 * EDGE;
            String family = switch (font) { case "Serif" -> Font.SERIF; case "Typewriter" -> Font.MONOSPACED; default -> Font.SANS_SERIF; };
            var face = font.equals("Comic Sans") ? comic() : new Font(family, font.equals("Bold") || font.equals("Serif") ? Font.BOLD : Font.PLAIN, 100);
            // As large as asked for, or smaller until everything fits.
            float points = 96 * size;
            List<String> lines;
            while (true) {
                g.setFont(face.deriveFont(points));
                var metrics = g.getFontMetrics();
                lines = wrap(text, metrics, room);
                int widest = lines.stream().mapToInt(metrics::stringWidth).max().orElse(0);
                if (widest <= room && lines.size() * metrics.getHeight() <= room || points < 10) break;
                points *= .93f;
            }
            g.setColor(new java.awt.Color(ink | 0xff000000));
            var metrics = g.getFontMetrics();
            int y = EDGE + metrics.getAscent();
            for (String line : lines) {
                g.drawString(line, (PIXELS - metrics.stringWidth(line)) / 2f, y);
                y += metrics.getHeight();
            }
        } finally { g.dispose(); }
        // Clear pixels take the color of the ink, or the smoothed edges would turn dark. The border stays clear.
        for (int y = 0; y < PIXELS; y++) for (int x = 0; x < PIXELS; x++) {
            boolean border = x < 2 || y < 2 || x >= PIXELS - 2 || y >= PIXELS - 2;
            image.setRGB(x, y, (border ? 0 : image.getRGB(x, y) & 0xff000000) | ink & 0xffffff);
        }
        return image;
    }

    private static Font comic;

    /** The font of the computer. Comic Sans can't come with the client, so one with the same letter widths stands in elsewhere. */
    private static synchronized Font comic() {
        if (comic != null) return comic;
        var own = new Font("Comic Sans MS", Font.BOLD, 100);
        if (own.getFamily(java.util.Locale.ROOT).startsWith("Comic Sans")) return comic = own;
        try (var in = Merch.class.getResourceAsStream("/assets/vibe/companion/ComicRelief-Bold.ttf")) {
            return comic = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(100f);
        } catch (java.awt.FontFormatException | java.io.IOException error) { return comic = new Font(Font.SANS_SERIF, Font.BOLD, 100); }
    }

    static BufferedImage half(BufferedImage image) {
        int size = image.getWidth() / 2, ink = image.getRGB(0, 0) & 0xffffff;
        var out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int alpha = (image.getRGB(x * 2, y * 2) >>> 24) + (image.getRGB(x * 2 + 1, y * 2) >>> 24) + (image.getRGB(x * 2, y * 2 + 1) >>> 24) + (image.getRGB(x * 2 + 1, y * 2 + 1) >>> 24);
            out.setRGB(x, y, alpha / 4 << 24 | ink);
        }
        return out;
    }

    private static List<String> wrap(String text, java.awt.FontMetrics metrics, int room) {
        var lines = new ArrayList<String>();
        for (String part : text.split("\\|", -1)) {
            var line = new StringBuilder();
            for (String word : part.strip().split(" +")) {
                if (!line.isEmpty() && metrics.stringWidth(line + " " + word) > room) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (!line.isEmpty()) line.append(' ');
                line.append(word);
            }
            lines.add(line.toString());
        }
        return lines;
    }
}
