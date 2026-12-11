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
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minecraft 26.4 + Fabric Loader + Fabric API + Sodium + Iris runtime managed by the launcher.
 * Mirrors {@link GameRuntime} while isolating libraries, assets, and mods from 1.8.9 Forge.
 */
public final class FabricRuntime {
    public static final String MC_VERSION = "26.4";
    public static final String FABRIC_LOADER = "0.20.1";
    public static final String FABRIC_API_VERSION = "0.169.3+26.4";
    public static final String SODIUM_MODRINTH = "https://api.modrinth.com/maven/maven/modrinth/AANobbMI/Q5eO2uNw/AANobbMI-Q5eO2uNw.jar";
    public static final String IRIS_MODRINTH = "https://api.modrinth.com/maven/maven/modrinth/YL57xq9U/ZPKMScvh/YL57xq9U-ZPKMScvh.jar";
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

    public FabricRuntime(AppPaths paths, AppLog log) {
        this.paths = paths;
        this.log = log;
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
            return Files.isRegularFile(mods.resolve("fabric-api-" + FABRIC_API_VERSION + ".jar"))
                    && Files.isRegularFile(mods.resolve("sodium-0.9.4+mc26.4.jar"))
                    && Files.isRegularFile(mods.resolve("iris-1.12.4+mc26.4.jar"));
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    public void ensure(Progress progress, boolean force) throws IOException {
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
                ErrorCode.FORGE_DOWNLOAD, 4 * 1024 * 1024);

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
        Map<String, Library> merged = new LinkedHashMap<String, Library>();
        collectLibraries(Json.array(version, "libraries"), false, merged);
        collectLibraries(Json.array(fabric, "libraries"), true, merged);
        List<Library> libraries = new ArrayList<Library>(merged.values());
        List<Path> files = new ArrayList<Path>();
        int index = 0;
        for (Library library : libraries) {
            index++;
            Path target = root().resolve("libraries").resolve(library.path);
            progress.update(I18n.t("Downloading Minecraft 26.4 libraries"), index + " / " + libraries.size() + "  ·  " + library.fileName,
                    (double) index / Math.max(1, libraries.size()));
            downloadLibrary(library, target);
            files.add(target);
        }
        return files;
    }

    private void collectLibraries(List<Object> items, boolean override, Map<String, Library> into) {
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
            library.baseUrl = Json.string(entry, "url");
            if (library.baseUrl.isEmpty()) library.baseUrl = Json.string(artifact, "url");
            if (override) into.put(key, library);
            else if (!into.containsKey(key)) into.put(key, library);
        }
    }

    private void downloadBundledMods(Progress progress) throws IOException {
        Path mods = paths.profile264().resolve("mods");
        Files.createDirectories(mods);
        downloadModIfMissing(mods.resolve("fabric-api-" + FABRIC_API_VERSION + ".jar"), FABRIC_API_MAVEN,
                I18n.t("Downloading Fabric API"), progress.range(0, 0.4));
        downloadModIfMissing(mods.resolve("sodium-0.9.4+mc26.4.jar"), SODIUM_MODRINTH,
                I18n.t("Downloading Sodium"), progress.range(0.4, 0.7));
        downloadModIfMissing(mods.resolve("iris-1.12.4+mc26.4.jar"), IRIS_MODRINTH,
                I18n.t("Downloading Iris"), progress.range(0.7, 1.0));
    }

    private void downloadModIfMissing(Path target, String url, String message, Progress progress) throws IOException {
        if (Files.isRegularFile(target) && Files.size(target) > 0) return;
        progress.update(message, null, -1);
        Http.download(url, target, 64L * 1024L * 1024L, progress.bytes(message));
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
        String mainClass = Json.string(fabric, "mainClass");
        if (mainClass.isEmpty()) mainClass = MAIN_CLASS;
        String versionName = Json.string(fabric, "id");
        if (versionName.isEmpty()) versionName = "fabric-loader-" + FABRIC_LOADER + "-" + MC_VERSION;
        List<Path> classpath = new ArrayList<Path>();
        collectJars(root().resolve("libraries"), classpath, 0);
        Collections.sort(classpath);
        classpath.add(clientJar());
        return new Prepared(paths.profile264(), root(), clientJar(), root().resolve("assets"),
                root().resolve("assets").resolve("indexes").resolve(assetIndexName + ".json"),
                assetIndexName, versionName, mainClass, classpath);
    }

    public LaunchCommand.Launch launch(Path javaHome, int memoryMb, String name, String uuid, Path readyFile) throws IOException {
        Prepared prepared = prepared();
        Path java = Platform.javaExecutable(javaHome, false);
        if (!Files.isRegularFile(java)) {
            throw new LauncherException(ErrorCode.JAVA_BROKEN, I18n.t("Java 25 is missing at {0}.", java));
        }
        return buildLaunchCommand(java, prepared, memoryMb, name, uuid, readyFile);
    }

    /** Pure command builder for Fabric 26.4 (unit-tested without touching the network). */
    public static LaunchCommand.Launch buildLaunchCommand(Path java, Prepared prepared, int memoryMb,
            String name, String uuid, Path readyFile) {
        String player = Text.blank(name) ? "Player" : name.trim();
        String playerUuid = Text.blank(uuid) ? GameRuntime.offlineUuid(player) : uuid.trim();
        List<String> command = new ArrayList<String>();
        command.add(java.toString());
        command.add("-Xmx" + memoryMb + "m");
        command.add("-DFabricMcEmu=net.minecraft.client.main.Main");
        command.add("-Dminecraft.launcher.brand=" + VibeLauncher.PRODUCT.replace(' ', '_'));
        command.add("-Dminecraft.launcher.version=" + VibeLauncher.VERSION);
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
        String fileName, path, sha1, baseUrl;
        long size;
    }

    private void downloadLibrary(Library library, Path target) throws IOException {
        if (isChecked(target, library.size, library.sha1)) return;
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
                downloadChecked(target, url, library.size, library.sha1, ErrorCode.MINECRAFT_DOWNLOAD, null, null);
                return;
            } catch (IOException error) { last = error; }
        }
        throw LauncherException.wrap(last, ErrorCode.MINECRAFT_DOWNLOAD,
                I18n.t("The Minecraft library {0} could not be downloaded.", library.fileName));
    }

    private void downloadChecked(Path target, String url, long size, String sha1, ErrorCode fallback,
            String message, Progress progress) throws IOException {
        if (isChecked(target, size, sha1)) return;
        if (url == null || url.isEmpty()) throw new LauncherException(fallback, I18n.t("A Minecraft file has no download address."));
        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.deleteIfExists(target);
        if (message != null && progress != null) progress.update(message, null, -1);
        Http.download(url, target, size > 0 ? size + 1024L * 1024L : LIBRARY_LIMIT,
                message == null || progress == null ? null : progress.bytes(message));
        if (!isChecked(target, size, sha1)) {
            Files.deleteIfExists(target);
            throw new LauncherException(fallback, I18n.t("A downloaded Minecraft file is damaged."));
        }
    }

    private static boolean isChecked(Path file, long size, String sha1) {
        if (!Files.isRegularFile(file)) return false;
        try {
            if (size > 0 && Files.size(file) != size) return false;
            return sha1 == null || sha1.isEmpty() || sha1.equalsIgnoreCase(Http.sha1(file));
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

    private static void collectJars(Path directory, List<Path> into, int depth) {
        if (depth > 8 || !Files.isDirectory(directory)) return;
        for (Path child : FileUtil.children(directory)) {
            String name = child.getFileName().toString().toLowerCase(Locale.ROOT);
            if (Files.isDirectory(child)) collectJars(child, into, depth + 1);
            else if (name.endsWith(".jar") && Files.isRegularFile(child)) into.add(child);
        }
    }
}
