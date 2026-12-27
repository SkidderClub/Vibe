package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The faces the Typeface setting offers. They load in the background, so opening the list does not stall a frame. */
public final class Typefaces {
    /** Every label keeps the face it was designed with. */
    static final String CLASSIC = "Segoe UI";
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ abcdefghijklmnopqrstuvwxyz 0123456789 .,:;!?-+/()%…";
    private static final Map<String, CompletableFuture<Face>> FACES = new LinkedHashMap<>();

    record Face(Font plain, Font bold) {
        Font style(int style) {
            Font font = (style & Font.BOLD) != 0 ? bold : plain;
            return (style & Font.ITALIC) != 0 ? font.deriveFont(font.getStyle() | Font.ITALIC) : font;
        }
    }

    static {
        add("Roboto", "font/Roboto-Regular.ttf", "font/Roboto-Bold.ttf");
        FACES.put(CLASSIC, CompletableFuture.supplyAsync(() -> warm(new Face(new Font(CLASSIC, Font.PLAIN, 12), new Font(CLASSIC, Font.BOLD, 12)))));
        add("Inter", "codex/Inter-Regular.ttf", "codex/Inter-SemiBold.ttf");
        add("Nunito", "font/nunito-semibold.ttf", "font/nunito-semibold.ttf");
    }

    private Typefaces() { }

    public static void preload() { }
    static List<String> names() { return List.copyOf(FACES.keySet()); }
    static boolean ready(String name) { return FACES.get(name).isDone(); }
    static Face face(String name) { return FACES.get(name).join(); }
    static String selected() { return VibeFabric.MODULES.menuTypeface.value(); }

    private static void add(String name, String plain, String bold) {
        FACES.put(name, CompletableFuture.supplyAsync(() -> {
            Font regular = read(plain);
            return warm(new Face(regular, bold.equals(plain) ? regular : read(bold)));
        }));
    }

    private static Font read(String path) {
        try (var stream = Typefaces.class.getResourceAsStream("/assets/vibe/" + path)) {
            if (stream != null) return Font.createFont(Font.TRUETYPE_FONT, stream);
        } catch (java.io.IOException | java.awt.FontFormatException error) {
            VibeFabric.LOGGER.warn("Could not load typeface {}", path, error);
        }
        return new Font(CLASSIC, Font.PLAIN, 12);
    }

    /** Lays out the usual letters at the usual sizes once, which fills Java's glyph cache. */
    private static Face warm(Face face) {
        for (int scale = 2; scale <= 3; scale++) for (int size : new int[]{10, 12, 14, 18}) {
            new TextLayout(LETTERS, face.plain.deriveFont((float)size * scale), CONTEXT).getPixelBounds(CONTEXT, 0, 0);
            if (face.bold != face.plain) new TextLayout(LETTERS, face.bold.deriveFont((float)size * scale), CONTEXT).getPixelBounds(CONTEXT, 0, 0);
        }
        return face;
    }
}
