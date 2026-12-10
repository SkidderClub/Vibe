package dev.vibe.ui.menu;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Original color-dot plates with the same dot layout rules on every question. */
public final class AprilColorPlates {
    private static final int SIZE = 384;
    private static final double CENTER = SIZE / 2.0, RADIUS = 180;
    private static final int[] SAGE = {0x66754C, 0x7B8A57, 0x989956, 0xB3A567, 0xC4BD84};
    private static final int[] CORAL = {0xDD754F, 0xE98B59, 0xECA172, 0xF5A680, 0xCC6749};
    private static final int[] BLUE = {0x577A92, 0x688EA5, 0x7D99AF, 0x6A7E9E, 0xA1B4BB};
    private static final int[] GOLD = {0xF8C48B, 0xDEA67C, 0xEAB787, 0xF6D0A1, 0xD6A272};
    private static final int[] PLUM = {0x815C75, 0xA1778F, 0xBA879A, 0x9E717C, 0xC991AA};
    private static final int[] MINT = {0x8AC2A4, 0x94C5B3, 0xAED2AD, 0x7BAB92, 0xC7D7AE};
    private static final int[] OLIVE = {0x87956A, 0x909A6C, 0x9B9E71, 0x909661, 0x7F895D};
    private static final int[] OCHRE = {0xAFA16E, 0xAC9A66, 0xB4A374, 0xAE9A68, 0xB29D69};
    private static final int[] TEAL = {0x557A79, 0x67938F, 0x8FA6A0, 0x73949B, 0x98B7B6};

    private static final Plate[] QUIZ = {
        new Plate("12", SAGE, CORAL, "17", "12", "9", "42"),
        new Plate("8", BLUE, GOLD, "6", "18", "3", "8"),
        new Plate("29", PLUM, MINT, "29", "26", "34", "70"),
        new Plate("5", OLIVE, OCHRE, "3", "9", "5", "15"),
        new Plate("", TEAL, null, "14", "48", "26", "9"),
        new Plate("42", GOLD, BLUE, "72", "42", "24", "45"),
        new Plate("", PLUM, null, "32", "17", "3", "67"),
        new Plate("", SAGE, null, "21", "84", "6", "50"),
        new Plate("", CORAL, null, "12", "65", "4", "23"),
        new Plate("", BLUE, null, "78", "58", "33", "6")
    };

    private AprilColorPlates() { }

    public static int count() { return QUIZ.length; }
    public static String[] choices(int index) { return get(index).choices.clone(); }
    static Plate get(int index) { return QUIZ[index]; }

    public static BufferedImage render(int index) {
        Plate plate = get(index);
        Shape glyph = plate.number.isEmpty() ? null : glyph(plate.number);
        Random random = new Random(0x71B3F9L + index * 2053L);
        List<Dot> dots = new ArrayList<>();
        pack(dots, random, 900, 8.5, 14);
        pack(dots, random, 1600, 5, 8);
        pack(dots, random, 1000, 2.7, 4.7);

        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(0x252A29));
            graphics.fill(new Ellipse2D.Double(CENTER - RADIUS - 3, CENTER - RADIUS - 3, (RADIUS + 3) * 2, (RADIUS + 3) * 2));
            for (Dot dot : dots) {
                boolean insideGlyph = glyph != null && glyph.contains(dot.x, dot.y);
                int[] colors = insideGlyph ? plate.foreground : plate.background;
                graphics.setColor(new Color(colors[random.nextInt(colors.length)]));
                graphics.fill(new Ellipse2D.Double(dot.x - dot.radius, dot.y - dot.radius, dot.radius * 2, dot.radius * 2));
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static Shape glyph(String number) {
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, 100);
        Shape outline = font.createGlyphVector(new FontRenderContext(null, true, true), number).getOutline();
        Rectangle2D bounds = outline.getBounds2D();
        double scale = Math.min(179 / bounds.getWidth(), 153 / bounds.getHeight());
        AffineTransform transform = AffineTransform.getTranslateInstance(CENTER, CENTER);
        transform.scale(scale, scale);
        transform.translate(-bounds.getCenterX(), -bounds.getCenterY());
        return transform.createTransformedShape(outline);
    }

    private static void pack(List<Dot> dots, Random random, int attempts, double minRadius, double maxRadius) {
        for (int attempt = 0; attempt < attempts; attempt++) {
            double radius = minRadius + (maxRadius - minRadius) * random.nextDouble();
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = Math.sqrt(random.nextDouble()) * (RADIUS - radius);
            double x = CENTER + Math.cos(angle) * distance, y = CENTER + Math.sin(angle) * distance;
            if (fits(dots, x, y, radius)) dots.add(new Dot(x, y, radius));
        }
    }

    private static boolean fits(List<Dot> dots, double x, double y, double radius) {
        for (Dot dot : dots) {
            double spacing = radius + dot.radius + 1.15;
            double dx = dot.x - x, dy = dot.y - y;
            if (dx * dx + dy * dy < spacing * spacing) return false;
        }
        return true;
    }

    static final class Plate {
        final String number;
        final int[] background, foreground;
        final String[] choices;

        Plate(String number, int[] background, int[] foreground, String... choices) {
            this.number = number;
            this.background = background;
            this.foreground = foreground;
            this.choices = choices;
        }
    }

    private static final class Dot {
        final double x, y, radius;

        Dot(double x, double y, double radius) {
            this.x = x;
            this.y = y;
            this.radius = radius;
        }
    }
}
