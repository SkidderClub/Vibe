package dev.vibe.fabric.screen;

import dev.vibe.fabric.render.KnifeSkin;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Small pictures of every knife skin for the casino. */
final class KnifeArt {
    private static final int W = 160, H = 80, COLUMNS = 5;
    private static final KnifeSkin[] SKINS = KnifeSkin.values();
    private static final int WIDTH = W * COLUMNS, HEIGHT = H * ((SKINS.length + COLUMNS - 1) / COLUMNS);
    private static final Identifier ID = Identifier.fromNamespaceAndPath("vibe", "casino/knives");
    private static boolean ready;
    private KnifeArt() { }

    static void icon(GuiGraphicsExtractor g, KnifeSkin skin, int x, int y, int width, int tint) {
        if (!ready) paint();
        int i = skin.ordinal();
        g.blit(GuiPipeline.TEXTURED, ID, x, y, i % COLUMNS * W + 1, i / COLUMNS * H + 1, width, width / 2, W - 2, H - 2, WIDTH, HEIGHT, tint);
    }

    private static void paint() {
        var atlas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        for (var skin : SKINS) {
            var g = (Graphics2D)atlas.getSubimage(skin.ordinal() % COLUMNS * W, skin.ordinal() / COLUMNS * H, W, H).getGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            knife(g, skin);
            g.dispose();
        }
        CasinoArt.upload(ID, atlas);
        ready = true;
    }

    private static void knife(Graphics2D g, KnifeSkin skin) {
        var pattern = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++)
            pattern.setRGB(x, y, skin == KnifeSkin.VANILLA ? 0xaeb4ba : skin.color((x - 102) * .48f, (y - 40) * .48f));
        var blade = new Path2D.Float();
        blade.moveTo(102, 26);
        blade.curveTo(68, 25, 34, 25, 7, 45);
        blade.curveTo(38, 57, 70, 56, 102, 53);
        blade.closePath();
        g.setPaint(new TexturePaint(pattern, new Rectangle(W, H)));
        g.fill(blade);
        g.setPaint(new GradientPaint(0, 25, new Color(255, 255, 255, 70), 0, 56, new Color(0, 0, 0, 80)));
        g.fill(blade);
        g.setColor(new Color(0xff14111c));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(blade);
        g.setColor(new Color(0x2c2b33));
        g.fillRoundRect(106, 29, 46, 21, 10, 10);
        g.setColor(new Color(0x45434e));
        for (int x = 115; x < 146; x += 8) g.drawLine(x, 32, x - 4, 47);
        g.setColor(new Color(skin.trim() == 0 ? 0x8b929b : skin.trim()));
        g.fillRoundRect(101, 20, 7, 40, 5, 5);
        g.fillOval(147, 33, 9, 13);
    }
}
