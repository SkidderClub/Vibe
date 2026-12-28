package dev.vibe.launcher.ui;

import dev.vibe.launcher.app.LauncherController;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.install.ChangelogSection;
import dev.vibe.launcher.versions.Changelog;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/** Home: the player preview with Vibe's ESP, a greeting and what changed in Vibe. */
final class HomePage extends JPanel {
    private static final long serialVersionUID = 1L;
    private final LauncherController controller;
    private final PlayerPreview preview = new PlayerPreview();
    private final Label greeting = new Label("", Style.font(Font.BOLD, 30f), Label.Tone.TEXT);
    private final Stack.Panel chips = Stack.row(8);
    private final Stack.Panel news = Stack.column(10);
    private final Stack.Panel newsColumn;
    private static final int NEWS_DAYS = 3;
    private List<Changelog.Entry> shownHistory;

    HomePage(LauncherController controller, Runnable openChangelog) {
        super(new BorderLayout());
        this.controller = controller;
        setOpaque(false);

        JPanel hero = new JPanel(null) {
            private static final long serialVersionUID = 1L;
            @Override public void doLayout() {
                Component header = getComponent(0);
                Dimension size = header.getPreferredSize();
                header.setBounds(30, 26, Math.min(getWidth() - 60, Math.max(size.width, 360)), size.height);
                Component toggle = getComponent(1);
                Dimension toggleSize = toggle.getPreferredSize();
                toggle.setBounds(30, getHeight() - toggleSize.height - 22, toggleSize.width, toggleSize.height);
                // The player stands below the greeting so the ESP name never collides with it.
                int top = 26 + size.height + 8;
                preview.setBounds(0, top, getWidth(), Math.max(0, getHeight() - top - 8));
            }
        };
        hero.setOpaque(false);
        Stack.Panel header = Stack.column(6);
        Label welcome = new Label(I18n.t("WELCOME BACK"), Style.font(Font.BOLD, 11.5f), Label.Tone.ACCENT);
        header.add(welcome);
        header.add(greeting);
        header.add(Stack.space(4));
        header.add(chips);
        hero.add(header);
        FlatButton espToggle = new FlatButton(I18n.t("ESP preview"), Icons.SHIELD, FlatButton.Kind.GHOST, null).height(32);
        espToggle.setAction(() -> {
            boolean next = !controller.settings().espPreview();
            controller.settings().setEspPreview(next);
            espToggle.setSelected(next);
            preview.setEsp(next);
        });
        espToggle.setSelected(controller.settings().espPreview());
        espToggle.setToolTipText(I18n.t("Show Vibe's default 2D ESP around the preview. Drag the player to rotate it."));
        hero.add(espToggle);
        hero.add(preview);
        add(hero, BorderLayout.CENTER);

        newsColumn = Stack.column(0);
        newsColumn.setBorder(BorderFactory.createEmptyBorder(24, 0, 24, 24));
        Card card = new Card(true, 12, 18, 18);
        card.fill(() -> Style.alpha(Style.surface(), 235));
        Stack.Panel newsHeader = Stack.row(8);
        newsHeader.add(Label.heading(I18n.t("What's new")), Stack.FILL);
        newsHeader.add(new FlatButton(I18n.t("Full changelog"), Icons.LIST, FlatButton.Kind.GHOST, openChangelog).height(32));
        card.add(newsHeader);
        JScrollPane scroll = Scroll.of(news);
        card.add(scroll, Stack.FILL);
        newsColumn.add(card, Stack.FILL);
        add(newsColumn, BorderLayout.EAST);

        preview.setEsp(controller.settings().espPreview());
        controller.addListener(event -> {
            switch (event) {
                case SKIN: case ACCOUNTS: refreshPlayer(); break;
                case VERSIONS: refreshChips(); rebuildNews(); break;
                case STATE: case SETTINGS: refreshMotion(); break;
                default: break;
            }
        });
        refreshPlayer();
        refreshChips();
        rebuildNews();
        refreshMotion();
    }

    void setWindowVisible(boolean visible) { preview.setWindowVisible(visible); }

    void setCompact(boolean compact) {
        newsColumn.setPreferredSize(new Dimension(compact ? 320 : 390, 10));
        revalidate();
    }

    private void refreshPlayer() {
        preview.setSkin(controller.skin());
        preview.setPlayerName(controller.displayName());
        greeting.setText(controller.displayName());
    }

    private void refreshMotion() {
        boolean running = controller.state() == LauncherController.State.RUNNING;
        preview.setAnimate(controller.settings().animations() && !running);
    }

    private void refreshChips() {
        chips.removeAll();
        boolean fabric = controller.mode().isFabric264();
        chips.add(new Chip(fabric ? "Minecraft 26.4" : "Minecraft 1.8.9", Icons.CUBE));
        chips.add(new Chip(fabric ? "Fabric" : "Forge + OptiFine", Icons.MODS));
        String version = controller.vibeVersion();
        if (!version.isEmpty()) chips.add(new Chip("Vibe " + version, Icons.SHIELD));
        chips.revalidate();
        chips.repaint();
    }

    private void rebuildNews() {
        List<Changelog.Entry> history = controller.mode().isFabric264() ? controller.history() : java.util.Collections.<Changelog.Entry>emptyList();
        if (!history.isEmpty() && history == shownHistory) return;
        shownHistory = history;
        news.removeAll();
        if (!history.isEmpty()) {
            // The newest days; the changelog page has the rest.
            for (Changelog.Entry entry : history.subList(0, Math.min(NEWS_DAYS, history.size()))) {
                Label day = new Label(I18n.date(entry.title), Style.bodyBold(), Label.Tone.TEXT);
                day.setBorder(BorderFactory.createEmptyBorder(news.getComponentCount() == 0 ? 0 : 10, 0, 0, 0));
                news.add(day);
                ChangelogPage.addGroups(news, entry, 5);
            }
            news.revalidate();
            news.repaint();
            return;
        }
        List<ChangelogSection> sections = controller.changelog();
        if (sections.isEmpty()) {
            news.add(Label.body(controller.sourceInstalled() ? I18n.t("No release notes found for this Vibe version.")
                    : I18n.t("The release notes appear once a Vibe version has been downloaded.")));
        }
        for (ChangelogSection section : sections) {
            Label heading = new Label(section.title, Style.smallBold(), Label.Tone.ACCENT);
            heading.setBorder(BorderFactory.createEmptyBorder(news.getComponentCount() == 0 ? 0 : 8, 0, 0, 0));
            news.add(heading);
            int shown = 0;
            for (String entry : section.entries) {
                news.add(new Bullet(entry, 5));
                if (++shown >= 12) break;
            }
        }
        news.revalidate();
        news.repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = Style.prepare(graphics);
        try {
            int w = getWidth(), h = getHeight();
            g.setPaint(new GradientPaint(0, 0, Style.mix(Style.background(), Style.accent(), 0.06), 0, h, Style.background()));
            g.fillRect(0, 0, w, h);
            // Static waves: the launcher's take on Vibe's menu shader, without burning CPU.
            g.setStroke(new java.awt.BasicStroke(1.3f));
            for (int wave = 0; wave < 4; wave++) {
                Path2D path = new Path2D.Double();
                for (int x = 0; x <= w; x += 6) {
                    double y = h * (0.62 + wave * 0.05) + Math.sin(x * 0.0085 + wave * 1.7) * (26 + wave * 10) + Math.cos(x * 0.0035 + wave) * 16;
                    if (x == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                g.setColor(Style.alpha(Style.accent(), 16 + wave * 5));
                g.draw(path);
            }
        } finally {
            g.dispose();
        }
    }

    /** A small rounded fact chip under the greeting. */
    private static final class Chip extends JComponent {
        private static final long serialVersionUID = 1L;
        private final String text;
        private final Icons icon;
        Chip(String text, Icons icon) { this.text = text; this.icon = icon; }
        @Override public Dimension getPreferredSize() { return new Dimension(getFontMetrics(Style.smallBold()).stringWidth(text) + 40, 28); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = Style.prepare(graphics);
            try {
                Style.panel(g, 0, 0, getWidth(), getHeight(), 14, Style.alpha(Style.surface(), 220), Style.border());
                icon.paint(g, 10, (getHeight() - 14) / 2.0, 14, Style.accent());
                Style.textMiddle(g, text, 30, 0, getHeight(), Style.smallBold(), Style.text());
            } finally {
                g.dispose();
            }
        }
    }
}
