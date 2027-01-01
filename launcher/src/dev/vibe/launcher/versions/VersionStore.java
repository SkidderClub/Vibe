package dev.vibe.launcher.versions;

import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.AppPaths;
import dev.vibe.launcher.core.ErrorCode;
import dev.vibe.launcher.core.FileUtil;
import dev.vibe.launcher.core.Http;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.core.Json;
import dev.vibe.launcher.core.LauncherException;
import dev.vibe.launcher.core.Progress;
import dev.vibe.launcher.core.Settings;
import dev.vibe.launcher.core.Text;
import dev.vibe.launcher.core.Version;
import dev.vibe.launcher.game.PublishedExtension;
import dev.vibe.launcher.install.ChangelogSection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipFile;

/**
 * Downloaded Vibe versions on disk and the JAR that is active in the game profile.
 *
 * <p>Every release lives in {@code versions/<tag>} with its original GitHub JAR
 * name, a {@code release.properties} summary and the release notes. Activating a
 * version hard-links (or copies) its JAR into {@code mods/} and removes the other
 * managed Vibe JARs, so exactly one version is loaded.</p>
 */
public final class VersionStore {
    public static final String JAR_PREFIX = "Vibe-1.8.9-";
    public static final String FABRIC_JAR_PREFIX = "Vibe-Fabric-26.4-";
    private static final String MANAGED_FABRIC_JAR = FABRIC_JAR_PREFIX + "Launcher.jar";
    private static final java.util.regex.Pattern OLDER_FABRIC_NAME =
            java.util.regex.Pattern.compile("(?:Vibe-Fabric-26\\.4-|vibe-)[0-9][A-Za-z0-9.+_-]*\\.jar",
                    java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final long DEFAULT_LIMIT = 512L * 1024L * 1024L;
    private static final String PROPERTIES = "release.properties";
    private static final String FABRIC_PROPERTIES = "fabric-release.properties";
    private static final String NOTES = "changelog.md";

    public static final class Installed {
        public final String tag, name, version, asset, sha256, url;
        public final long published, size, installedAt;
        public final boolean prerelease;
        public final Path directory, jar;

        Installed(String tag, String name, String version, String asset, String sha256, String url,
                long published, long size, long installedAt, boolean prerelease, Path directory, Path jar) {
            this.tag = tag;
            this.name = name;
            this.version = version;
            this.asset = asset;
            this.sha256 = sha256;
            this.url = url;
            this.published = published;
            this.size = size;
            this.installedAt = installedAt;
            this.prerelease = prerelease;
            this.directory = directory;
            this.jar = jar;
        }

        /** "v0.0.6" → "0.0.6". */
        public String displayVersion() { return version.isEmpty() ? tag : version; }
        public String title() { return Text.blank(name) ? tag : name; }
    }

    private final AppPaths paths;
    private final Settings settings;
    private final AppLog log;

    public VersionStore(AppPaths paths, Settings settings, AppLog log) {
        this.paths = paths;
        this.settings = settings;
        this.log = log;
    }

    // ---- installed versions ----------------------------------------------

    public List<Installed> listInstalled() {
        return listInstalled(false);
    }

    public List<Installed> listInstalled(boolean fabric) {
        List<Installed> result = new ArrayList<Installed>();
        for (Path directory : FileUtil.children(paths.versions())) {
            if (!Files.isDirectory(directory)) continue;
            Installed installed = read(directory, fabric);
            if (installed != null) result.add(installed);
        }
        Collections.sort(result, new Comparator<Installed>() {
            @Override public int compare(Installed left, Installed right) {
                int order = Version.compare(right.version, left.version);
                return order != 0 ? order : left.tag.compareToIgnoreCase(right.tag);
            }
        });
        return result;
    }

    public Installed installed(String tag) {
        return installed(tag, false);
    }

    public Installed installed(String tag, boolean fabric) {
        if (tag == null || tag.isEmpty()) return null;
        return read(directory(tag), fabric);
    }

    public Installed selected() { return installed(settings.selectedVibeVersion()); }

    private Installed read(Path directory, boolean fabric) {
        Path jar = null;
        String metadata = fabric ? FABRIC_PROPERTIES : PROPERTIES;
        Properties values = FileUtil.readProperties(directory.resolve(metadata));
        String asset = values.getProperty("asset", "");
        for (Path child : FileUtil.children(directory)) {
            String name = child.getFileName().toString();
            boolean matchingEdition = fabric ? isFabricAssetName(name) : isVibeJar(name);
            if (Files.isRegularFile(child) && matchingEdition) {
                jar = child;
                if (name.equals(asset)) break;
            }
        }
        if (jar == null) return null;
        String tag = value(values, "tag", directory.getFileName().toString());
        String version = value(values, "version", tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag);
        return new Installed(tag, value(values, "name", ""), version,
                value(values, "asset", jar.getFileName().toString()), value(values, "sha256", ""),
                value(values, "url", ""), number(values, "published"), number(values, "size"),
                number(values, "installedAt"), "true".equals(values.getProperty("prerelease")), directory, jar);
    }

    // ---- download, install, select, remove ---------------------------------

    /** Downloads and verifies a release, then returns it; an intact copy is reused. */
    public Installed install(ReleaseCatalog.Release release, Progress progress) throws IOException {
        if (release == null) throw new LauncherException(ErrorCode.VIBE_DOWNLOAD, I18n.t("Vibe could not be downloaded. Check your internet connection and try again."));
        ReleaseCatalog.Asset asset = release.asset;
        if (asset == null || asset.url.isEmpty() || !isVibeJar(asset.name)) {
            throw new LauncherException(ErrorCode.RELEASE_ASSET_MISSING,
                    I18n.t("The release {0} has no downloadable JAR. Pick another version on the Versions page.", release.tag));
        }
        Path directory = directory(release.tag);
        Path target = directory.resolve(asset.name);
        String expected = asset.sha256;
        if (expected.isEmpty() && asset.sumUrl != null) expected = fetchSum(asset.sumUrl);
        // The JAR runs inside Minecraft, so it is never installed without a checksum to verify it against.
        if (expected.isEmpty()) {
            throw new LauncherException(ErrorCode.RELEASE_CHECKSUM,
                    I18n.t("Vibe {0} has no checksum, so it cannot be verified and was not installed. Pick another version.", release.tag));
        }
        if (isIntact(target, asset.size, expected)) {
            writeMeta(release, asset, target, expected, PROPERTIES);
            return read(directory, false);
        }
        Files.createDirectories(directory);
        long limit = asset.size > 0 ? asset.size + 1024L * 1024L : DEFAULT_LIMIT;
        String message = I18n.t("Downloading Vibe {0}", release.version());
        progress.update(message, asset.name, -1);
        try {
            Http.download(asset.url, target, limit, progress.bytes(message));
        } catch (IOException error) {
            Files.deleteIfExists(target);
            throw LauncherException.wrap(error, ErrorCode.VIBE_DOWNLOAD, I18n.t("Vibe {0} could not be downloaded.", release.version()));
        }
        long size = safeSize(target);
        if (asset.size > 0 && size != asset.size) {
            Files.deleteIfExists(target);
            throw damaged(release);
        }
        if (!expected.equals(Http.sha256(target))) {
            Files.deleteIfExists(target);
            throw damaged(release);
        }
        if (!isVibeJar(target)) {
            Files.deleteIfExists(target);
            throw damaged(release);
        }
        writeMeta(release, asset, target, expected, PROPERTIES);
        log.info("Installed Vibe " + release.tag + " (" + asset.name + ", " + Text.bytes(size) + ").");
        return read(directory, false);
    }

    private void writeMeta(ReleaseCatalog.Release release, ReleaseCatalog.Asset asset, Path jar, String sha256, String filename) throws IOException {
        Path directory = jar.getParent();
        if (!Files.exists(directory.resolve(NOTES)) && !Text.blank(release.body)) {
            FileUtil.writeText(directory.resolve(NOTES), release.body);
        }
        Properties previous = FileUtil.readProperties(directory.resolve(filename));
        Properties values = new Properties();
        values.setProperty("tag", release.tag);
        values.setProperty("name", release.name == null ? "" : release.name);
        values.setProperty("version", release.version());
        values.setProperty("asset", asset.name);
        values.setProperty("sha256", sha256 == null ? "" : sha256);
        values.setProperty("url", asset.url);
        values.setProperty("published", Long.toString(release.published));
        values.setProperty("size", Long.toString(safeSize(jar)));
        values.setProperty("prerelease", Boolean.toString(release.prerelease));
        long installedAt = number(previous, "installedAt");
        values.setProperty("installedAt", Long.toString(installedAt > 0 ? installedAt : System.currentTimeMillis()));
        FileUtil.writeProperties(directory.resolve(filename), values, "Vibe " + release.tag);
    }

    private LauncherException damaged(ReleaseCatalog.Release release) {
        return new LauncherException(ErrorCode.RELEASE_CHECKSUM,
                I18n.t("Vibe {0} was damaged during the download and was discarded. Try again or pick another version.", release.tag));
    }

    /** Makes {@code tag} the version in {@code mods/} and remembers it in the settings. */
    public Installed select(String tag, Path modsDir) throws IOException {
        Installed installed = installed(tag);
        if (installed == null) throw new LauncherException(ErrorCode.SOURCE_DAMAGED, I18n.t("Vibe {0} is not installed.", tag));
        installLink(installed, modsDir);
        settings.setSelectedVibeVersion(installed.tag);
        return installed;
    }

    /** Ensures the selected version is the only Vibe JAR in {@code mods/}. */
    public Installed activate(String tag, Path modsDir) throws IOException {
        Installed installed = installed(tag);
        if (installed == null) return null;
        installLink(installed, modsDir);
        return installed;
    }

    private void installLink(Installed installed, Path modsDir) throws IOException {
        Files.createDirectories(modsDir);
        removeManagedJars(modsDir);
        Path destination = modsDir.resolve(installed.jar.getFileName());
        try {
            Files.createLink(destination, installed.jar);
        } catch (IOException | UnsupportedOperationException | SecurityException ignored) {
            // Different drives or file systems cannot hard-link; a copy works the same here.
            Files.copy(installed.jar, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Deletes every launcher-managed Vibe JAR (including disabled copies) from {@code mods/}. */
    public void clearActive(Path modsDir) throws IOException {
        removeManagedJars(modsDir);
    }

    /** Deletes every launcher-managed Vibe JAR (including disabled copies) from {@code mods/}. */
    private static void removeManagedJars(Path modsDir) throws IOException {
        for (Path child : FileUtil.children(modsDir)) {
            String name = child.getFileName().toString();
            if (!name.startsWith(JAR_PREFIX)) continue;
            if (!Files.isRegularFile(child)) continue;
            try {
                Files.delete(child);
            } catch (IOException error) {
                throw new LauncherException(ErrorCode.FILE_IN_USE,
                        I18n.t("The Vibe JAR in the mods folder is in use. Close Minecraft and try again."), error);
            }
        }
    }

    /** Deletes the downloaded version; the caller picks and activates a replacement. */
    public void remove(String tag) throws IOException {
        remove(tag, false);
    }

    public void remove(String tag, boolean fabric) throws IOException {
        Installed installed = installed(tag, fabric);
        if (installed == null) return;
        Path directory = installed.directory;
        try {
            if (read(directory, !fabric) == null) {
                FileUtil.deleteTree(directory);
            } else {
                Files.deleteIfExists(installed.jar);
                Files.deleteIfExists(directory.resolve(fabric ? FABRIC_PROPERTIES : PROPERTIES));
            }
        } catch (IOException error) {
            throw new LauncherException(ErrorCode.FILE_IN_USE,
                    I18n.t("The Vibe {0} files are in use. Close Minecraft and try again.", tag), error);
        }
        if (tag.equalsIgnoreCase(settings.selectedVibeVersion(fabric))) settings.setSelectedVibeVersion(fabric, "");
        log.info("Removed Vibe " + tag + ".");
    }

    public Path directory(String tag) {
        String safe = tag == null ? "" : tag.replaceAll("[^A-Za-z0-9._-]", "_").replaceFirst("^\\.+", "_");
        if (safe.isEmpty()) safe = "_";
        return paths.versions().resolve(safe);
    }

    // ---- notes and leftovers ----------------------------------------------

    public List<ChangelogSection> notes(String tag) {
        return readNotes(directory(tag).resolve(NOTES));
    }

    public List<ChangelogSection> selectedNotes() {
        Installed installed = selected();
        return installed == null ? Collections.<ChangelogSection>emptyList() : readNotes(installed.directory.resolve(NOTES));
    }

    public List<ChangelogSection> notes(ReleaseCatalog.Release release) {
        if (release == null) return Collections.emptyList();
        return ReleaseNotes.parse(release.body);
    }

    private static List<ChangelogSection> readNotes(Path file) {
        if (!Files.isRegularFile(file)) return Collections.emptyList();
        try {
            return ReleaseNotes.parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            return Collections.emptyList();
        }
    }

    /** Removes half-written downloads after an interrupted install. */
    public void cleanLeftovers() {
        for (Path version : FileUtil.children(paths.versions())) {
            if (!Files.isDirectory(version)) continue;
            for (Path child : FileUtil.children(version)) {
                if (child.getFileName().toString().endsWith(".part") && FileUtil.deleteTreeQuietly(child)) {
                    log.info("Removed an unfinished Vibe download: " + child.getFileName());
                }
            }
        }
    }

    public Path modsDirectory() { return paths.profile().resolve("mods"); }
    public Path modsDirectory264() { return paths.profile264().resolve("mods"); }

    /** Downloads and verifies the Fabric edition without changing the active version. */
    public Installed installFabric(ReleaseCatalog.Release release, Progress progress) throws IOException {
        if (release == null || release.fabricAsset == null || release.fabricAsset.url.isEmpty()
                || !isFabricAssetName(release.fabricAsset.name)) {
            throw new LauncherException(ErrorCode.RELEASE_ASSET_MISSING,
                    I18n.t("The release {0} has no Fabric 26.4 JAR yet.", release == null ? "" : release.tag));
        }
        ReleaseCatalog.Asset asset = release.fabricAsset;
        Path directory = directory(release.tag);
        Path target = FileUtil.resolveInside(directory, asset.name);
        String expected = asset.sha256;
        if (expected.isEmpty() && asset.sumUrl != null) expected = fetchSum(asset.sumUrl);
        if (expected.isEmpty()) {
            throw new LauncherException(ErrorCode.RELEASE_CHECKSUM,
                    I18n.t("Vibe {0} (Fabric 26.4) has no checksum and was not installed.", release.tag));
        }
        if (!isIntactFabric(target, asset.size, expected)) {
            Files.createDirectories(directory);
            long limit = asset.size > 0 ? asset.size + 1024L * 1024L : DEFAULT_LIMIT;
            String message = I18n.t("Downloading Vibe {0} (Fabric 26.4)", release.version());
            progress.update(message, asset.name, -1);
            try {
                Http.download(asset.url, target, limit, progress.bytes(message));
            } catch (IOException error) {
                Files.deleteIfExists(target);
                throw LauncherException.wrap(error, ErrorCode.VIBE_DOWNLOAD, I18n.t("Vibe {0} could not be downloaded.", release.version()));
            }
            if ((asset.size > 0 && safeSize(target) != asset.size)
                    || !expected.equals(Http.sha256(target))
                    || !isFabricVibeJar(target)) {
                Files.deleteIfExists(target);
                throw damaged(release);
            }
        }
        writeMeta(release, asset, target, expected, FABRIC_PROPERTIES);
        return read(directory, true);
    }

    /**
     * Puts the build of {@code extension} that belongs to {@code vibe} into {@code extensionsDir}.
     *
     * @param release the release of {@code vibe}, or {@code null} when GitHub was never reachable
     * @return false when that Vibe version was published without this extension
     */
    public boolean installExtension(PublishedExtension extension, Installed vibe, ReleaseCatalog.Release release,
            Path extensionsDir, Progress progress) throws IOException {
        ReleaseCatalog.Asset asset = release == null ? null : release.extensionAssets.get(extension);
        Path jar = null;
        if (asset == null) {
            // Offline: a copy that was verified when it was downloaded still belongs to this version.
            for (Path child : FileUtil.children(vibe.directory)) if (extension.matches(child.getFileName().toString())) jar = child;
            if (jar == null) {
                if (release != null) return false;
                throw new LauncherException(ErrorCode.VIBE_DOWNLOAD, I18n.t("{0} could not be downloaded.", extension.label));
            }
        } else {
            jar = FileUtil.resolveInside(vibe.directory, asset.name);
            String expected = asset.sha256;
            if (expected.isEmpty() && asset.sumUrl != null) expected = fetchSum(asset.sumUrl);
            if (expected.isEmpty()) throw new LauncherException(ErrorCode.RELEASE_CHECKSUM,
                    I18n.t("{0} has no checksum and was not installed.", extension.label));
            if ((!Files.isRegularFile(jar) || !expected.equals(Http.sha256(jar)))
                    && !reuseExtension(extension, asset.size, expected, jar, extensionsDir)) {
                String message = I18n.t("Downloading {0}", extension.label);
                progress.update(message, asset.name, -1);
                Path download = jar.resolveSibling(asset.name + ".part");
                try {
                    Http.download(asset.url, download, asset.size > 0 ? asset.size + 1024L * 1024L : DEFAULT_LIMIT, progress.bytes(message));
                    if (!expected.equals(Http.sha256(download))) throw new LauncherException(ErrorCode.RELEASE_CHECKSUM,
                            I18n.t("{0} was damaged during the download and was discarded.", extension.label));
                    FileUtil.move(download, jar);
                } catch (IOException error) {
                    throw LauncherException.wrap(error, ErrorCode.VIBE_DOWNLOAD, I18n.t("{0} could not be downloaded.", extension.label));
                } finally {
                    Files.deleteIfExists(download);
                }
            }
        }
        Files.createDirectories(extensionsDir);
        Path destination = extensionsDir.resolve(extension.managedJar());
        if (!Files.isRegularFile(destination)
                || !Files.isSameFile(jar, destination) && !Http.sha256(jar).equals(Http.sha256(destination))) {
            place(jar, destination);
        }
        return true;
    }

    /** Most updates leave most extensions unchanged: takes the same build from the game profile or another version. */
    private boolean reuseExtension(PublishedExtension extension, long size, String sha256, Path jar, Path extensionsDir) {
        List<Path> candidates = new ArrayList<Path>();
        candidates.add(extensionsDir.resolve(extension.managedJar()));
        for (Path version : FileUtil.children(paths.versions()))
            for (Path child : FileUtil.children(version))
                if (extension.matches(child.getFileName().toString())) candidates.add(child);
        for (Path candidate : candidates) {
            try {
                if (!Files.isRegularFile(candidate) || size > 0 && Files.size(candidate) != size
                        || !sha256.equals(Http.sha256(candidate))) continue;
                place(candidate, jar);
                return true;
            } catch (IOException error) {
                log.warn("Could not reuse " + candidate + ": " + error);
            }
        }
        return false;
    }

    /** Hard-links {@code source} to {@code target}, or copies it where the drive has no hard links. */
    private static void place(Path source, Path target) throws IOException {
        Path staging = target.resolveSibling(target.getFileName() + ".part");
        Files.deleteIfExists(staging);
        try {
            try {
                Files.createLink(staging, source);
            } catch (IOException | UnsupportedOperationException | SecurityException ignored) {
                Files.copy(source, staging, StandardCopyOption.REPLACE_EXISTING);
            }
            FileUtil.move(staging, target);
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    public void selectFabric(Installed installed) throws IOException {
        if (!isIntactFabric(installed.jar, installed.size, installed.sha256))
            throw new LauncherException(ErrorCode.SOURCE_DAMAGED, I18n.t("The Fabric 26.4 Vibe JAR is invalid."));
        activateFabricJar(installed.jar, modsDirectory264());
        settings.setSelectedVibeVersion(true, installed.tag);
    }

    public void clearActiveFabric() throws IOException {
        Path slot = modsDirectory264().resolve(MANAGED_FABRIC_JAR);
        if (!Files.isSymbolicLink(slot) && isFabricVibeJar(slot)) Files.delete(slot);
    }

    private static boolean isFabricAssetName(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return (lower.startsWith("vibe-fabric-26.4-") || lower.startsWith("vibe-26.4-"))
                && lower.endsWith(".jar") && !lower.contains("sources") && !lower.contains("javadoc");
    }

    /** Links or copies a verified Fabric 26.4 Vibe JAR into the 26.4 mods directory. */
    public void activateFabricJar(Path jar, Path modsDir) throws IOException {
        if (!isFabricVibeJar(jar)) {
            throw new LauncherException(ErrorCode.SOURCE_DAMAGED, I18n.t("The Fabric 26.4 Vibe JAR is invalid."));
        }
        Files.createDirectories(modsDir);
        Path destination = modsDir.resolve(MANAGED_FABRIC_JAR);
        if (Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(destination) || !isFabricVibeJar(destination)) {
                throw new LauncherException(ErrorCode.MOD_NAME_TAKEN,
                        I18n.t("The file {0} already occupies the launcher's Vibe slot.", MANAGED_FABRIC_JAR));
            }
        }
        if (!Files.exists(destination) || !Files.isSameFile(jar, destination)) {
            Path staging = Files.createTempFile(modsDir, ".vibe-install-", ".tmp");
            try {
                Files.copy(jar, staging, StandardCopyOption.REPLACE_EXISTING);
                FileUtil.move(staging, destination);
            } finally {
                Files.deleteIfExists(staging);
            }
        }
        for (Path child : FileUtil.children(modsDir)) {
            if (OLDER_FABRIC_NAME.matcher(child.getFileName().toString()).matches()
                    && !Files.isSymbolicLink(child) && isFabricVibeJar(child)) {
                Files.delete(child);
            }
        }
    }

    private static boolean isIntactFabric(Path jar, long size, String sha256) {
        if (!Files.isRegularFile(jar)) return false;
        if (size > 0 && safeSize(jar) != size) return false;
        if (!sha256.isEmpty()) {
            try { if (!sha256.equals(Http.sha256(jar))) return false; }
            catch (IOException ignored) { return false; }
        }
        return isFabricVibeJar(jar);
    }

    /** Checks the mod ID before replacing or removing a candidate Vibe core JAR. */
    public static boolean isFabricVibeJar(Path jar) {
        if (!Files.isRegularFile(jar)) return false;
        try {
            ZipFile zip = new ZipFile(jar.toFile());
            try {
                java.util.zip.ZipEntry metadata = zip.getEntry("fabric.mod.json");
                if (metadata == null || metadata.getSize() < 0 || metadata.getSize() > 64 * 1024) return false;
                try (java.io.InputStream input = zip.getInputStream(metadata)) {
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    for (int count; (count = input.read(buffer)) != -1; ) {
                        if (bytes.size() + count > 64 * 1024) return false;
                        bytes.write(buffer, 0, count);
                    }
                    return "vibe".equals(Json.string(Json.object(Json.parse(
                            new String(bytes.toByteArray(), StandardCharsets.UTF_8))), "id"));
                }
            } finally {
                zip.close();
            }
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    // ---- helpers ---------------------------------------------------------

    private static String fetchSum(String url) throws IOException {
        String text = Http.getText(url, 4096).trim();
        for (String piece : text.split("\\s+")) {
            String lower = piece.toLowerCase(java.util.Locale.ROOT);
            if (lower.matches("[0-9a-f]{64}")) return lower;
        }
        return "";
    }

    private static boolean isIntact(Path jar, long size, String sha256) {
        if (!Files.isRegularFile(jar)) return false;
        if (size > 0 && safeSize(jar) != size) return false;
        if (!sha256.isEmpty()) {
            try {
                if (!sha256.equals(Http.sha256(jar))) return false;
            } catch (IOException ignored) {
                return false;
            }
        }
        return isVibeJar(jar);
    }

    /** A real mod JAR opens and carries {@code mcmod.info}; error pages and HTML do not. */
    static boolean isVibeJar(Path jar) {
        if (!Files.isRegularFile(jar)) return false;
        try {
            ZipFile zip = new ZipFile(jar.toFile());
            try {
                return zip.getEntry("mcmod.info") != null;
            } finally {
                zip.close();
            }
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    private static boolean isVibeJar(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith(JAR_PREFIX.toLowerCase(java.util.Locale.ROOT)) && lower.endsWith(".jar");
    }

    private static long safeSize(Path file) {
        try { return Files.size(file); } catch (IOException ignored) { return 0; }
    }

    private static String value(Properties values, String key, String fallback) {
        String value = values.getProperty(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private static long number(Properties values, String key) {
        try { return Long.parseLong(value(values, key, "0")); } catch (NumberFormatException ignored) { return 0; }
    }
}
