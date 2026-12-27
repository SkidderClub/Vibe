package dev.vibe.fabric.screen;

import dev.vibe.ui.clickgui.BreezePalette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** The backdrops of Breeze's themes from Vibe Legacy, painted on a 1000 by 700 canvas. */
final class BreezeArtwork {
    private static final LinkedHashMap<String, Identifier> TEXTURES = new LinkedHashMap<>(16, .75f, true);
    private static String window;
    private static long windowSince;

    private BreezeArtwork() { }

    /** A window that is being resized keeps its old picture until the new size settles. */
    static void draw(GuiGraphicsExtractor g, BreezePalette palette, int x, int y, int w, int h, int radius, boolean resizable) {
        if (w <= 0 || h <= 0 || palette == BreezePalette.DEFAULT || palette == BreezePalette.SILENCE || palette == BreezePalette.QUANTUM) return;
        int scale = Math.clamp((int)Minecraft.getInstance().getWindow().getGuiScale(), 1, 2);
        String name = palette.name().toLowerCase(Locale.ROOT), key = name + "/" + w * scale + "x" + h * scale + "/" + radius;
        if (resizable) {
            long now = System.nanoTime();
            if (window == null || !window.startsWith(name + "/") || !TEXTURES.containsKey(window)) window = key;
            if (key.equals(window)) windowSince = now;
            else if (now - windowSince > 250_000_000L) window = key;
            key = window;
        }
        Identifier texture = TEXTURES.get(key);
        if (texture == null) {
            texture = SharpIcons.upload(Identifier.fromNamespaceAndPath("vibe", "breeze/art/" + key), paint(palette, w * scale, h * scale, radius * scale));
            TEXTURES.put(key, texture);
            var oldest = TEXTURES.entrySet().iterator();
            while (TEXTURES.size() > 24) {
                Minecraft.getInstance().getTextureManager().release(oldest.next().getValue());
                oldest.remove();
            }
        }
        g.pose().pushMatrix().translate(x, y).scale(w, h);
        g.blit(GuiPipeline.TEXTURED, texture, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 0xffffffff);
        g.pose().popMatrix();
    }

    static BufferedImage paint(BreezePalette palette, int w, int h, int radius) {
        var art = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var g = art.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        var identity = g.getTransform();
        g.scale(w / 1000.0, h / 700.0);
        if (palette == BreezePalette.HELLO_KITTY) kitty(g);
        else {
            int first = palette == BreezePalette.FLARIAL ? 0x5c2008 : palette == BreezePalette.LEAF ? 0x123442 : 0x211732;
            int second = palette == BreezePalette.FLARIAL ? 0x5d000b : 0x11344b;
            light(g, 20, 30, 450, first);
            light(g, 1000, 700, 430, second);
        }
        // Cut the window's round corners out of the finished picture.
        g.setTransform(identity);
        var mask = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var cut = mask.createGraphics();
        cut.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        cut.fill(new RoundRectangle2D.Float(0, 0, w, h, radius * 2, radius * 2));
        cut.dispose();
        g.setComposite(java.awt.AlphaComposite.DstIn);
        g.drawImage(mask, 0, 0, null);
        g.dispose();
        return art;
    }

    private static void light(Graphics2D g, int x, int y, int radius, int color) {
        g.setPaint(new RadialGradientPaint(x, y, radius, new float[]{0, 1}, new Color[]{new Color(color), new Color(color, true)}));
        g.fillRect(0, 0, 1000, 700);
    }

    private static void kitty(Graphics2D g) {
        g.setColor(new Color(0xa3417d));
        g.fillRect(0, 0, 1000, 700);
        for (int i = 0; i < 7; i++) {
            int y = i * 130;
            g.setColor(new Color(i % 2 == 0 ? 0x8c316c : 0xaf4b85));
            var wave = new Path2D.Float();
            wave.moveTo(-40, y - 140);
            wave.curveTo(230, y + 60, 580, y - 240, 1050, y - 65);
            wave.lineTo(1050, y + 20);
            wave.curveTo(580, y - 150, 230, y + 150, -40, y - 50);
            wave.closePath();
            g.fill(wave);
        }
        g.setColor(new Color(0xc6a1b7));
        for (int[] at : new int[][]{{140, 100}, {410, 60}, {450, 20}, {160, 160}, {850, 330}, {950, 390}, {110, 570}}) star(g, at[0], at[1], 24);
        for (int[] at : new int[][]{{50, 280}, {230, 55}, {850, 55}, {550, 240}, {920, 540}, {585, 440}, {640, 390}}) heart(g, at[0], at[1]);
        cat(g);
    }

    private static void star(Graphics2D g, int x, int y, int r) {
        var path = new Path2D.Float();
        path.moveTo(x, y - r);
        path.quadTo(x + 3, y - 3, x + r, y);
        path.quadTo(x + 3, y + 3, x, y + r);
        path.quadTo(x - 3, y + 3, x - r, y);
        path.quadTo(x - 3, y - 3, x, y - r);
        g.fill(path);
    }

    private static void heart(Graphics2D g, int x, int y) {
        var path = new Path2D.Float();
        path.moveTo(x + 28, y + 40);
        path.curveTo(x - 25, y + 5, x + 2, y - 17, x + 25, y + 4);
        path.curveTo(x + 55, y - 20, x + 78, y + 9, x + 28, y + 40);
        g.setColor(new Color(0xc378a5));
        g.fill(path);
        g.setColor(new Color(0x402536));
        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    private static void cat(Graphics2D g) {
        g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        var edge = new Color(0x352432);
        var fur = new Color(0xcab2bd);
        outlined(g, new Ellipse2D.Float(650, 460, 190, 210), fur, edge);
        for (int[] paw : new int[][]{{635, 600}, {775, 600}, {620, 505}, {805, 510}})
            outlined(g, new Ellipse2D.Float(paw[0], paw[1], 85, 65), fur, edge);
        var head = new Path2D.Float();
        head.moveTo(640, 365);
        head.curveTo(638, 325, 632, 285, 650, 270);
        head.quadTo(680, 270, 716, 301);
        head.quadTo(766, 290, 823, 304);
        head.quadTo(866, 266, 889, 279);
        head.quadTo(910, 321, 892, 365);
        head.curveTo(940, 500, 595, 530, 640, 365);
        head.closePath();
        outlined(g, head, fur, edge);
        g.fill(new Ellipse2D.Float(696, 389, 13, 21));
        g.fill(new Ellipse2D.Float(835, 389, 13, 21));
        outlined(g, new Ellipse2D.Float(763, 412, 21, 15), new Color(0xb79036), edge);
        for (int dy : new int[]{0, 24, 48}) {
            g.drawLine(615, 381 + dy, 658, 388 + dy);
            g.drawLine(889, 388 + dy, 932, 381 + dy);
        }
        for (int i = 0; i < 5; i++) {
            double angle = i * Math.PI * 2 / 5;
            outlined(g, new Ellipse2D.Double(827 + Math.cos(angle) * 26, 316 + Math.sin(angle) * 26, 40, 40), new Color(0xd950ad), edge);
        }
        outlined(g, new Ellipse2D.Float(842, 330, 28, 28), new Color(0xc19b37), edge);
    }

    private static void outlined(Graphics2D g, java.awt.Shape shape, Color fill, Color edge) {
        g.setColor(fill);
        g.fill(shape);
        g.setColor(edge);
        g.draw(shape);
    }
}
