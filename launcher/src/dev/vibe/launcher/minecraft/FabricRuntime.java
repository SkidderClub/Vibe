package dev.vibe.launcher.minecraft;

import dev.vibe.launcher.VibeLauncher;
import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.AppPaths;
import dev.vibe.launcher.core.ErrorCode;
import dev.vibe.launcher.core.FileUtil;
import dev.vibe.launcher.core.Http;
import dev.vibe.launcher.core.I18n;
import dev.vibe.launcher.core.Json;
import dev.vibe.launcher.core.LauncherException;
import dev.vibe.launcher.core.Platform;
import dev.vibe.launcher.core.Progress;
import dev.vibe.launcher.core.Text;
import dev.vibe.launcher.game.BundledMods;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minecraft 26.4 + Fabric Loader + Fabric API and the switched-on mods of {@link BundledMods}, managed by the launcher.
 * Mirrors {@link GameRuntime} while isolating libraries, assets, and mods from 1.8.9 Forge.
 */
public final class FabricRuntime {
    public static final String MC_VERSION = "26.4";
    public static final String FABRIC_LOADER = "0.20.1";
    public static final String FABRIC_API_VERSION = "0.169.3+26.4";
    public static final String SODIUM_MODRINTH = "https://api.modrinth.com/maven/maven/modrinth/AANobbMI/Q5eO2uNw/AANobbMI-Q5eO2uNw.jar";
    public static final String IRIS_MODRINTH = "https://api.modrinth.com/maven/maven/modrinth/YL57xq9U/ZPKMScvh/YL57xq9U-ZPKMScvh.jar";
    public static final String VOICE_CHAT_MODRINTH = "https://api.modrinth.com/maven/maven/modrinth/9eGKb6K1/jIagR3Ed/9eGKb6K1-jIagR3Ed.jar";
    public static final String WORLD_DOWNLOADER_MODRINTH = "https://cdn.modrinth.com/data/6laLsdw3/versions/RwvJ8Qy4/simple-world-downloader-fabric-1.6.2%2B26.4.1.jar";
    private static final String FABRIC_LOADER_SHA256 = "d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad";
    private static final String FABRIC_API_MAVEN = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/"
            + FABRIC_API_VERSION + "/fabric-api-" + FABRIC_API_VERSION + ".jar";
    private static final String VERSION_MANIFEST = "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String FABRIC_PROFILE_URL = "https://meta.fabricmc.net/v2/versions/loader/"
            + MC_VERSION + "/" + FABRIC_LOADER + "/profile/json";
    private static final String MOJANG_MAVEN = "https://libraries.minecraft.net/";
    private static final String FABRIC_MAVEN = "https://maven.fabricmc.net/";
    private static final String MAVEN_CENTRAL = "https://repo1.maven.org/maven2/";
    private static final long LIBRARY_LIMIT = 256L * 1024L * 1024L;
    private static final String MAIN_CLASS = "net.fabricmc.loader.impl.launch.knot.KnotClient";

    // Fabric Maven publishes the API checksum. The Modrinth JAR hashes were
    // pinned after verifying each file against the release's published SHA-512.
    private enum Download {
        FABRIC_API(null, "fabric-api-" + FABRIC_API_VERSION + ".jar", FABRIC_API_MAVEN,
                "53b9c4db99453483854381d6147f1ae4865aed50c348a38c3108765e04cdf926", "Downloading Fabric API"),
        SODIUM(BundledMods.Mod.SODIUM, BundledMods.Mod.SODIUM.fileName, SODIUM_MODRINTH,
                "bc0ba7ee823b83b141064d7cc6a6c4ad1c364675ca9004d0bfa39dcb3e1004ce", "Downloading Sodium"),
        IRIS(BundledMods.Mod.IRIS, BundledMods.Mod.IRIS.fileName, IRIS_MODRINTH,
                "e9110a5cff5a9529d022bf94e36a9fdcb531fea31d7c647147a480ed40eebc45", "Downloading Iris"),
        // The Vibe build runs against the same file, see fabric/build.gradle.
        VOICE_CHAT(BundledMods.Mod.VOICE_CHAT, BundledMods.Mod.VOICE_CHAT.fileName, VOICE_CHAT_MODRINTH,
                "544df9062b39cb77524712b53a39a6bf7e17f30991c8fd090c1e0758b52abda7", "Downloading Simple Voice Chat"),
        WORLD_DOWNLOADER(BundledMods.Mod.WORLD_DOWNLOADER, BundledMods.Mod.WORLD_DOWNLOADER.fileName, WORLD_DOWNLOADER_MODRINTH,
                "a34860e160b7f6d939a8839c9d313cac4079f62af2abe4a59d4fcfe51db1494d", "Downloading World Downloader");

        /** The switch on the Mods page, or {@code null} for what Vibe cannot start without. */
        final BundledMods.Mod mod;
        final String filename, url, sha256, message;

        Download(BundledMods.Mod mod, String filename, String url, String sha256, String message) {
            this.mod = mod;
            this.filename = filename;
            this.url = url;
            this.sha256 = sha256;
            this.message = message;
        }
    }

    public static final class Prepared {
        public final Path gameDir, minecraft, clientJar, assets, assetIndex;
        public final String assetIndexName, versionName, mainClass;
        public final List<Path> classpath;

        Prepared(Path gameDir, Path minecraft, Path clientJar, Path assets, Path assetIndex,
                String assetIndexName, String versionName, String mainClass, List<Path> classpath) {
            this.gameDir = gameDir;
            this.minecraft = minecraft;
            this.clientJar = clientJar;
            this.assets = assets;
            this.assetIndex = assetIndex;
            this.assetIndexName = assetIndexName;
            this.versionName = versionName;
            this.mainClass = mainClass;
            this.classpath = classpath;
        }
    }

    private final AppPaths paths;
    private final AppLog log;
    private final BundledMods bundled;

    public FabricRuntime(AppPaths paths, AppLog log, BundledMods bundled) {
        this.paths = paths;
        this.log = log;
        this.bundled = bundled;
    }

    private Path root() { return paths.minecraft264(); }
    private Path versionJson() { return root().resolve("versions").resolve(MC_VERSION + ".json"); }
    private Path fabricProfileJson() { return root().resolve("versions").resolve("fabric-loader-" + FABRIC_LOADER + "-" + MC_VERSION + ".json"); }
    private Path clientJar() { return root().resolve("client.jar"); }
    private Path stamp() { return root().resolve(".stamp"); }

    public boolean isReady() {
        try {
            if (!Files.isRegularFile(clientJar()) || !Files.isRegularFile(versionJson()) || !Files.isRegularFile(fabricProfileJson())) return false;
            Map<String, Object> stamp = stampValues();
            if (!MC_VERSION.equals(Json.string(stamp, "minecraft"))) return false;
            if (!FABRIC_LOADER.equals(Json.string(stamp, "fabricLoader"))) return false;
            if (!FABRIC_API_VERSION.equals(Json.string(stamp, "fabricApi"))) return false;
            if (!MavenLibrary.osName().equals(Json.string(stamp, "os"))) return false;
            if (!MavenLibrary.archName().equals(Json.string(stamp, "arch"))) return false;
            String assetIndex = Json.string(stamp, "assetIndex");
            if (assetIndex.isEmpty() || !Files.isRegularFile(root().resolve("assets").resolve("indexes").resolve(assetIndex + ".json"))) return false;
            Path mods = paths.profile264().resolve("mods");
            for (Download mod : Download.values()) {
                if (wanted(mod) && !isChecked(mods.resolve(mod.filename), 0, "", mod.sha256)) return false;
            }
            verifiedClasspath(readJson(versionJson(), ErrorCode.RUNTIME_INCOMPLETE),
                    readJson(fabricProfileJson(), ErrorCode.RUNTIME_INCOMPLETE));
            return true;
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    private boolean wanted(Download download) { return download.mod == null || bundled.enabled(download.mod); }

    public void ensure(Progress progress, boolean force) throws IOException {
        bundled.applyFiles();
        if (!force && isReady()) {
            progress.update(I18n.t("Minecraft 26.4 is ready"), null, 1);
            return;
        }
        Files.createDirectories(root());
        progress.update(I18n.t("Checking Minecraft 26.4 files"), null, 0.01);
        Map<String, Object> entry = versionEntry();
        Map<String, Object> version = fetchJson(Json.string(entry, "url"), versionJson(),
                ErrorCode.MINECRAFT_DOWNLOAD, 8 * 1024 * 1024);
        String assetIndexName = Json.string(Json.object(version, "assetIndex"), "id");
        if (assetIndexName.isEmpty()) assetIndexName = MC_VERSION;

        Map<String, Object> clientDownload = Json.object(Json.object(version, "downloads"), "client");
        downloadChecked(clientJar(), Json.string(clientDownload, "url"), Json.number(clientDownload, "size", 0),
                Json.string(clientDownload, "sha1"), ErrorCode.MINECRAFT_DOWNLOAD,
                I18n.t("Downloading Minecraft {0}", MC_VERSION), progress.range(0.02, 0.14));

        Map<String, Object> fabricProfile = fetchJson(FABRIC_PROFILE_URL, fabricProfileJson(),
                ErrorCode.FABRIC_DOWNLOAD, 4 * 1024 * 1024);

        List<Path> libraries = downloadLibraries(version, fabricProfile, progress.range(0.14, 0.42));

        Map<String, Object> assetIndex = fetchJson(Json.string(Json.object(version, "assetIndex"), "url"),
                root().resolve("assets").resolve("indexes").resolve(assetIndexName + ".json"),
                ErrorCode.ASSET_DOWNLOAD, 64 * 1024 * 1024);
        downloadAssets(assetIndex, progress.range(0.42, 0.80));
        downloadBundledMods(progress.range(0.80, 1.0));

        writeStamp(assetIndexName);
        log.info("Minecraft " + MC_VERSION + " Fabric runtime ready (" + libraries.size() + " libraries).");
        progress.update(I18n.t("Minecraft 26.4 is ready"), null, 1);
    }

    public void repair(Progress progress) throws IOException {
        log.info("Repairing the Minecraft 26.4 Fabric runtime.");
        FileUtil.deleteTree(root());
        ensure(progress, true);
    }

    private Map<String, Object> versionEntry() throws IOException {
        Map<String, Object> manifest = fetchJson(VERSION_MANIFEST, root().resolve("version_manifest.json"),
                ErrorCode.MINECRAFT_DOWNLOAD, 8 * 1024 * 1024);
        for (Object item : Json.array(manifest, "versions")) {
            Map<String, Object> version = Json.object(item);
            if (MC_VERSION.equals(Json.string(version, "id"))) return version;
        }
        throw new LauncherException(ErrorCode.MINECRAFT_DOWNLOAD, I18n.t("Mojang no longer offers Minecraft {0}.", MC_VERSION));
    }

    private List<Path> downloadLibraries(Map<String, Object> version, Map<String, Object> fabric, Progress progress) throws IOException {
        List<Library> libraries = libraries(version, fabric);
        List<Path> files = new ArrayList<Path>();
        int index = 0;
        for (Library library : libraries) {
            index++;
            Path target = FileUtil.resolveInside(root().resolve("libraries"), library.path);
            progress.update(I18n.t("Downloading Minecraft 26.4 libraries"), index + " / " + libraries.size() + ": " + library.fileName,
                    (double) index / Math.max(1, libraries.size()));
            downloadLibrary(library, target);
            files.add(target);
        }
        return files;
    }

    private static List<Library> libraries(Map<String, Object> version, Map<String, Object> fabric) {
        Map<String, Library> merged = new LinkedHashMap<String, Library>();
        collectLibraries(Json.array(version, "libraries"), false, merged);
        collectLibraries(Json.array(fabric, "libraries"), true, merged);
        return new ArrayList<Library>(merged.values());
    }

    private static void collectLibraries(List<Object> items, boolean override, Map<String, Library> into) {
        for (Object item : items) {
            Map<String, Object> entry = Json.object(item);
            if (!MavenLibrary.allowed(Json.array(entry, "rules"))) continue;
            String coordinate = Json.string(entry, "name");
            if (coordinate.isEmpty()) continue;
            String key = MavenLibrary.key(coordinate);
            if (key.isEmpty()) continue;
            Map<String, Object> artifact = Json.object(Json.object(entry, "downloads"), "artifact");
            Library library = new Library();
            library.fileName = MavenLibrary.fileName(coordinate);
            String path = Json.string(artifact, "path");
            library.path = path.isEmpty() ? MavenLibrary.path(coordinate) : path;
            library.sha1 = Json.string(artifact, "sha1");
            library.size = Json.number(artifact, "size", 0);
            library.sha256 = Json.string(artifact, "sha256");
            if (override) {
                library.sha1 = Json.string(entry, "sha1");
                library.sha256 = Json.string(entry, "sha256");
                library.size = Json.number(entry, "size", library.size);
                if (("net.fabricmc:fabric-loader:" + FABRIC_LOADER).equals(coordinate)) library.sha256 = FABRIC_LOADER_SHA256;
            }
            library.baseUrl = Json.string(entry, "url");
            if (library.baseUrl.isEmpty()) library.baseUrl = Json.string(artifact, "url");
            if (override) into.put(key, library);
            else if (!into.containsKey(key)) into.put(key, library);
        }
    }

    private void downloadBundledMods(Progress progress) throws IOException {
        Path mods = paths.profile264().resolve("mods");
        Files.createDirectories(mods);
        Download[] entries = Download.values();
        for (int i = 0; i < entries.length; i++) {
            Download mod = entries[i];
            if (!wanted(mod)) continue;
            downloadChecked(mods.resolve(mod.filename), mod.url, 0, "", mod.sha256, ErrorCode.MINECRAFT_DOWNLOAD,
                    I18n.t(mod.message), progress.range((double)i / entries.length, (double)(i + 1) / entries.length));
        }
    }

    private void downloadAssets(Map<String, Object> index, Progress progress) throws IOException {
        Map<String, Object> objects = Json.object(index, "objects");
        if (objects.isEmpty()) throw new LauncherException(ErrorCode.ASSET_DOWNLOAD, I18n.t("Minecraft's asset list is empty."));
        final Map<String, Long> assets = GameRuntime.uniqueAssets(objects);
        final int total = assets.size();
        final AtomicInteger done = new AtomicInteger();
        final Path objectsDir = root().resolve("assets").resolve("objects");
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<?>> tasks = new ArrayList<Future<?>>();
        try {
            for (final Map.Entry<String, Long> asset : assets.entrySet()) {
                tasks.add(pool.submit(new Runnable() {
                    @Override public void run() {
                        String hash = asset.getKey();
                        long size = asset.getValue();
                        Path target = objectsDir.resolve(hash.substring(0, 2)).resolve(hash);
                        try {
                            downloadChecked(target, "https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash,
                                    size, hash, ErrorCode.ASSET_DOWNLOAD, null, null);
                        } catch (IOException error) {
                            throw new RuntimeException(error);
                        }
                        int count = done.incrementAndGet();
                        progress.update(I18n.t("Downloading Minecraft 26.4 assets"), count + " / " + total, (double) count / total);
                    }
                }));
            }
            for (Future<?> task : tasks) {
                try { task.get(); }
                catch (ExecutionException error) {
                    Throwable cause = error.getCause();
                    Throwable io = cause != null && cause.getCause() instanceof IOException ? cause.getCause() : cause;
                    throw LauncherException.wrap(io instanceof IOException ? (IOException) io : new IOException(io),
                            ErrorCode.ASSET_DOWNLOAD, I18n.t("Minecraft's game files could not be downloaded."));
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    throw new java.io.InterruptedIOException("Cancelled.");
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    public Prepared prepared() throws IOException {
        if (!isReady()) throw new LauncherException(ErrorCode.RUNTIME_INCOMPLETE,
                I18n.t("Minecraft 26.4 files are incomplete. Use Settings → Troubleshooting → Repair game files."));
        Map<String, Object> version = readJson(versionJson(), ErrorCode.RUNTIME_INCOMPLETE);
        Map<String, Object> fabric = readJson(fabricProfileJson(), ErrorCode.RUNTIME_INCOMPLETE);
        String assetIndexName = Json.string(Json.object(version, "assetIndex"), "id");
        if (assetIndexName.isEmpty()) assetIndexName = Json.string(stampValues(), "assetIndex");
        String versionName = Json.string(fabric, "id");
        if (versionName.isEmpty()) versionName = "fabric-loader-" + FABRIC_LOADER + "-" + MC_VERSION;
        List<Path> classpath = verifiedClasspath(version, fabric);
        return new Prepared(paths.profile264(), root(), clientJar(), root().resolve("assets"),
                root().resolve("assets").resolve("indexes").resolve(assetIndexName + ".json"),
                assetIndexName, versionName, MAIN_CLASS, classpath);
    }

    private List<Path> verifiedClasspath(Map<String, Object> version, Map<String, Object> fabric) throws IOException {
        List<Library> declared = libraries(version, fabric);
        if (declared.isEmpty()) throw new LauncherException(ErrorCode.RUNTIME_INCOMPLETE, I18n.t("No Minecraft libraries were declared."));
        List<Path> classpath = new ArrayList<Path>();
        for (Library library : declared) {
            Path file = FileUtil.resolveInside(root().resolve("libraries"), library.path);
            if (!isChecked(file, library.size, library.sha1, library.sha256))
                throw new LauncherException(ErrorCode.RUNTIME_INCOMPLETE, I18n.t("The Minecraft library {0} is missing or damaged.", library.fileName));
            classpath.add(file);
        }
        Map<String, Object> client = Json.object(Json.object(version, "downloads"), "client");
        if (!isChecked(clientJar(), Json.number(client, "size", 0), Json.string(client, "sha1"), ""))
            throw new LauncherException(ErrorCode.RUNTIME_INCOMPLETE, I18n.t("The Minecraft client JAR is missing or damaged."));
        classpath.add(clientJar());
        return classpath;
    }

    public LaunchCommand.Launch launch(Path javaHome, int memoryMb, String name, String uuid, Path readyFile, Set<String> skippedMods) throws IOException {
        Prepared prepared = prepared();
        Path java = Platform.javaExecutable(javaHome, false);
        if (!Files.isRegularFile(java)) {
            throw new LauncherException(ErrorCode.JAVA_BROKEN, I18n.t("Java 25 is missing at {0}.", java));
        }
        return buildLaunchCommand(java, prepared, memoryMb, name, uuid, readyFile, skippedMods);
    }

    /** Pure command builder for Fabric 26.4 (unit-tested without touching the network). */
    public static LaunchCommand.Launch buildLaunchCommand(Path java, Prepared prepared, int memoryMb,
            String name, String uuid, Path readyFile, Set<String> skippedMods) {
        String player = Text.blank(name) ? "Player" : name.trim();
        String playerUuid = Text.blank(uuid) ? GameRuntime.offlineUuid(player) : uuid.trim();
        List<String> command = new ArrayList<String>();
        command.add(java.toString());
        command.add("-Xmx" + memoryMb + "m");
        command.add("-DFabricMcEmu=net.minecraft.client.main.Main");
        command.add("-Dminecraft.launcher.brand=" + VibeLauncher.PRODUCT.replace(' ', '_'));
        command.add("-Dminecraft.launcher.version=" + VibeLauncher.VERSION);
        if (!skippedMods.isEmpty()) command.add("-Dfabric.debug.disableModIds=" + String.join(",", skippedMods));
        if (Platform.os() == Platform.Os.MAC) command.add("-XstartOnFirstThread");
        command.add("-cp");
        StringBuilder cp = new StringBuilder();
        for (Path entry : prepared.classpath) {
            if (cp.length() > 0) cp.append(File.pathSeparatorChar);
            cp.append(entry);
        }
        command.add(cp.toString());
        command.add(prepared.mainClass);
        command.add("--username"); command.add(player);
        command.add("--version"); command.add(prepared.versionName);
        command.add("--gameDir"); command.add(prepared.gameDir.toString());
        command.add("--assetsDir"); command.add(prepared.assets.toString());
        command.add("--assetIndex"); command.add(prepared.assetIndexName);
        command.add("--uuid"); command.add(playerUuid.replace("-", ""));
        command.add("--accessToken"); command.add("0");
        command.add("--userType"); command.add("msa");
        command.add("--versionType"); command.add("release");

        Map<String, String> environment = new LinkedHashMap<String, String>();
        environment.put("VIBE_NO_PAUSE", "1");
        if (readyFile != null) environment.put("VIBE_LAUNCH_READY_FILE", readyFile.toString());
        return new LaunchCommand.Launch(command, prepared.gameDir, environment);
    }

    private static final class Library {
        String fileName, path, sha1, sha256, baseUrl;
        long size;
    }

    private void downloadLibrary(Library library, Path target) throws IOException {
        if (isChecked(target, library.size, library.sha1, library.sha256)) return;
        List<String> urls = new ArrayList<String>();
        if (library.baseUrl != null && !library.baseUrl.isEmpty()) {
            String base = library.baseUrl.trim();
            if (base.startsWith("http://")) base = "https://" + base.substring(7);
            if (base.endsWith(".jar")) urls.add(base);
            else urls.add(base.endsWith("/") ? base + library.path : base + "/" + library.path);
        }
        urls.add(FABRIC_MAVEN + library.path);
        urls.add(MOJANG_MAVEN + library.path);
        urls.add(MAVEN_CENTRAL + library.path);
        IOException last = null;
        for (String url : urls) {
            try {
                downloadChecked(target, url, library.size, library.sha1, library.sha256, ErrorCode.MINECRAFT_DOWNLOAD, null, null);
                return;
            } catch (IOException error) { last = error; }
        }
        throw LauncherException.wrap(last, ErrorCode.MINECRAFT_DOWNLOAD,
                I18n.t("The Minecraft library {0} could not be downloaded.", library.fileName));
    }

    private void downloadChecked(Path target, String url, long size, String sha1, ErrorCode fallback,
            String message, Progress progress) throws IOException {
        downloadChecked(target, url, size, sha1, "", fallback, message, progress);
    }

    static void downloadChecked(Path target, String url, long size, String sha1, String sha256, ErrorCode fallback,
            String message, Progress progress) throws IOException {
        if (isChecked(target, size, sha1, sha256)) return;
        if (!sha256.matches("[0-9a-fA-F]{64}") && !sha1.matches("[0-9a-fA-F]{40}"))
            throw new LauncherException(fallback, I18n.t("No trusted checksum was provided for {0}.", target.getFileName()));
        if (url == null || url.isEmpty()) throw new LauncherException(fallback, I18n.t("A Minecraft file has no download address."));
        Path directory = target.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        if (message != null && progress != null) progress.update(message, null, -1);
        Path staging = Files.createTempFile(directory, ".vibe-download-", ".tmp");
        try {
            Http.download(url, staging, size > 0 ? size + 1024L * 1024L : LIBRARY_LIMIT,
                    message == null || progress == null ? null : progress.bytes(message));
            if (!isChecked(staging, size, sha1, sha256))
                throw new LauncherException(fallback, I18n.t("The download for {0} did not match its checksum.", target.getFileName()));
            FileUtil.move(staging, target);
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    private static boolean isChecked(Path file, long size, String sha1, String sha256) {
        if (!Files.isRegularFile(file) || Files.isSymbolicLink(file)) return false;
        try {
            if (size > 0 && Files.size(file) != size) return false;
            if (sha256.matches("[0-9a-fA-F]{64}")) return sha256.equalsIgnoreCase(Http.sha256(file));
            return sha1.matches("[0-9a-fA-F]{40}") && sha1.equalsIgnoreCase(Http.sha1(file));
        } catch (IOException ignored) { return false; }
    }

    private Map<String, Object> fetchJson(String url, Path cache, ErrorCode fallback, int limit) throws IOException {
        if (Files.isRegularFile(cache)) {
            try { return Json.object(Json.parse(new String(Files.readAllBytes(cache), StandardCharsets.UTF_8))); }
            catch (IOException ignored) { }
        }
        try {
            String text = Http.getText(url, limit);
            Map<String, Object> result = Json.object(Json.parse(text));
            if (result.isEmpty()) throw new IOException("The download is not a JSON object.");
            FileUtil.writeText(cache, text);
            return result;
        } catch (IOException error) {
            throw LauncherException.wrap(error, fallback, I18n.t("A Minecraft file list could not be downloaded."));
        }
    }

    private static Map<String, Object> readJson(Path file, ErrorCode fallback) throws IOException {
        try { return Json.object(Json.parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))); }
        catch (IOException error) { throw LauncherException.wrap(error, fallback, I18n.t("The Fabric launch profile is unreadable.")); }
    }

    private Map<String, Object> stampValues() throws IOException {
        if (!Files.isRegularFile(stamp())) return Collections.emptyMap();
        return Json.object(Json.parse(new String(Files.readAllBytes(stamp()), StandardCharsets.UTF_8)));
    }

    private void writeStamp(String assetIndexName) throws IOException {
        StringBuilder json = new StringBuilder("{\n");
        json.append("  \"minecraft\": \"").append(MC_VERSION).append("\",\n");
        json.append("  \"fabricLoader\": \"").append(FABRIC_LOADER).append("\",\n");
        json.append("  \"fabricApi\": \"").append(FABRIC_API_VERSION).append("\",\n");
        json.append("  \"assetIndex\": \"").append(assetIndexName).append("\",\n");
        json.append("  \"os\": \"").append(MavenLibrary.osName()).append("\",\n");
        json.append("  \"arch\": \"").append(MavenLibrary.archName()).append("\",\n");
        json.append("  \"installed\": ").append(System.currentTimeMillis()).append("\n}");
        FileUtil.writeText(stamp(), json.toString());
    }

}
