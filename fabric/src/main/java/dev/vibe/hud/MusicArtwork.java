/* Copyright (c) 2024. Schizoid. All rights reserved.
 * SPDX-License-Identifier: AGPL-3.0-only
 * Media Player layout/scrolling/blurred-artwork port, modified for Vibe on 2026-09-09.
 * Visual refresh on 2026-09-12: smooth Vibe fonts, antialiased artwork and compact timeline.
 * Uses Vibe's own SMTC/radio snapshots and Minecraft 1.8.9 texture APIs.
 */
package dev.vibe.hud;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/** Shared two-times-resolution album tile, backdrop, and vinyl fallback. */
public final class MusicArtwork {
    public static final int HEIGHT = 64;
    private MusicArtwork() { }

    public static BufferedImage bake(BufferedImage next, int width, int background, int accent, boolean cover,
                                     boolean backdrop, boolean thumbnail, boolean customSurface) {
        return bake(next, width, background, accent, cover, backdrop, thumbnail, customSurface, false);
    }

    public static BufferedImage bake(BufferedImage next, int width, int background, int accent, boolean cover,
                                     boolean backdrop, boolean thumbnail, boolean customSurface, boolean square) {
        int arc = square ? 0 : 16, inner = square ? 0 : 15;
        BufferedImage tile = next == null ? vinyl(accent) : next;
        BufferedImage canvas = new BufferedImage(width * 2, HEIGHT * 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        try {
            quality(g); g.scale(2, 2);
            RoundRectangle2D body = new RoundRectangle2D.Float(0, 4, width, HEIGHT - 8, arc, arc);
            g.setColor(new Color(customSurface ? 0 : background, true)); g.fill(body); g.setClip(body);
            if (backdrop) {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_ATOP, thumbnail ? .85f : .48f));
                if (thumbnail) {
                    double scale = Math.max(width / (double) tile.getWidth(), (HEIGHT - 8) / (double) tile.getHeight());
                    int w = (int) Math.ceil(tile.getWidth() * scale), h = (int) Math.ceil(tile.getHeight() * scale);
                    g.drawImage(tile, (width - w) / 2, (HEIGHT - h) / 2, w, h, null);
                } else {
                    BufferedImage blurred = blur(tile);
                    g.drawImage(blurred, 0, 4, width, HEIGHT - 4, 4, 16, 44, 32, null);
                }
                g.setComposite(AlphaComposite.SrcAtop);
                g.setPaint(new GradientPaint(0, 0, new Color(0x08000000, true), width, 0, new Color(0x88070A10, true)));
                g.fill(body);
            }
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_ATOP, .08f));
            g.setPaint(new GradientPaint(0, 4, Color.WHITE, 0, HEIGHT - 4, new Color(0, true)));
            g.setStroke(new BasicStroke(1));
            if (!square) g.draw(new RoundRectangle2D.Float(.5f, 4.5f, width - 1, HEIGHT - 9, inner, inner));
            g.setComposite(AlphaComposite.SrcOver); g.setClip(null);
            if (cover) {
                RoundRectangle2D outline = new RoundRectangle2D.Float(0, 0, HEIGHT, HEIGHT, arc, arc);
                g.setColor(new Color(0xFF101318, true)); g.fill(outline); g.setClip(outline);
                // Keep the whole video thumbnail visible, including widescreen covers.
                double scale = HEIGHT / (double) Math.max(tile.getWidth(), tile.getHeight());
                int w = Math.max(1, (int) Math.round(tile.getWidth() * scale)), h = Math.max(1, (int) Math.round(tile.getHeight() * scale));
                g.drawImage(tile, (HEIGHT - w) / 2, (HEIGHT - h) / 2, w, h, null);
                g.setPaint(new GradientPaint(0, 0, new Color(0x28FFFFFF, true), HEIGHT, HEIGHT, new Color(0x04FFFFFF, true)));
                g.setStroke(new BasicStroke(.75f));
                g.draw(new RoundRectangle2D.Float(.5f, .5f, HEIGHT - 1, HEIGHT - 1, inner, inner));
            }
        } finally { g.dispose(); }
        return canvas;
    }

    /** Original code-drawn fallback; no upstream vinyl artwork or font files are bundled. */
    private static BufferedImage vinyl(int accent) {
        BufferedImage result = new BufferedImage(192, 192, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        try {
            quality(g); g.scale(3, 3);
            g.setPaint(new GradientPaint(0, 0, new Color(0xFF293039, true), 64, 64, new Color(0xFF101419, true)));
            g.fillRect(0, 0, 64, 64);
            g.setColor(new Color(0x70000000, true)); g.fill(new Ellipse2D.Float(6, 8, 54, 54));
            g.setColor(new Color(0xFF0C0F13, true)); g.fill(new Ellipse2D.Float(5, 5, 54, 54));
            g.setStroke(new BasicStroke(.45f));
            for (int radius = 12; radius <= 26; radius += 2) {
                g.setColor(new Color(0xFF242930, true));
                g.draw(new Ellipse2D.Float(32 - radius, 32 - radius, radius * 2, radius * 2));
                g.setColor(new Color(0x305D6874, true));
                g.drawArc(32 - radius, 32 - radius, radius * 2, radius * 2, 38, 62);
                g.drawArc(32 - radius, 32 - radius, radius * 2, radius * 2, 218, 62);
            }
            g.setColor(new Color(accent | 0xFF000000, true)); g.fill(new Ellipse2D.Float(22, 22, 20, 20));
            g.setColor(new Color(0x26000000, true)); g.fill(new Ellipse2D.Float(25, 25, 14, 14));
            g.setColor(new Color(0xFF11161C, true)); g.fill(new Ellipse2D.Float(30, 30, 4, 4));
        } finally { g.dispose(); }
        return result;
    }

    private static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    /** Small separable blur computed only on artwork/style changes. */
    private static BufferedImage blur(BufferedImage source) {
        BufferedImage small = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = small.createGraphics();
        quality(graphics); graphics.drawImage(source, 0, 0, 48, 48, null); graphics.dispose();
        int[] pixels = small.getRGB(0, 0, 48, 48, null, 0, 48), tmp = new int[pixels.length];
        for (int pass = 0; pass < 4; pass++) {
            for (int y = 0; y < 48; y++) for (int x = 0; x < 48; x++) {
                int r = 0, g = 0, b = 0;
                for (int k = -5; k <= 5; k++) {
                    int p = pixels[(pass % 2 == 0 ? y : Math.max(0, Math.min(47, y + k))) * 48
                            + (pass % 2 == 0 ? Math.max(0, Math.min(47, x + k)) : x)];
                    r += (p >> 16) & 255; g += (p >> 8) & 255; b += p & 255;
                }
                tmp[y * 48 + x] = 0xFF000000 | ((r / 11) << 16) | ((g / 11) << 8) | (b / 11);
            }
            int[] swap = pixels; pixels = tmp; tmp = swap;
        }
        small.setRGB(0, 0, 48, 48, pixels, 0, 48); return small;
    }
}
