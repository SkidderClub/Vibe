package dev.vibe.launcher.app;

import dev.vibe.launcher.VibeLauncher;
import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.AppPaths;
import dev.vibe.launcher.core.ErrorCode;
import dev.vibe.launcher.core.FileUtil;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.core.LauncherException;
import dev.vibe.launcher.core.Platform;
import dev.vibe.launcher.core.Progress;
import dev.vibe.launcher.core.Settings;
import dev.vibe.launcher.core.Text;
import dev.vibe.launcher.core.Version;
import dev.vibe.launcher.game.AccountVault;
import dev.vibe.launcher.game.BundledMods;
import dev.vibe.launcher.game.ExtensionLibrary;
import dev.vibe.launcher.game.FailureAnalyzer;
import dev.vibe.launcher.game.GameProfile;
import dev.vibe.launcher.game.GameSession;
import dev.vibe.launcher.game.LaunchMode;
import dev.vibe.launcher.game.ModLibrary;
import dev.vibe.launcher.game.PublishedExtension;
import dev.vibe.launcher.game.Theme;
import dev.vibe.launcher.install.ChangelogSection;
import dev.vibe.launcher.install.LauncherUpdater;
import dev.vibe.launcher.install.RuntimeManager;
import dev.vibe.launcher.minecraft.FabricRuntime;
import dev.vibe.launcher.minecraft.GameRuntime;
import dev.vibe.launcher.minecraft.LaunchCommand;
import dev.vibe.launcher.skin.SkinService;
import dev.vibe.launcher.versions.Changelog;
import dev.vibe.launcher.versions.ReleaseCatalog;
import dev.vibe.launcher.versions.ReleaseNotes;
import dev.vibe.launcher.versions.VersionStore;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.swing.SwingUtilities;

/**
 * The launcher's state and every operation the interface can trigger.
 *
 * <p>Vibe itself is a published JAR: the launcher downloads versions from
 * {@code SkidderClub/Vibe} releases, keeps them under {@code versions/} and links
 * the chosen one into {@code mods/}. Minecraft, Forge and OptiFine are prepared
 * separately once, so launching later needs no source checkout or Gradle.</p>
 *
 * <p>Long-running work runs on one worker thread, so downloads, version changes
 * and launches never overlap; listeners are notified on the Swing thread.</p>
 */
public final class LauncherController {
    public enum Event { STATE, ACCOUNTS, MODS, THEME, VERSIONS, LAUNCHER_UPDATE, SETTINGS, SKIN }

    public enum State { IDLE, PREPARING, STARTING, RUNNING, STOPPING }

    public interface Listener { void changed(Event event); }

    public interface Notifier {
        void notify(Notice notice);
    }

    /** A toast: level, text, an optional action and, for errors, a link to the fix. */
    public static final class Notice {
        public enum Level { INFO, SUCCESS, WARNING, ERROR }
        public final Level level;
        public final String title, message, actionLabel;
        public final Runnable action;
        /** The error code shown in the title, or {@code null}. */
        public final ErrorCode code;
        /** Opens the error guide at {@link #code}; {@code null} when there is nothing to look up. */
        public final Runnable help;
        /** Action marker: the interface opens its console page. */
        public static final Runnable SHOW_CONSOLE = () -> { };
        public Notice(Level level, String title, String message, String actionLabel, Runnable action) {
            this(level, title, message, actionLabel, action, null, null);
        }
        public Notice(Level level, String title, String message, String actionLabel, Runnable action, ErrorCode code, Runnable help) {
            this.level = level; this.title = title; this.message = message; this.actionLabel = actionLabel; this.action = action; this.code = code; this.help = help;
        }
    }

    /** The last failed download, version change or launch, shown in the play bar until the next attempt. */
    public static final class Failure {
        public final ErrorCode code;
        public final String detail;
        Failure(ErrorCode code, String detail) { this.code = code; this.detail = detail; }
    }

    private static final long MB = 1024L * 1024L;
    private static final long MINECRAFT_SPACE = 1600L * MB;
    private static final long JAVA_SPACE = 700L * MB;
    private static final long VERSION_SPACE = 300L * MB;

    private final AppPaths paths;
    private final Settings settings;
    private final AppLog log;
    private final ReleaseCatalog catalog;
    private final VersionStore versions;
    private final GameRuntime runtime;
    private final FabricRuntime fabricRuntime;
    private final RuntimeManager runtimes;
    private final LauncherUpdater updater;
    private final SkinService skins;
    private final GameProfile profile;
    private final GameProfile fabricProfile;
    private final ModLibrary mods;
    private final ModLibrary fabricMods;
    private final BundledMods bundledMods;
    private final ModLibrary extensionMods;
    private final ExtensionLibrary extensions;
    private final ModLibrary fabricExtensionMods;
    private final ExtensionLibrary fabricExtensions;
    private final ConsoleBuffer console = new ConsoleBuffer();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<Listener>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Vibe launcher worker");
        thread.setDaemon(true);
        return thread;
    });
    private volatile Notifier notifier;

    private volatile State state = State.IDLE;
    private volatile String progressTitle = "", progressDetail = "";
    private volatile double progress = -1;
    private volatile Failure lastFailure;
    private volatile boolean launchQueued;
    /** Guards the hand-off between a queued Play click and the preparing task. */
    private final Object queueLock = new Object();
    private boolean queueOpen;
    private volatile Future<?> task;
    private volatile Runnable exit = () -> System.exit(0);
    private volatile GameSession session;
    private volatile LaunchMode runningMode;
    private volatile long lastActivity;

    private volatile Theme theme;
    private volatile LaunchMode mode;
    private volatile List<AccountVault.Account> accounts = Collections.emptyList();
    private volatile String accountsError = "";
    private volatile ErrorCode accountsCode;
    private volatile List<ModLibrary.Mod> modList = Collections.emptyList();
    private volatile List<ExtensionLibrary.Entry> extensionList = Collections.emptyList();
    private volatile List<ReleaseCatalog.Release> releases = Collections.emptyList();
    private volatile List<VersionStore.Installed> versionList = Collections.emptyList();
    private volatile String releasesError = "";
    private volatile boolean releasesBusy;
    private volatile List<ChangelogSection> changelog = Collections.emptyList();
    private final Changelog changelogSource;
    private volatile List<Changelog.Entry> history;
    private volatile LauncherUpdater.Release launcherUpdate;
    private volatile String launcherUpdateStatus = "";
    private volatile SkinService.Skin skin;

    public LauncherController(AppPaths paths, Settings settings, AppLog log) {
        this.paths = paths;
        this.settings = settings;
        this.log = log;
        this.catalog = new ReleaseCatalog(paths.releasesCache(), log);
        this.changelogSource = new Changelog(paths.changelogCache(), log);
        this.history = changelogSource.local();
        this.versions = new VersionStore(paths, settings, log);
        this.runtime = new GameRuntime(paths, log);
        this.bundledMods = new BundledMods(paths.profile264().resolve("mods"), paths.profile264().resolve("vibe").resolve("mods.properties"));
        this.fabricRuntime = new FabricRuntime(paths, log, bundledMods);
        this.runtimes = new RuntimeManager(paths, settings, log);
        this.updater = new LauncherUpdater(paths, log);
        this.skins = new SkinService(paths.skinCache(), log);
        this.profile = new GameProfile(paths.profile());
        this.fabricProfile = new GameProfile(paths.profile264());
        this.mods = new ModLibrary(profile.mods());
        this.fabricMods = new ModLibrary(paths.profile264().resolve("mods"), true);
        this.extensionMods = new ModLibrary(profile.vibe().resolve("extensions-jar"));
        this.extensions = new ExtensionLibrary(extensionMods, profile.vibe().resolve("extensions.properties"));
        Path fabricVibe = paths.profile264().resolve("vibe");
        this.fabricExtensionMods = new ModLibrary(fabricVibe.resolve("extensions-jar"));
        this.fabricExtensions = new ExtensionLibrary(fabricExtensionMods, fabricVibe.resolve("extensions.properties"), true);
        Theme shared = profile.readTheme();
        this.theme = shared != null ? shared : Theme.parse(settings.theme());
        this.mode = LaunchMode.parse(settings.launchMode());
        this.extensionList = activeExtensions().list(activeExtensionMods().list());
        log.addListener((level, message) -> {
            if (!"INFO".equals(level)) console.append("[Launcher] " + level + ": " + message);
        });
    }

    // ---- lifecycle ---------------------------------------------------------

    /** Loads local state and starts the background checks; call once the window is visible. */
    public void start(boolean updateFailed, boolean updated) {
        reloadAccounts();
        reloadMods();
        refreshVersionList();
        refreshNotes();
        console.append("[Launcher] " + VibeLauncher.PRODUCT + " " + VibeLauncher.VERSION + ", Java " + System.getProperty("java.version")
                + ", " + System.getProperty("os.name"));
        GameSession attached = GameSession.reattach(paths.sessionFile(), sessionListener());
        if (attached != null) {
            session = attached;
            if (attached.reachedGame()) setState(State.RUNNING, I18n.t("Vibe is running"), "", 1);
            else setState(State.STARTING, I18n.t("Starting Minecraft"), loadingMods(), 0.05);
            console.append("[Launcher] Reconnected to the running game.");
        }
        worker.execute(() -> {
            versions.cleanLeftovers();
            updater.cleanUp();
        });
        if (updated) {
            notice(Notice.Level.SUCCESS, I18n.t("Launcher updated"),
                    I18n.t("Vibe Launcher {0} is installed.", VibeLauncher.VERSION), null, null);
        } else if (updateFailed) {
            notice(Notice.Level.WARNING, I18n.t("Launcher update failed"),
                    I18n.t("The launcher JAR could not be replaced. You can download the new JAR from GitHub."), null, null);
        }
        boolean fabric = mode.isFabric264();
        boolean setupNeeded = versionList.isEmpty() || !(fabric ? fabricRuntime.isReady() : runtime.isReady());
        // Never touch downloaded files while a game started earlier is still using them.
        if (attached == null) {
            submit(I18n.t("Checking for launcher updates"), false, () -> checkLauncherUpdate(!updateFailed),
                    setupNeeded || settings.followsLatestVibeVersion(fabric));
        } else {
            worker.execute(() -> {
                checkLauncherUpdate(false);
                loadReleases();
            });
        }
    }

    /** Stops background work. Downloads are interrupted so no half-written file stays behind. */
    public void shutdown() {
        worker.shutdownNow();
        try { worker.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }

    /** How the launcher exits after a self-update; the window saves its bounds first. */
    public void setExit(Runnable exit) { this.exit = exit; }

    // ---- listeners -------------------------------------------------------

    public void addListener(Listener listener) { listeners.add(listener); }
    public void setNotifier(Notifier notifier) { this.notifier = notifier; }
    public ConsoleBuffer console() { return console; }

    private void fire(final Event event) {
        SwingUtilities.invokeLater(() -> { for (Listener listener : listeners) listener.changed(event); });
    }

    private void notice(Notice.Level level, String title, String message, String actionLabel, Runnable action) {
        notice(new Notice(level, title, message, actionLabel, action));
    }

    private void notice(final Notice notice) {
        SwingUtilities.invokeLater(() -> { Notifier current = notifier; if (current != null) current.notify(notice); });
    }

    // ---- failures ----------------------------------------------------------

    private void fail(String context, Throwable error, ErrorCode fallback, boolean blocking, String actionLabel, Runnable action) {
        ErrorCode code = ErrorCode.of(error, fallback);
        log.error(code.id() + " " + context, error);
        report(code, context + ": " + Text.describe(error), blocking, actionLabel, action);
    }

    private void report(ErrorCode code, String detail, boolean blocking, String actionLabel, Runnable action) {
        if (blocking) lastFailure = new Failure(code, detail);
        console.append("[Launcher] " + code.heading() + " \u2013 " + code.hint());
        console.append("[Launcher] " + I18n.t("Help: {0}", code.helpUrl()));
        Runnable help = code == ErrorCode.OPEN_FAILED ? null : () -> openHelp(code);
        notice(new Notice(Notice.Level.ERROR, code.heading(), detail + "\n" + code.hint(), actionLabel, action, code, help));
        if (blocking) fire(Event.STATE);
    }

    public void openHelp(ErrorCode code) { browse(code == null ? ErrorCode.HELP_URL : code.helpUrl()); }

    // ---- getters ---------------------------------------------------------

    public Settings settings() { return settings; }
    public AppPaths paths() { return paths; }
    /** The game folder of the selected edition. */
    public GameProfile profile() { return mode.isFabric264() ? fabricProfile : profile; }
    public AppLog log() { return log; }
    public State state() { return state; }
    public boolean busy() { return state != State.IDLE; }
    public String progressTitle() { return progressTitle; }
    public String progressDetail() { return progressDetail; }
    public double progress() { return progress; }
    public Failure lastFailure() { return lastFailure; }
    public boolean launchQueued() { return launchQueued; }
    public boolean canQueueLaunch() { synchronized (queueLock) { return queueOpen && !launchQueued; } }
    public LaunchMode runningMode() { return runningMode; }
    public Theme theme() { return theme; }
    public LaunchMode mode() { return mode; }
    public List<AccountVault.Account> accounts() { return accounts; }
    public String accountsError() { return accountsError; }
    public ErrorCode accountsCode() { return accountsCode; }
    public List<ModLibrary.Mod> mods() { return modList; }
    public List<ExtensionLibrary.Entry> extensions() { return extensionList; }
    public LauncherUpdater.Release launcherUpdate() { return launcherUpdate; }
    public String launcherUpdateStatus() { return launcherUpdateStatus; }
    public Path logFile() { return log.file(); }

    // ---- versions ---------------------------------------------------------

    /** Published versions, newest first; may come from the cache when GitHub is unreachable. */
    public List<ReleaseCatalog.Release> releases() { return releases; }
    public List<VersionStore.Installed> installedVersions() { return versionList; }
    public String releasesError() { return releasesError; }
    public boolean releasesBusy() { return releasesBusy; }
    public VersionStore.Installed selectedVersion() {
        return versions.installed(settings.selectedVibeVersion(mode.isFabric264()), mode.isFabric264());
    }
    public Path versionsFolder() { return paths.versions(); }

    /** The selected version's display version, or "" when none is installed. */
    public String vibeVersion() {
        VersionStore.Installed selected = selectedVersion();
        if (selected != null) return selected.displayVersion();
        return versionList.isEmpty() ? "" : versionList.get(0).displayVersion();
    }

    /** The selected tag, or "" when none is installed. */
    public String installedRevision() {
        VersionStore.Installed selected = selectedVersion();
        if (selected != null) return selected.tag;
        return versionList.isEmpty() ? "" : versionList.get(0).tag;
    }

    public boolean sourceInstalled() { return !versionList.isEmpty(); }

    /** Whether a newer release exists than the selected one. */
    public boolean updateAvailable() {
        ReleaseCatalog.Release newest = latestRelease();
        VersionStore.Installed selected = selectedVersion();
        return newest != null && selected != null && Version.isNewer(newest.version(), selected.version);
    }

    /** The newest playable release, including development builds. */
    public ReleaseCatalog.Release latestRelease() {
        return ReleaseCatalog.latest(releases, mode.isFabric264());
    }

    public ReleaseCatalog.Release release(String tag) {
        if (tag == null) return null;
        for (ReleaseCatalog.Release release : releases) if (release.tag.equalsIgnoreCase(tag)) return release;
        return null;
    }

    /** Release notes stored with an installed version. */
    public List<ChangelogSection> notes(String tag) {
        List<ChangelogSection> sections = versions.notes(tag);
        if (!sections.isEmpty()) return sections;
        ReleaseCatalog.Release release = release(tag);
        return release == null ? Collections.<ChangelogSection>emptyList() : ReleaseNotes.parse(release.body);
    }

    /** The selected version's release notes, else the newest release's notes. */
    public List<ChangelogSection> changelog() {
        List<ChangelogSection> sections = changelog;
        return sections.isEmpty() && release(installedRevision()) != null
                ? ReleaseNotes.parse(release(installedRevision()).body) : sections;
    }

    /** Every update of Vibe, newest first. */
    public List<Changelog.Entry> history() { return history; }

    private void refreshVersionList() {
        versionList = versions.listInstalled(mode.isFabric264());
    }

    private void refreshNotes() {
        VersionStore.Installed selected = selectedVersion();
        List<ChangelogSection> sections = selected == null
                ? Collections.<ChangelogSection>emptyList() : versions.notes(selected.tag);
        if (sections.isEmpty()) {
            ReleaseCatalog.Release newest = versionList.isEmpty() ? latestRelease() : release(installedRevision());
            if (newest != null) sections = ReleaseNotes.parse(newest.body);
        }
        changelog = sections;
    }

    public void refreshReleases() {
        if (state != State.IDLE) return;
        worker.execute(this::loadReleases);
    }

    /** Reads GitHub (or the cache) and updates the version page; never throws. */
    private void loadReleases() {
        releasesBusy = true;
        fire(Event.VERSIONS);
        try {
            List<Changelog.Entry> newest = changelogSource.fetch();
            if (!newest.isEmpty()) history = newest;
            ReleaseCatalog.Snapshot snapshot = catalog.fetch();
            releases = snapshot.releases;
            releasesError = snapshot.warning == null ? "" : snapshot.warning;
        } catch (IOException error) {
            if (LauncherException.cancelled(error)) return;
            ErrorCode code = ErrorCode.of(error, ErrorCode.UNEXPECTED_RESPONSE);
            releasesError = Text.describe(error) + " (" + code.id() + ")";
            log.warn(code.id() + " Could not read the Vibe release list: " + Text.describe(error));
        } finally {
            releasesBusy = false;
        }
        refreshNotes();
        fire(Event.VERSIONS);
    }

    /** Downloads a release (when needed) and makes it the version in {@code mods/}. */
    public void installVersion(final ReleaseCatalog.Release release) {
        if (release == null) return;
        if (refuseWhileRunning()) return;
        if (state != State.IDLE) return;
        lastFailure = null;
        boolean fabric = mode.isFabric264();
        setState(State.PREPARING, I18n.t("Downloading Vibe {0}", release.version()), "", -1);
        task = worker.submit(() -> {
            try {
                VersionStore.Installed installed = ensureVersion(release, fabric, 0.9);
                selectManualVersion(installed);
                refreshVersionList();
                refreshNotes();
                fire(Event.VERSIONS);
                notice(Notice.Level.SUCCESS, I18n.t("Vibe {0} is ready", installed.displayVersion()),
                        I18n.t("It starts with the next Play."), null, null);
            } catch (Exception error) {
                if (!LauncherException.cancelled(error) && !Thread.currentThread().isInterrupted()) {
                    fail(I18n.t("Vibe {0} could not be installed", release.version()), error, ErrorCode.VIBE_DOWNLOAD, true,
                            I18n.t("Show console"), Notice.SHOW_CONSOLE);
                }
            }
            setState(State.IDLE, "", "", -1);
        });
    }

    /** Switches to an already installed version. */
    public void useVersion(final String tag) {
        if (tag == null || tag.isEmpty()) return;
        if (refuseWhileRunning()) return;
        if (state != State.IDLE) return;
        lastFailure = null;
        boolean fabric = mode.isFabric264();
        setState(State.PREPARING, I18n.t("Switching to Vibe {0}", displayTag(tag)), "", -1);
        task = worker.submit(() -> {
            try {
                VersionStore.Installed installed = versions.installed(tag, fabric);
                if (installed == null) throw new LauncherException(ErrorCode.SOURCE_DAMAGED, I18n.t("Vibe {0} is not installed.", tag));
                selectManualVersion(installed);
                refreshVersionList();
                refreshNotes();
                fire(Event.VERSIONS);
            } catch (Exception error) {
                fail(I18n.t("Could not switch the Vibe version"), error, ErrorCode.FILE_ERROR, true, I18n.t("Show console"), Notice.SHOW_CONSOLE);
            }
            setState(State.IDLE, "", "", -1);
        });
    }

    private void selectManualVersion(VersionStore.Installed installed) throws IOException {
        ReleaseCatalog.Release newest = latestRelease();
        boolean fabric = mode.isFabric264();
        selectInstalled(installed, fabric);
        boolean pin = newest == null || Version.isNewer(newest.version(), installed.version);
        settings.setPinnedVibeVersion(fabric, pin ? installed.tag : "");
    }

    private void selectInstalled(VersionStore.Installed installed, boolean fabric) throws IOException {
        if (fabric) versions.selectFabric(installed);
        else versions.select(installed.tag, modsDir());
    }

    /** Deletes a downloaded version; the active one falls back to the newest remaining. */
    public void removeVersion(final String tag) {
        if (tag == null || tag.isEmpty()) return;
        if (refuseWhileRunning()) return;
        if (state != State.IDLE) return;
        lastFailure = null;
        boolean fabric = mode.isFabric264();
        setState(State.PREPARING, I18n.t("Removing Vibe {0}", displayTag(tag)), "", -1);
        task = worker.submit(() -> {
            try {
                boolean active = tag.equalsIgnoreCase(settings.selectedVibeVersion(fabric));
                versions.remove(tag, fabric);
                if (tag.equalsIgnoreCase(settings.pinnedVibeVersion(fabric))) settings.setPinnedVibeVersion(fabric, "");
                if (active) {
                    List<VersionStore.Installed> remaining = versions.listInstalled(fabric);
                    if (remaining.isEmpty()) {
                        if (fabric) versions.clearActiveFabric();
                        else versions.clearActive(modsDir());
                    } else {
                        selectInstalled(remaining.get(0), fabric);
                    }
                }
                refreshVersionList();
                refreshNotes();
                fire(Event.VERSIONS);
            } catch (Exception error) {
                fail(I18n.t("Vibe {0} could not be removed", displayTag(tag)), error, ErrorCode.FILE_IN_USE, true,
                        I18n.t("Show console"), Notice.SHOW_CONSOLE);
            }
            setState(State.IDLE, "", "", -1);
        });
    }

    /** Switches to the newest release and clears any manual pin. */
    public void updateVibeNow() {
        if (refuseWhileRunning()) return;
        if (state != State.IDLE) return;
        lastFailure = null;
        boolean fabric = mode.isFabric264();
        setState(State.PREPARING, I18n.t("Updating Vibe"), "", -1);
        task = worker.submit(() -> {
            try {
                loadReleases();
                ReleaseCatalog.Release newest = ReleaseCatalog.latest(releases, fabric);
                if (newest == null) {
                    throw new LauncherException(ErrorCode.VIBE_DOWNLOAD,
                            I18n.t("No Vibe version could be found. Check your internet connection and refresh the version list."));
                }
                VersionStore.Installed installed = ensureVersion(newest, fabric, 0.9);
                selectInstalled(installed, fabric);
                settings.setPinnedVibeVersion(fabric, "");
                refreshVersionList();
                refreshNotes();
                fire(Event.VERSIONS);
                notice(Notice.Level.SUCCESS, I18n.t("Vibe updated"), I18n.t("Vibe {0} is ready.", installed.displayVersion()), null, null);
            } catch (Exception error) {
                if (!LauncherException.cancelled(error) && !Thread.currentThread().isInterrupted()) {
                    fail(I18n.t("Vibe could not be updated"), error, ErrorCode.VIBE_DOWNLOAD, true, I18n.t("Show console"), Notice.SHOW_CONSOLE);
                }
            }
            setState(State.IDLE, "", "", -1);
        });
    }

    /** Downloads the selected version again, e.g. after a damaged file. */
    public void reinstallVersion() {
        boolean fabric = mode.isFabric264();
        final VersionStore.Installed selected = selectedVersion();
        if (selected == null) {
            String pinnedTag = settings.pinnedVibeVersion(fabric);
            if (pinnedTag.isEmpty()) updateVibeNow();
            else installVersion(release(pinnedTag));
            return;
        }
        if (refuseWhileRunning()) return;
        if (state != State.IDLE) return;
        lastFailure = null;
        setState(State.PREPARING, I18n.t("Reinstalling Vibe {0}", selected.displayVersion()), "", -1);
        task = worker.submit(() -> {
            try {
                if (releases.isEmpty()) loadReleases();
                ReleaseCatalog.Release release = release(selected.tag);
                if (release == null) {
                    throw new LauncherException(ErrorCode.VIBE_DOWNLOAD,
                            I18n.t("No Vibe version could be found. Check your internet connection and refresh the version list."));
                }
                requireSpace(Collections.singletonMap(paths.versions(), VERSION_SPACE));
                versions.remove(selected.tag, fabric);
                VersionStore.Installed installed = ensureVersion(release, fabric, 0.9);
                selectInstalled(installed, fabric);
                refreshVersionList();
                refreshNotes();
                fire(Event.VERSIONS);
            } catch (Exception error) {
                if (!LauncherException.cancelled(error) && !Thread.currentThread().isInterrupted()) {
                    fail(I18n.t("Vibe could not be reinstalled"), error, ErrorCode.VIBE_DOWNLOAD, true, I18n.t("Show console"), Notice.SHOW_CONSOLE);
                }
            }
            setState(State.IDLE, "", "", -1);
        });
    }

    /** Deletes the game files of the selected edition and prepares them again; versions and saves stay. */
    public void repairRuntime() {
        if (refuseWhileRunning()) return;
        if (state != State.IDLE) return;
        lastFailure = null;
        setState(State.PREPARING, I18n.t("Repairing game files"), "", -1);
        task = worker.submit(() -> {
            try {
                boolean fabric = mode.isFabric264();
                requireSpace(Collections.singletonMap(fabric ? paths.minecraft264() : paths.minecraft(), MINECRAFT_SPACE));
                if (fabric) fabricRuntime.repair(progressRange(0, 1));
                else runtime.repair(progressRange(0, 1));
                notice(Notice.Level.SUCCESS, I18n.t("Game files repaired"), null, null, null);
            } catch (Exception error) {
                if (!LauncherException.cancelled(error) && !Thread.currentThread().isInterrupted()) {
                    fail(I18n.t("The game files could not be repaired"), error, ErrorCode.RUNTIME_INCOMPLETE, true, null, null);
                }
            }
            setState(State.IDLE, "", "", -1);
        });
    }

    private boolean refuseWhileRunning() {
        if (state == State.STARTING || state == State.RUNNING || state == State.STOPPING) {
            notice(new Notice(Notice.Level.WARNING, I18n.t("Minecraft is running"),
                    I18n.t("Close Minecraft to switch versions."), null, null));
            return true;
        }
        return false;
    }

    private Path modsDir() { return profile.mods(); }

    private static String displayTag(String tag) { return tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag; }

    private Progress progressRange(double from, double to) {
        return (message, detail, fraction) -> setProgress(message, detail, fraction < 0 ? -1 : from + (to - from) * fraction);
    }

    /** The account that will be used, or {@code null} for Vibe's own auto-login. */
    public AccountVault.Account selectedAccount() {
        String uuid = settings.selectedUuid();
        if (uuid.isEmpty()) return null;
        for (AccountVault.Account account : accounts) if (account.uuid.equalsIgnoreCase(uuid)) return account;
        return null;
    }

    public AccountVault.Account autoLoginAccount() {
        for (AccountVault.Account account : accounts) if (account.autoLogin) return account;
        return null;
    }

    public String displayName() {
        AccountVault.Account account = selectedAccount();
        if (account == null) account = autoLoginAccount();
        if (account != null) return account.name;
        String gamertag = profile.gamertag();
        return gamertag.isEmpty() ? "Player" : gamertag;
    }

    public SkinService.Skin skin() {
        SkinService.Skin current = skin;
        return current != null ? current : skins.defaultSkin("");
    }

    public SkinService skins() { return skins; }

    // ---- settings --------------------------------------------------------

    public void setMode(LaunchMode next) {
        mode = next;
        settings.setLaunchMode(next.name());
        reloadAccounts();
        reloadMods();
        refreshVersionList();
        refreshNotes();
        fire(Event.VERSIONS);
        fire(Event.SETTINGS);
    }

    public void setTheme(Theme next) {
        theme = next;
        settings.setTheme(next.name());
        try { profile.writeTheme(next); } catch (IOException error) { log.warn("Could not share the theme with Vibe", error); }
        fire(Event.THEME);
    }

    public void settingsChanged() { fire(Event.SETTINGS); }

    // ---- accounts --------------------------------------------------------

    public void reloadAccounts() {
        try {
            accounts = AccountVault.read(mode.isFabric264()
                    ? paths.profile264().resolve("config").resolve("vibe").resolve("accounts")
                    : profile.accounts());
            accountsError = "";
            accountsCode = null;
        } catch (IOException error) {
            accounts = Collections.emptyList();
            accountsCode = ErrorCode.of(error, ErrorCode.ACCOUNT_VAULT);
            accountsError = Text.describe(error);
            log.warn(accountsCode.id() + " Account vault unavailable: " + accountsError);
        }
        if (!settings.selectedUuid().isEmpty() && selectedAccount() == null && accountsError.isEmpty() && !accounts.isEmpty()) {
            settings.setSelectedAccount("", "");
        }
        fire(Event.ACCOUNTS);
        refreshSkin();
    }

    public void selectAccount(AccountVault.Account account) {
        settings.setSelectedAccount(account == null ? "" : account.uuid, account == null ? "" : account.name);
        if (state == State.IDLE && !mode.isFabric264()) writeBridge(LaunchMode.VIBE);
        fire(Event.ACCOUNTS);
        refreshSkin();
    }

    private void refreshSkin() {
        AccountVault.Account account = selectedAccount();
        if (account == null) account = autoLoginAccount();
        final String uuid = account == null ? "" : account.uuid;
        final String name = account == null ? profile.gamertag() : account.name;
        skin = skins.current(uuid, name);
        fire(Event.SKIN);
        if (account == null && name.isEmpty()) return;
        skins.load(uuid, name, account != null && account.microsoft, loaded -> {
            AccountVault.Account now = selectedAccount();
            if (now == null) now = autoLoginAccount();
            String currentUuid = now == null ? "" : now.uuid;
            if (currentUuid.equals(uuid)) {
                skin = loaded;
                fire(Event.SKIN);
            }
        });
    }

    public void openAltManager() { launch(mode.isFabric264() ? LaunchMode.FABRIC_ACCOUNTS : LaunchMode.ACCOUNTS); }

    // ---- mods --------------------------------------------------------------

    private ModLibrary activeMods() { return mode != null && mode.isFabric264() ? fabricMods : mods; }

    private ModLibrary activeExtensionMods() { return mode.isFabric264() ? fabricExtensionMods : extensionMods; }
    private ExtensionLibrary activeExtensions() { return mode.isFabric264() ? fabricExtensions : extensions; }

    public void reloadMods() {
        modList = activeMods().list();
        extensionList = activeExtensions().list(activeExtensionMods().list());
        fire(Event.MODS);
    }

    /** The mods Vibe 26.4 starts with; empty for Vibe Legacy. */
    public List<BundledMods.Mod> bundledMods() { return mode.isFabric264() ? bundledMods.list() : Collections.<BundledMods.Mod>emptyList(); }

    public boolean bundledModEnabled(BundledMods.Mod mod) { return bundledMods.enabled(mod); }

    public void setBundledModEnabled(BundledMods.Mod mod, boolean enabled) {
        try { bundledMods.setEnabled(mod, enabled); }
        catch (IOException error) { fail(I18n.t("Could not change the mod"), error, ErrorCode.FILE_ERROR, false, null, null); }
        fire(Event.MODS);
    }

    /** Switches every included mod on or off. */
    public void setBundledModsEnabled(boolean enabled) {
        try { bundledMods.setAll(enabled); }
        catch (IOException error) { fail(I18n.t("Could not change the mod"), error, ErrorCode.FILE_ERROR, false, null, null); }
        fire(Event.MODS);
    }

    public Path modsFolder() { return activeMods().folder(); }

    public Path extensionsFolder() { return activeExtensionMods().folder(); }

    public void importMods(final List<File> files) { importMods(files, null); }

    public void importMods(final List<File> files, final java.util.function.Consumer<Boolean> imported) {
        if (state == State.PREPARING) notice(Notice.Level.INFO, I18n.t("Mods queued"), I18n.t("They are added as soon as the current step has finished."), null, null);
        worker.execute(() -> {
            try {
                List<File> normal = new ArrayList<File>(), extensionFiles = new ArrayList<File>();
                for (File file : files) {
                    if (file != null && ModLibrary.isExtensionArchive(file)) extensionFiles.add(file);
                    else normal.add(file);
                }
                ModLibrary.ImportResult result = activeMods().importFiles(normal);
                merge(result, activeExtensionMods().importFiles(extensionFiles));
                activeExtensions().imported(result.extensionIds);
                reloadMods();
                if (!result.added.isEmpty()) {
                    notice(Notice.Level.SUCCESS, result.extensionsAdded > 0 ? I18n.t("Extensions added") :
                            result.added.size() == 1 ? I18n.t("Mod added") : I18n.t("{0} mods added", result.added.size()),
                            join(result.added), null, null);
                    log.info("Added mods: " + join(result.added));
                }
                if (!result.rejected.isEmpty()) {
                    final ErrorCode first = result.rejectedCodes.get(0);
                    notice(new Notice(Notice.Level.WARNING, I18n.t("Some files were not added"), join(result.rejected), null, null, first, () -> openHelp(first)));
                }
                if (imported != null) SwingUtilities.invokeLater(() -> imported.accept(result.extensionsAdded > 0));
            } catch (IOException error) {
                fail(I18n.t("Could not add mods"), error, ErrorCode.FILE_ERROR, false, null, null);
            }
        });
    }

    /** One notice covers both the normal mods and the extension JARs in their own folder. */
    private static void merge(ModLibrary.ImportResult target, ModLibrary.ImportResult source) {
        target.extensionsAdded += source.extensionsAdded;
        target.extensionIds.addAll(source.extensionIds);
        target.added.addAll(source.added);
        target.rejected.addAll(source.rejected);
        target.rejectedCodes.addAll(source.rejectedCodes);
    }

    public void setExtensionEnabled(ExtensionLibrary.Entry extension, boolean enabled) {
        ExtensionLibrary library = activeExtensions();
        worker.execute(() -> {
            try { library.setEnabled(extension, enabled, state == State.IDLE); }
            catch (IOException error) { fail(I18n.t("Could not change the extension"), error, ErrorCode.FILE_ERROR, false, null, null); }
            reloadMods();
        });
    }

    public void deleteExtension(ExtensionLibrary.Entry extension) {
        ExtensionLibrary library = activeExtensions();
        worker.execute(() -> {
            try { library.delete(extension); }
            catch (IOException error) { fail(I18n.t("Could not remove the extension"), error, ErrorCode.FILE_ERROR, false, null, null); }
            reloadMods();
        });
    }

    public void setModEnabled(ModLibrary.Mod mod, boolean enabled) {
        try { activeMods().setEnabled(mod, enabled); }
        catch (IOException error) { fail(I18n.t("Could not change the mod"), error, ErrorCode.FILE_ERROR, false, null, null); }
        reloadMods();
    }

    public void deleteMod(ModLibrary.Mod mod) {
        try {
            activeMods().delete(mod);
            log.info("Removed mod " + mod.fileName);
        } catch (IOException error) {
            fail(I18n.t("Could not remove the mod"), error, ErrorCode.FILE_ERROR, false, null, null);
        }
        reloadMods();
    }

    // ---- play ------------------------------------------------------------

    public void play() { launch(mode); }

    private void launch(LaunchMode requested) {
        synchronized (queueLock) {
            if (queueOpen) {
                launchQueued = true;
                runningMode = requested;
                fire(Event.STATE);
                return;
            }
        }
        if (state != State.IDLE) return;
        runningMode = requested;
        launchQueued = true;
        submit(I18n.t("Preparing {0}", requested.label), true);
    }

    /** Prepares versions and runtime and, if a launch is queued, starts the game afterwards. */
    private void submit(final String title, final boolean forLaunch) {
        submit(title, forLaunch, null, true);
    }

    private void submit(String title, boolean forLaunch, java.util.function.BooleanSupplier launcherCheck, boolean prepareVibe) {
        lastFailure = null;
        synchronized (queueLock) { queueOpen = true; }
        setState(State.PREPARING, title, "", -1);
        task = worker.submit(() -> {
            String operation = title;
            try {
                if (launcherCheck != null) {
                    if (launcherCheck.getAsBoolean()) {
                        closeQueue();
                        return; // The updater is taking over and restarting the launcher.
                    }
                    if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
                    operation = prepareVibe ? I18n.t("Preparing Vibe") : I18n.t("Checking for updates");
                    setProgress(operation, "", -1);
                }
                boolean fabric = (runningMode == null ? mode : runningMode).isFabric264();
                if (prepareVibe) prepare(forLaunch, fabric);
                else loadReleases();
                boolean start;
                synchronized (queueLock) {
                    start = launchQueued;
                    launchQueued = false;
                    queueOpen = false;
                }
                if (start) {
                    if (!prepareVibe || runningMode.isFabric264() != fabric) prepare(true, runningMode.isFabric264());
                    startGame();
                }
                else {
                    runningMode = null;
                    setState(State.IDLE, "", "", -1);
                }
            } catch (Exception error) {
                closeQueue();
                runningMode = null;
                if (Thread.currentThread().isInterrupted() || LauncherException.cancelled(error)) {
                    setState(State.IDLE, "", "", -1);
                    console.append("[Launcher] Cancelled.");
                    return;
                }
                fail(I18n.t("{0} failed", operation), error, ErrorCode.UNEXPECTED, true, I18n.t("Show console"), Notice.SHOW_CONSOLE);
                setState(State.IDLE, "", "", -1);
            }
        });
    }

    private void closeQueue() {
        synchronized (queueLock) {
            launchQueued = false;
            queueOpen = false;
        }
    }

    /**
     * Picks the version to play, downloads what is missing and prepares Minecraft.
     * With automatic updates the selected version is upgraded first; a failed
     * upgrade only warns, so an installed version still starts offline.
     */
    private void prepare(boolean forLaunch, boolean fabric) throws Exception {
        if (fabric) {
            prepareFabric264(forLaunch);
            return;
        }
        if (settings.followsLatestVibeVersion() || releases.isEmpty()) loadReleases();
        VersionStore.Installed installed = resolveVibeVersion();
        versions.select(installed.tag, modsDir());
        waitForVersionFile(installed.jar);
        refreshVersionList();
        refreshNotes();
        fire(Event.VERSIONS);

        if (!runtime.isReady()) {
            requireSpace(Collections.singletonMap(paths.minecraft(), MINECRAFT_SPACE));
        }
        if (!runtimes.isReady()) {
            requireSpace(Collections.singletonMap(paths.runtimes(), JAVA_SPACE));
        }
        Path java8 = runtimes.ensure(progressRange(0.15, 0.25));
        settings.setJava8Home(java8.toString());
        runtime.ensure(progressRange(0.25, 1), false);
        writeBridge(runningMode == null ? LaunchMode.VIBE : runningMode);
        if (!forLaunch) console.append("[Launcher] Vibe " + installed.displayVersion() + " is ready.");
    }

    private void prepareFabric264(boolean forLaunch) throws Exception {
        if (settings.followsLatestVibeVersion(true) || releases.isEmpty()) loadReleases();
        if (ReleaseCatalog.latest(releases, true) != null || !versions.listInstalled(true).isEmpty()
                || !settings.pinnedVibeVersion(true).isEmpty()) {
            versions.selectFabric(resolveVibeVersion(true));
            refreshVersionList();
            refreshNotes();
            fire(Event.VERSIONS);
        } else {
            Path localJar = findLocalFabricJar();
            if (localJar != null) {
                versions.activateFabricJar(localJar, versions.modsDirectory264());
            } else {
                throw new LauncherException(ErrorCode.RELEASE_ASSET_MISSING,
                        I18n.t("No Vibe Fabric 26.4 release JAR is available yet."));
            }
        }
        prepareExtensions();
        if (!fabricRuntime.isReady()) {
            requireSpace(Collections.singletonMap(paths.minecraft264(), MINECRAFT_SPACE));
        }
        if (!runtimes.isReady25()) {
            requireSpace(Collections.singletonMap(paths.runtimes(), JAVA_SPACE));
        }
        Path java25 = runtimes.ensure25(progressRange(0.15, 0.28));
        settings.setJava25Home(java25.toString());
        fabricRuntime.ensure(progressRange(0.28, 1), false);
        if (!forLaunch) console.append("[Launcher] Vibe 26.4 (Fabric) is ready.");
    }

    /** Downloads the switched-on extensions of the selected version. Vibe starts without one that cannot be provided. */
    private void prepareExtensions() throws IOException {
        try {
            fabricExtensions.applyChoices();
            VersionStore.Installed vibe = versions.installed(settings.selectedVibeVersion(true), true);
            if (vibe == null) return;
            PublishedExtension[] published = PublishedExtension.values();
            for (int i = 0; i < published.length; i++)
                prepareExtension(published[i], vibe, progressRange(0.1 + 0.05 * i / published.length, 0.1 + 0.05 * (i + 1) / published.length));
        } finally {
            reloadMods();
        }
    }

    private void prepareExtension(PublishedExtension extension, VersionStore.Installed vibe, Progress progress) throws IOException {
        ExtensionLibrary.Entry entry = fabricExtensions.find(extension.id);
        if (!entry.enabled || entry.installed != null && !entry.installed.fileName.equals(extension.managedJar())) return;
        try {
            if (versions.installExtension(extension, vibe, release(vibe.tag), fabricExtensionMods.folder(), progress)) return;
            Files.deleteIfExists(fabricExtensionMods.folder().resolve(extension.managedJar()));
            // Older versions contain the features that are extensions today.
            if (extension.standard) log.info(vibe.tag + " was published without " + extension.label + ".");
            else notice(Notice.Level.WARNING, I18n.t("{0} is not available", extension.label),
                    I18n.t("Vibe {0} was published without {1}. Pick a newer version on the Versions page.", vibe.displayVersion(), extension.label), null, null);
        } catch (IOException error) {
            if (LauncherException.cancelled(error) || Thread.currentThread().isInterrupted()) throw error;
            fail(I18n.t("{0} could not be prepared", extension.label), error, ErrorCode.VIBE_DOWNLOAD, false, null, null);
        }
    }

    private Path findLocalFabricJar() {
        Path[] candidates = new Path[] {
                Paths.get("fabric", "build", "libs"),
                Paths.get("..", "fabric", "build", "libs"),
                paths.root().resolve("fabric-jars")
        };
        for (Path dir : candidates) {
            if (!Files.isDirectory(dir)) continue;
            for (Path child : FileUtil.children(dir)) {
                String lower = child.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                if (lower.endsWith(".jar") && !lower.contains("sources") && VersionStore.isFabricVibeJar(child)) {
                    return child;
                }
            }
        }
        return null;
    }

    private VersionStore.Installed resolveVibeVersion() throws IOException {
        return resolveVibeVersion(false);
    }

    private VersionStore.Installed resolveVibeVersion(boolean fabric) throws IOException {
        String pinnedTag = settings.pinnedVibeVersion(fabric);
        String tag = pinnedTag.isEmpty() ? settings.selectedVibeVersion(fabric) : pinnedTag;
        VersionStore.Installed installed = versions.installed(tag, fabric);
        ReleaseCatalog.Release newest = ReleaseCatalog.latest(releases, fabric);

        if (installed != null) {
            if (!settings.followsLatestVibeVersion(fabric) || newest == null || !Version.isNewer(newest.version(), installed.version)) {
                return installed;
            }
            try {
                return ensureVersion(newest, fabric, 0.15);
            } catch (IOException error) {
                if (LauncherException.cancelled(error)) throw error;
                log.warn("Automatic Vibe update failed; keeping the installed version: " + Text.describe(error));
                return installed;
            }
        }

        ReleaseCatalog.Release target = tag.isEmpty() || (settings.followsLatestVibeVersion(fabric) && newest != null)
                ? newest : release(tag);
        if (target != null && target.asset(fabric) != null) return ensureVersion(target, fabric, 0.15);

        if (pinnedTag.isEmpty()) {
            List<VersionStore.Installed> known = versions.listInstalled(fabric);
            if (!known.isEmpty()) return known.get(0);
        }
        if (!tag.isEmpty()) {
            throw new LauncherException(ErrorCode.VIBE_DOWNLOAD, I18n.t("Vibe {0} is not installed.", tag));
        }
        if (!releasesError.isEmpty()) {
            throw new LauncherException(ErrorCode.VIBE_DOWNLOAD,
                    I18n.t("No Vibe version is installed and GitHub is not reachable: {0}", releasesError));
        }
        throw new LauncherException(ErrorCode.VIBE_DOWNLOAD, I18n.t("No Vibe version is installed. Pick one on the Versions page."));
    }

    private VersionStore.Installed ensureVersion(ReleaseCatalog.Release release, boolean fabric, double progressEnd) throws IOException {
        VersionStore.Installed installed = versions.installed(release.tag, fabric);
        if (installed != null) return installed;
        requireSpace(Collections.singletonMap(paths.versions(), VERSION_SPACE));
        Progress progress = progressRange(0, progressEnd);
        return fabric ? versions.installFabric(release, progress) : versions.install(release, progress);
    }

    /** The game must not start while the link into mods/ is still being written. */
    private static void waitForVersionFile(Path jar) throws IOException {
        for (int attempt = 0; attempt < 20; attempt++) {
            if (Files.isRegularFile(jar)) return;
            try { Thread.sleep(100); } catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new java.io.InterruptedIOException("Cancelled."); }
        }
        throw new LauncherException(ErrorCode.SOURCE_DAMAGED, I18n.t("The Vibe version file is missing. Reinstall it on the Versions page."));
    }

    /**
     * Fails with VL-203 before a download that would run out of disk space
     * halfway. Folders on the same drive add up; an unknown free space is not checked.
     */
    private void requireSpace(Map<Path, Long> needs) throws LauncherException {
        Map<FileStore, Long> total = new LinkedHashMap<FileStore, Long>();
        Map<FileStore, Path> example = new LinkedHashMap<FileStore, Path>();
        for (Map.Entry<Path, Long> need : needs.entrySet()) {
            try {
                Path existing = need.getKey().toAbsolutePath();
                while (existing != null && !Files.exists(existing)) existing = existing.getParent();
                if (existing == null) continue;
                FileStore store = Files.getFileStore(existing);
                Long sum = total.get(store);
                total.put(store, (sum == null ? 0L : sum) + need.getValue());
                if (!example.containsKey(store)) example.put(store, need.getKey());
            } catch (IOException | RuntimeException ignored) {
                // Unknown drive: let the operation try.
            }
        }
        for (Map.Entry<FileStore, Long> entry : total.entrySet()) {
            long free;
            try { free = entry.getKey().getUsableSpace(); } catch (IOException | RuntimeException ignored) { continue; }
            if (free > 0 && free < entry.getValue()) {
                throw new LauncherException(ErrorCode.DISK_FULL, I18n.t("Only {0} free for {1}, about {2} are needed.",
                        Text.bytes(free), example.get(entry.getKey()), Text.bytes(entry.getValue())));
            }
        }
    }

    private void startGame() throws Exception {
        final LaunchMode launchMode = runningMode == null ? LaunchMode.VIBE : runningMode;
        if (launchMode.isFabric264()) {
            Path java25 = Paths.get(settings.java25Home());
            fabricProfile.writeBridge(launchMode, accountUuid(), settings.selectedName());
            GameSession.Request request = new GameSession.Request();
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
            request.logFile = paths.gameLogs().resolve(stamp + "-26.4.log");
            request.readyFile = paths.root().resolve("session.ready");
            request.sessionFile = paths.sessionFile();
            request.launch = fabricRuntime.launch(java25, settings.memoryMb(), displayName(), accountUuid(), request.readyFile,
                    bundledMods.skippedIds(fabricMods.list()));
            pruneGameLogs();

            console.append("");
            console.append("[Launcher] Starting " + launchMode.label + ", Fabric 26.4, "
                    + settings.memoryMb() + " MB, " + displayName());
            setState(State.STARTING, I18n.t("Starting Minecraft 26.4"), I18n.t("Fabric is loading mods"), 0.05);
            log.info("Launching " + launchMode.name() + " with log " + request.logFile);
            session = GameSession.start(request, sessionListener());
            return;
        }
        VersionStore.Installed installed = versions.installed(settings.selectedVibeVersion());
        if (installed == null) {
            throw new LauncherException(ErrorCode.VIBE_DOWNLOAD, I18n.t("No Vibe version is installed. Pick one on the Versions page."));
        }
        Path java8 = Paths.get(settings.java8Home());
        writeBridge(launchMode);
        try { profile.writeTheme(theme); } catch (IOException error) { log.warn("Could not share the theme with Vibe", error); }

        GameSession.Request request = new GameSession.Request();
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
        request.logFile = paths.gameLogs().resolve(stamp + ".log");
        request.readyFile = paths.root().resolve("session.ready");
        request.sessionFile = paths.sessionFile();
        request.launch = runtime.launch(java8, settings.memoryMb(), displayName(), accountUuid(), request.readyFile);
        pruneGameLogs();

        console.append("");
        console.append("[Launcher] Starting " + launchMode.label + ", Vibe " + installed.displayVersion()
                + ", " + settings.memoryMb() + " MB, " + displayName());
        setState(State.STARTING, I18n.t("Starting Minecraft"), I18n.t("Forge is loading mods"), 0.05);
        log.info("Launching " + launchMode.name() + " with log " + request.logFile);
        session = GameSession.start(request, sessionListener());
    }

    /** The selected account's UUID, or "" for Vibe's own login. */
    private String accountUuid() {
        AccountVault.Account account = selectedAccount();
        return account == null ? "" : account.uuid;
    }

    private String loadingMods() { return I18n.t(mode.isFabric264() ? "Fabric is loading mods" : "Forge is loading mods"); }

    private GameSession.Listener sessionListener() {
        return new GameSession.Listener() {
            @Override public void output(List<String> lines) {
                if (!lines.isEmpty()) console.append(lines);
                if (state != State.STARTING) return;
                for (int index = lines.size() - 1; index >= 0; index--) {
                    String activity = activity(lines.get(index));
                    if (activity == null) continue;
                    long now = System.currentTimeMillis();
                    if (now - lastActivity > 300) {
                        lastActivity = now;
                        setProgress(progressTitle, activity, progress);
                    }
                    break;
                }
            }

            @Override public void stage(GameSession.Stage stage) {
                if (state == State.STOPPING) return;
                if (stage == GameSession.Stage.RUNNING) {
                    setState(State.RUNNING, I18n.t("Vibe is running"), "", 1);
                    console.append("[Launcher] Minecraft is ready.");
                } else {
                    setState(State.STARTING, I18n.t("Starting Minecraft"), loadingMods(), 0.05);
                }
            }

            @Override public void exited(Integer code, boolean reachedGame, String failure) { sessionEnded(code, reachedGame); }
        };
    }

    private void sessionEnded(Integer code, boolean reachedGame) {
        GameSession ended = session;
        boolean stopped = ended != null && ended.isStopping();
        boolean windowShown = reachedGame || (ended != null && ended.reachedGame());
        session = null;
        runningMode = null;
        console.append("[Launcher] " + (stopped ? "Stopped." : "Game process ended" + (code == null ? "." : " with exit code " + code + ".")));
        reloadAccounts();
        reloadMods();
        refreshVersionList();
        Theme shared = profile.readTheme();
        if (shared != null && shared != theme) {
            theme = shared;
            settings.setTheme(shared.name());
            fire(Event.THEME);
        }
        // The failure is known before the state changes, so the window can come to the front for it.
        if (!stopped && code != null && code != 0) gameCrashed(ended, code, windowShown);
        setState(State.IDLE, "", "", -1);
    }

    /** Reports a Minecraft that ended with an error, using its crash report when there is a fresh one. */
    private void gameCrashed(GameSession ended, Integer exitCode, boolean windowShown) {
        final Path crashReport = profile().latestCrashReport();
        boolean fresh = crashReport != null && System.currentTimeMillis() - crashReport.toFile().lastModified() < 5 * 60 * 1000L;
        String text = fresh ? GameProfile.readCrashReport(crashReport, 256 * 1024) : "";
        FailureAnalyzer.Result result = ended == null ? null : ended.analyzer().gameFailure(text);
        ErrorCode code = result == null ? ErrorCode.GAME_CRASHED : result.code;
        boolean customMods = false;
        for (ModLibrary.Mod mod : modList) customMods |= mod.enabled;
        if (code == ErrorCode.MOD_CONFLICT && !customMods) code = ErrorCode.GAME_CRASHED;
        String detail = windowShown
                ? I18n.t("Minecraft closed unexpectedly (exit code {0}).", exitCode)
                : I18n.t("Minecraft closed before the window appeared (exit code {0}).", exitCode);
        if (result != null && !result.evidence.isEmpty()) detail += "\n" + result.evidence;
        log.error(code.id() + " Minecraft crashed: " + detail.replace('\n', ' ') + (fresh ? " Crash report: " + crashReport : ""), null);
        report(code, detail, true, fresh ? I18n.t("Open crash report") : I18n.t("Show console"),
                fresh ? () -> openPath(crashReport) : Notice.SHOW_CONSOLE);
    }

    public void stop() {
        GameSession current = session;
        if (current == null) return;
        setState(State.STOPPING, I18n.t("Stopping Vibe"), "", -1);
        new Thread(current::stop, "Vibe stop").start();
    }

    /** Cancels preparation or a queued launch. A starting game is stopped like a running one. */
    public void cancel() {
        closeQueue();
        Future<?> current = task;
        if (state == State.PREPARING && current != null) current.cancel(true);
        else if (state == State.STARTING || state == State.RUNNING) stop();
    }

    private void writeBridge(LaunchMode launchMode) {
        try { profile.writeBridge(launchMode, settings.selectedUuid(), settings.selectedName()); }
        catch (IOException error) { log.warn("Could not write the launcher bridge", error); }
    }

    private void pruneGameLogs() {
        List<Path> logs = new ArrayList<Path>(FileUtil.children(paths.gameLogs()));
        for (int index = 0; index < logs.size() - 15; index++) {
            try { Files.deleteIfExists(logs.get(index)); } catch (IOException ignored) { /* in use */ }
        }
    }

    public Path currentGameLog() {
        GameSession current = session;
        if (current != null) return current.logFile();
        List<Path> logs = FileUtil.children(paths.gameLogs());
        return logs.isEmpty() ? null : logs.get(logs.size() - 1);
    }

    // ---- maintenance -------------------------------------------------------

    public void checkForUpdates() {
        if (state != State.IDLE) return;
        worker.execute(() -> checkLauncherUpdate(false));
        submit(I18n.t("Checking for updates"), false);
    }

    public void repairRuntimes() {
        if (state != State.IDLE) return;
        lastFailure = null;
        setState(State.PREPARING, I18n.t("Reinstalling Java"), "", -1);
        task = worker.submit(() -> {
            try {
                requireSpace(Collections.singletonMap(paths.runtimes(), JAVA_SPACE));
                if (mode != null && mode.isFabric264()) {
                    Path java25 = runtimes.reinstall25(progressRange(0, 1));
                    settings.setJava25Home(java25.toString());
                    notice(Notice.Level.SUCCESS, I18n.t("Java reinstalled"), I18n.t("Java 25 is ready."), null, null);
                } else {
                    Path java8 = runtimes.reinstall(progressRange(0, 1));
                    settings.setJava8Home(java8.toString());
                    notice(Notice.Level.SUCCESS, I18n.t("Java reinstalled"), I18n.t("Java 8 is ready."), null, null);
                }
            } catch (Exception error) {
                if (!LauncherException.cancelled(error) && !Thread.currentThread().isInterrupted()) {
                    fail(I18n.t("Java could not be installed"), error, ErrorCode.JAVA_BROKEN, true, null, null);
                }
            }
            setState(State.IDLE, "", "", -1);
            fire(Event.SETTINGS);
        });
    }

    public void importMinecraftSettings() {
        worker.execute(() -> {
            try {
                int copied = profile().importFromMinecraft();
                notice(Notice.Level.SUCCESS, I18n.t("Import finished"), copied == 0 ? I18n.t("Everything was already there.") : I18n.t("{0} items copied from .minecraft.", copied), null, null);
            } catch (IOException error) {
                final ErrorCode code = ErrorCode.of(error, ErrorCode.FILE_ERROR);
                log.warn(code.id() + " Import from .minecraft failed", error);
                notice(new Notice(Notice.Level.WARNING, code.id() + ": " + I18n.t("Nothing imported"), Text.describe(error) + "\n" + code.hint(),
                        null, null, code, () -> openHelp(code)));
            }
        });
    }

    /** Returns true when the verified update has been handed off for restart. */
    private boolean checkLauncherUpdate(boolean allowAutomaticInstall) {
        try {
            LauncherUpdater.Release release = updater.check();
            launcherUpdate = release;
            launcherUpdateStatus = release == null ? I18n.t("You have the newest launcher.") : I18n.t("Version {0} is available.", release.version);
            if (release == null || Thread.currentThread().isInterrupted()) return false;
            boolean install = allowAutomaticInstall && settings.autoUpdateLauncher() && updater.canInstall(release);
            String message = install ? I18n.t("Version {0} is downloading. The launcher will restart when ready.", release.version)
                    : launcherUpdateStatus;
            notice(Notice.Level.INFO, I18n.t("Launcher update available"), message,
                    I18n.t("Download JAR"), () -> browse(release.jarUrl));
            if (install) {
                setProgress(I18n.t("Updating the launcher"), "", -1);
                return stageLauncherUpdate(release);
            }
        } catch (IOException error) {
            ErrorCode code = ErrorCode.of(error, ErrorCode.LAUNCHER_UPDATE);
            launcherUpdateStatus = I18n.t("Update check failed: {0}", Text.describe(error) + " (" + code.id() + ")");
            log.warn(code.id() + " Launcher update check failed: " + Text.describe(error));
        } finally {
            fire(Event.LAUNCHER_UPDATE);
        }
        return false;
    }

    public boolean canInstallLauncherUpdate(LauncherUpdater.Release release) { return release != null && updater.canInstall(release); }

    public void installLauncherUpdate() {
        final LauncherUpdater.Release release = launcherUpdate;
        if (state != State.IDLE || !canInstallLauncherUpdate(release)) return;
        setState(State.PREPARING, I18n.t("Updating the launcher"), "", -1);
        task = worker.submit(() -> {
            if (!stageLauncherUpdate(release)) setState(State.IDLE, "", "", -1);
        });
    }

    private boolean stageLauncherUpdate(LauncherUpdater.Release release) {
        try {
            Path staged = updater.download(release, this::setProgress);
            if (Thread.currentThread().isInterrupted()) return false;
            updater.installOnExit(staged);
            SwingUtilities.invokeLater(exit);
            return true;
        } catch (IOException | RuntimeException error) {
            if (!LauncherException.cancelled(error) && !Thread.currentThread().isInterrupted()) {
                fail(I18n.t("Launcher update failed"), error, ErrorCode.LAUNCHER_UPDATE, false,
                        I18n.t("Download JAR"), () -> browse(release.jarUrl));
            }
            return false;
        }
    }

    public void openPath(Path path) {
        try {
            if (Files.isRegularFile(path) && java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().open(path.toFile());
            else Platform.openFolder(path);
        } catch (Exception error) {
            ErrorCode code = ErrorCode.of(error, ErrorCode.OPEN_FAILED);
            log.warn(code.id() + " Could not open " + path, error);
            report(code, I18n.t("Could not open {0}", path) + ": " + Text.describe(error), false, null, null);
        }
    }

    public void browse(String url) {
        try { Platform.browse(url); }
        catch (IOException error) {
            log.warn(ErrorCode.OPEN_FAILED.id() + " Could not open the browser for " + url);
            report(ErrorCode.OPEN_FAILED, I18n.t("Could not open the browser") + ": " + url, false, null, null);
        }
    }

    // ---- state helpers -------------------------------------------------------

    private void setState(State next, String title, String detail, double fraction) {
        state = next;
        progressTitle = title == null ? "" : title;
        progressDetail = detail == null ? "" : detail;
        progress = fraction;
        fire(Event.STATE);
    }

    private void setProgress(String title, String detail, double fraction) {
        progressTitle = title == null ? progressTitle : title;
        progressDetail = detail == null ? "" : detail;
        progress = fraction;
        fire(Event.STATE);
    }

    /** A log line worth showing under the progress bar, or {@code null}. */
    static String activity(String line) {
        String text = line.trim();
        if (text.isEmpty() || text.startsWith("Picked up ") || text.startsWith("at ")) return null;
        // "[17:31:52] [Client thread/INFO]: Setting user" -> "Setting user"
        text = text.replaceFirst("^(\\[[^\\]]{1,60}\\]:?\\s*)+", "").trim();
        if (text.length() < 4 || text.startsWith("{") || text.matches("[.\\d% ]+")) return null;
        return Text.shorten(text, 90);
    }

    private static String join(List<String> values) {
        StringBuilder text = new StringBuilder();
        for (String value : values) {
            if (text.length() > 0) text.append('\n');
            text.append(value);
        }
        return text.toString();
    }
}
