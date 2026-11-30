package dev.vibe.launcher.install;

import dev.vibe.launcher.VibeLauncher;
import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.AppPaths;
import dev.vibe.launcher.core.ErrorCode;
import dev.vibe.launcher.core.Http;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.core.Json;
import dev.vibe.launcher.core.LauncherException;
import dev.vibe.launcher.core.Platform;
import dev.vibe.launcher.core.Progress;
import dev.vibe.launcher.core.Version;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds launcher JARs in Vibe's GitHub releases and verifies them before installation.
 */
public final class LauncherUpdater {
    public static final class Release {
        public final String version, jarUrl;
        private final String checksumUrl, digest;

        Release(String version, String jarUrl, String checksumUrl, String digest) {
            this.version = version;
            this.jarUrl = jarUrl;
            this.checksumUrl = checksumUrl;
            this.digest = digest;
        }

        public boolean hasChecksum() { return checksumUrl != null || digest != null; }
    }

    private static final String VERSION_NUMBER = "[0-9]+(?:\\.[0-9]+)+";
    private static final Pattern JAR = Pattern.compile("(?i)VibeLauncher(?:[-_ ]?v?(" + VERSION_NUMBER + "))?\\.jar");
    private static final Pattern TAG = Pattern.compile("(?i)launcher[-_]?v?(" + VERSION_NUMBER + ")");
    private final AppPaths paths;
    private final AppLog log;

    public LauncherUpdater(AppPaths paths, AppLog log) {
        this.paths = paths;
        this.log = log;
    }

    /** The newest launcher release that is newer than this build, or {@code null}. */
    public Release check() throws IOException {
        String url = "https://api.github.com/repos/" + VibeLauncher.RELEASES_OWNER + "/" + VibeLauncher.RELEASES_REPOSITORY + "/releases?per_page=100";
        return newestRelease(Http.getText(url, 8 * 1024 * 1024), VibeLauncher.VERSION);
    }

    static Release newestRelease(String json, String currentVersion) throws IOException {
        Release best = null;
        for (Object item : Json.array(Json.parse(json))) {
            Map<String, Object> release = Json.object(item);
            if (Json.bool(release, "draft") || Json.bool(release, "prerelease")) continue;
            String tag = Json.string(release, "tag_name");
            Matcher tagVersion = TAG.matcher(tag);
            String taggedVersion = tagVersion.matches() ? tagVersion.group(1) : null;
            List<Object> assets = Json.array(release, "assets");
            for (Object assetItem : assets) {
                Map<String, Object> asset = Json.object(assetItem);
                String name = Json.string(asset, "name");
                Matcher matcher = JAR.matcher(name);
                if (!matcher.matches()) continue;
                String version = matcher.group(1) == null ? taggedVersion : matcher.group(1);
                if (version == null || !Version.isNewer(version, currentVersion)) continue;
                if (taggedVersion != null && !taggedVersion.equals(version)) continue;
                String jar = trustedAsset(asset, tag);
                if (jar == null) continue;
                String checksum = null;
                for (Object other : assets) {
                    Map<String, Object> candidate = Json.object(other);
                    String checksumName = Json.string(candidate, "name");
                    if (checksumName.equalsIgnoreCase(name + ".sha256")
                            || checksumName.equalsIgnoreCase(name.replaceFirst("(?i)\\.jar$", ".sha256"))) {
                        checksum = trustedAsset(candidate, tag);
                        if (checksum != null) break;
                    }
                }
                String digest = Json.string(asset, "digest").toLowerCase(Locale.ROOT);
                Release candidate = new Release(version, jar, checksum, digest.matches("sha256:[0-9a-f]{64}") ? digest.substring(7) : null);
                if (best == null || Version.isNewer(version, best.version)
                        || version.equals(best.version) && candidate.hasChecksum() && !best.hasChecksum()) {
                    best = candidate;
                }
            }
        }
        return best;
    }

    /** Downloads and verifies the release. Returns the staged JAR. */
    public Path download(Release release, Progress progress) throws IOException {
        String expected = release.digest;
        if (expected == null && release.checksumUrl != null) {
            expected = Http.getText(release.checksumUrl, 4096).trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        }
        if (expected == null || !expected.matches("[0-9a-f]{64}")) throw checksumFailure();

        Path staged = paths.root().resolve("VibeLauncher-" + release.version + ".jar");
        try {
            Http.download(release.jarUrl, staged, 64L * 1024L * 1024L, progress.bytes(I18n.t("Downloading launcher {0}", release.version)));
            verifyDownload(staged, expected, release.version);
            return staged;
        } catch (IOException error) {
            Files.deleteIfExists(staged);
            throw error;
        }
    }

    static void verifyDownload(Path staged, String expected, String version) throws IOException {
        if (!expected.equals(Http.sha256(staged))) throw checksumFailure();
        try (JarFile jar = new JarFile(staged.toFile())) {
            Manifest manifest = jar.getManifest();
            if (manifest == null || !VibeLauncher.class.getName().equals(manifest.getMainAttributes().getValue("Main-Class"))
                    || !version.equals(manifest.getMainAttributes().getValue("Implementation-Version"))
                    || jar.getJarEntry("dev/vibe/launcher/VibeLauncher.class") == null) {
                throw new LauncherException(ErrorCode.LAUNCHER_UPDATE, I18n.t("The downloaded JAR does not match launcher version {0}.", version));
            }
        }
    }

    private static LauncherException checksumFailure() {
        return new LauncherException(ErrorCode.LAUNCHER_CHECKSUM, I18n.t("The launcher update failed its checksum test and was discarded."));
    }

    public boolean canInstall(Release release) {
        Path current = Platform.currentJar();
        return release.hasChecksum() && current != null && Files.isWritable(current) && Files.isWritable(current.getParent());
    }

    /**
     * Replaces the running JAR once this process has exited, then starts it again.
     * The work is done by {@link SelfUpdate} in a new JVM that runs from a copy of
     * this JAR, so it neither depends on the downloaded version nor locks either file.
     * The caller must exit the JVM right after this returns.
     */
    public void installOnExit(Path staged) throws IOException {
        Path current = Platform.currentJar();
        if (current == null) throw new LauncherException(ErrorCode.NOT_A_JAR, I18n.t("Automatic updates only work when the launcher runs from VibeLauncher.jar."));
        if (!Files.isWritable(current)) {
            throw new LauncherException(ErrorCode.ACCESS_DENIED, I18n.t("{0} cannot be replaced. Move the launcher to a folder you can write to, such as your desktop.", current));
        }
        Path helper = paths.root().resolve("launcher-updater.jar");
        Files.copy(current, helper, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        String java = Platform.currentJava(true).toString();
        try {
            start(new ProcessBuilder(java, "-cp", helper.toString(), SelfUpdate.class.getName(),
                    staged.toString(), current.toString(), java, paths.lockFile().toString()));
        } catch (IOException error) {
            throw new LauncherException(ErrorCode.LAUNCHER_UPDATE, I18n.t("The update helper could not be started."), error);
        }
        log.info("Launcher update " + staged.getFileName() + " staged; restarting.");
    }

    /** Deletes files a finished self-update leaves in the data folder. */
    public void cleanUp() {
        for (Path file : dev.vibe.launcher.core.FileUtil.children(paths.root())) {
            String name = file.getFileName().toString();
            boolean leftover = name.equals("launcher-updater.jar") || name.equals("update-launcher.cmd") || name.equals("update-launcher.sh")
                    || name.equals("replace-launcher.cmd") || (name.startsWith("VibeLauncher-") && name.endsWith(".jar"));
            if (!leftover || file.equals(Platform.currentJar())) continue;
            try { Files.deleteIfExists(file); } catch (IOException ignored) { /* still in use; next time */ }
        }
    }

    /** Starts this launcher again after the current process has exited. */
    public static void restart() throws IOException {
        Path current = Platform.currentJar();
        if (current == null) throw new LauncherException(ErrorCode.NOT_A_JAR, I18n.t("Restart the launcher manually to apply this change."));
        start(new ProcessBuilder(Platform.currentJava(true).toString(), "-jar", current.toString(), "--wait-for-lock"));
    }

    private static void start(ProcessBuilder builder) throws IOException {
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.appendTo(Platform.nullDevice()));
        builder.redirectInput(ProcessBuilder.Redirect.from(Platform.nullDevice()));
        builder.start();
    }

    private static String trustedAsset(Map<String, Object> asset, String tag) {
        String url = Json.string(asset, "browser_download_url");
        try {
            URI uri = URI.create(url);
            String path = "/" + VibeLauncher.RELEASES_OWNER + "/" + VibeLauncher.RELEASES_REPOSITORY
                    + "/releases/download/" + tag + "/" + Json.string(asset, "name");
            return "https".equalsIgnoreCase(uri.getScheme()) && "github.com".equalsIgnoreCase(uri.getHost())
                    && uri.getUserInfo() == null && uri.getPort() == -1 && path.equalsIgnoreCase(uri.getPath()) ? url : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
