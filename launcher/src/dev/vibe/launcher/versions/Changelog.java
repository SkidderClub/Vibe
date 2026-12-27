package dev.vibe.launcher.versions;

import dev.vibe.launcher.VibeLauncher;
import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.FileUtil;
import dev.vibe.launcher.core.Http;
import dev.vibe.launcher.core.Text;
import dev.vibe.launcher.install.ChangelogSection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Vibe's whole history from {@code docs/CHANGELOG.md}.
 *
 * <p>The newest copy comes from GitHub and is cached. Without a connection the
 * cached copy is used, then the one packed into the launcher JAR.</p>
 */
public final class Changelog {
    /** One day or version, with its changes grouped under headings such as "New". */
    public static final class Entry {
        /** A date or a version. */
        public final String title;
        /** The date of a version or the edition a day belongs to; may be empty. */
        public final String detail;
        public final List<ChangelogSection> groups;

        Entry(String title, String detail, List<ChangelogSection> groups) {
            this.title = title;
            this.detail = detail;
            this.groups = Collections.unmodifiableList(groups);
        }
    }

    private static final String URL = "https://raw.githubusercontent.com/" + VibeLauncher.RELEASES_OWNER + "/"
            + VibeLauncher.RELEASES_REPOSITORY + "/main/docs/CHANGELOG.md";
    private static final String BUNDLED = "/vibe-changelog.md";
    private static final int LIMIT = 4 * 1024 * 1024;
    private static final String UNRELEASED = "Unreleased";
    private static final Pattern DATE = Pattern.compile("\\d{1,2} [A-Z][a-z]+ \\d{4}");

    private final Path cache;
    private final AppLog log;

    public Changelog(Path cache, AppLog log) {
        this.cache = cache;
        this.log = log;
    }

    /** The copy available without a connection. */
    public List<Entry> local() {
        if (Files.isRegularFile(cache)) {
            try {
                List<Entry> entries = parse(new String(Files.readAllBytes(cache), StandardCharsets.UTF_8));
                if (!entries.isEmpty()) return entries;
            } catch (IOException error) {
                log.warn("The cached changelog is unreadable", error);
            }
        }
        return bundled();
    }

    static List<Entry> bundled() {
        try (InputStream input = Changelog.class.getResourceAsStream(BUNDLED)) {
            if (input == null) return Collections.emptyList();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) >= 0; ) output.write(buffer, 0, count);
            return parse(new String(output.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException error) {
            return Collections.emptyList();
        }
    }

    /** Reads the newest changelog from GitHub; an empty list means nothing better than {@link #local()} is available. */
    public List<Entry> fetch() {
        try {
            String markdown = Http.getText(URL, LIMIT);
            List<Entry> entries = parse(markdown);
            if (entries.isEmpty()) return entries;
            try {
                FileUtil.writeText(cache, markdown);
            } catch (IOException error) {
                log.warn("Could not cache the changelog", error);
            }
            return entries;
        } catch (IOException error) {
            log.warn("Could not read the changelog from GitHub: " + Text.describe(error));
            return Collections.emptyList();
        }
    }

    /**
     * Splits the document into days and versions. A dated {@code ###} heading is an
     * entry of its own; every other heading groups the changes below it.
     */
    static List<Entry> parse(String markdown) {
        List<Entry> result = new ArrayList<Entry>();
        String version = null, title = null, detail = "", group = "";
        List<ChangelogSection> groups = new ArrayList<ChangelogSection>();
        List<String> changes = new ArrayList<String>();
        StringBuilder change = null;
        for (String raw : (markdown + "\n## ").split("\r?\n", -1)) {
            String line = raw.trim();
            if (line.startsWith("##")) {
                if (change != null) changes.add(ChangelogSection.plain(change.toString()));
                change = null;
                if (!changes.isEmpty()) groups.add(new ChangelogSection(group, changes));
                changes = new ArrayList<String>();
                String heading = ChangelogSection.plain(line.replaceFirst("^#+", ""));
                boolean isVersion = !line.startsWith("###");
                if (isVersion || DATE.matcher(heading).matches()) {
                    if (title != null && !groups.isEmpty()) result.add(new Entry(title, detail, groups));
                    groups = new ArrayList<ChangelogSection>();
                    group = "";
                    title = heading;
                    if (isVersion) version = heading;
                    detail = isVersion || UNRELEASED.equals(version) ? "" : version;
                } else {
                    group = heading;
                }
            } else if (title == null || line.isEmpty()) {
                continue;
            } else if (line.startsWith("- ") || line.startsWith("* ")) {
                if (change != null) changes.add(ChangelogSection.plain(change.toString()));
                change = new StringBuilder(line.substring(2).trim());
            } else if (change != null) {
                change.append(' ').append(line);
            } else if (DATE.matcher(line).matches()) {
                detail = line;
            }
        }
        return Collections.unmodifiableList(result);
    }
}
