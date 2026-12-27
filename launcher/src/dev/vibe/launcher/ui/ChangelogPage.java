package dev.vibe.launcher.ui;

import dev.vibe.launcher.app.LauncherController;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.install.ChangelogSection;
import dev.vibe.launcher.versions.Changelog;
import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JPanel;

/** Every update of Vibe, newest first. */
final class ChangelogPage extends JPanel {
    private static final long serialVersionUID = 1L;
    private final LauncherController controller;
    private final Stack.Panel entries = Stack.column(12);
    private List<Changelog.Entry> shown;

    ChangelogPage(LauncherController controller) {
        super(new BorderLayout());
        this.controller = controller;
        setOpaque(false);
        Stack.Panel body = Pages.body(18);
        body.add(Label.title(I18n.t("Changelog")));
        body.add(entries);
        add(Scroll.of(body), BorderLayout.CENTER);
        controller.addListener(event -> { if (event == LauncherController.Event.VERSIONS) rebuild(); });
        rebuild();
    }

    private void rebuild() {
        List<Changelog.Entry> history = controller.history();
        // Version events are frequent; keep the page and its scroll position unless the text changed.
        if (history == shown) return;
        shown = history;
        entries.removeAll();
        for (Changelog.Entry entry : history) {
            Card card = Card.column(8, 20);
            Stack.Panel heading = Stack.row(10);
            heading.add(Label.heading(I18n.date(entry.title)));
            if (!entry.detail.isEmpty()) heading.add(new Label(I18n.date(entry.detail), Style.small(), Label.Tone.MUTED));
            card.add(heading);
            addGroups(card, entry, Integer.MAX_VALUE);
            entries.add(card);
        }
        entries.revalidate();
        entries.repaint();
    }

    /** Adds the headings and changes of one entry; {@code maxLines} shortens long changes. */
    static void addGroups(Stack.Panel target, Changelog.Entry entry, int maxLines) {
        for (ChangelogSection group : entry.groups) {
            if (!group.title.isEmpty()) target.add(new Label(I18n.t(group.title), Style.smallBold(), Label.Tone.ACCENT));
            for (String change : group.entries) target.add(new Bullet(change, maxLines));
        }
    }
}
