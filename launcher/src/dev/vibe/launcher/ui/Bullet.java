package dev.vibe.launcher.ui;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.util.Collections;
import java.util.List;
import javax.swing.JComponent;

/** One change with a bullet. The wrapped lines are kept until the width changes. */
final class Bullet extends JComponent implements Stack.Wrapping {
    private static final long serialVersionUID = 1L;
    private final String text;
    private final int maxLines;
    private int wrappedWidth = -1;
    private List<String> lines = Collections.emptyList();

    Bullet(String text, int maxLines) {
        this.text = text;
        this.maxLines = maxLines;
    }

    private List<String> lines(int width) {
        if (width != wrappedWidth) {
            lines = Style.wrap(getFontMetrics(Style.small()), text, Math.max(40, width - 16), maxLines);
            wrappedWidth = width;
        }
        return lines;
    }

    @Override public int heightFor(int width) { return lines(width).size() * (getFontMetrics(Style.small()).getHeight() + 1); }

    @Override public Dimension getPreferredSize() { return new Dimension(300, heightFor(getWidth() > 0 ? getWidth() : 300)); }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = Style.prepare(graphics);
        try {
            g.setFont(Style.small());
            FontMetrics metrics = g.getFontMetrics();
            g.setColor(Style.alpha(Style.accent(), 180));
            g.fill(new Ellipse2D.Double(2, metrics.getAscent() / 2.0 + 1, 5, 5));
            int y = metrics.getAscent();
            for (String line : lines(getWidth())) {
                Style.text(g, line, 16, y, Style.small(), Style.mix(Style.muted(), Style.text(), 0.35));
                y += metrics.getHeight() + 1;
            }
        } finally {
            g.dispose();
        }
    }
}
