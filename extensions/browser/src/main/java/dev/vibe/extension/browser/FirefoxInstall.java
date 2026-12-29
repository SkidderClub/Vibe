package dev.vibe.extension.browser;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Vibe's own copy of Firefox ESR, straight from Mozilla. It never touches a Firefox that is installed on the computer. */
final class FirefoxInstall {
    /** The release line this extension was made for. Mozilla keeps it safe with small updates. */
    static final String LINE = "153.", TESTED = "153.9.0esr";
    private static final String RELEASES = "https://archive.mozilla.org/pub/firefox/releases/";
    private static final Pattern VERSION = Pattern.compile("\\d+(\\.\\d+){1,3}esr");
    private static final List<String> FILES = List.of("Vibe.sys.mjs", "VibeMediaParent.sys.mjs", "VibeMediaChild.sys.mjs");

    enum Os {
        WINDOWS("win64/en-US/Firefox Setup %s.exe"), MAC("mac/en-US/Firefox %s.dmg"),
        LINUX("linux-x86_64/en-US/firefox-%s.tar.xz"), LINUX_ARM("linux-aarch64/en-US/firefox-%s.tar.xz");
        final String file;
        Os(String file) { this.file = file; }

        static Os current() {
            String name = System.getProperty("os.name").toLowerCase(Locale.ROOT);
            if (name.contains("win")) return WINDOWS;
            if (name.contains("mac")) return MAC;
            return System.getProperty("os.arch").equals("aarch64") ? LINUX_ARM : LINUX;
        }
    }

    interface Progress { void update(String step, float part); }

    private final Path directory;
    private final Os os = Os.current();
    private final HttpClient http = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    FirefoxInstall(Path directory) { this.directory = directory; }

    Path profile() { return directory.resolve("profile"); }

    /** The newest complete copy, or null. */
    String installed() {
        if (!Files.isDirectory(directory)) return null;
        try (var folders = Files.list(directory)) {
            return folders.map(path -> path.getFileName().toString()).filter(name -> name.startsWith("firefox-"))
                    .map(name -> name.substring(8)).filter(version -> VERSION.matcher(version).matches() && Files.isRegularFile(program(version)))
                    .max(FirefoxInstall::compare).orElse(null);
        } catch (IOException error) { return null; }
    }

    static int compare(String a, String b) {
        String[] left = a.replace("esr", "").split("\\."), right = b.replace("esr", "").split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            int result = Integer.compare(i < left.length ? Integer.parseInt(left[i]) : 0, i < right.length ? Integer.parseInt(right[i]) : 0);
            if (result != 0) return result;
        }
        return 0;
    }

    /** The newest release of this line. Without an answer from Mozilla, the tested one. */
    String newest() throws InterruptedException {
        try {
            var versions = JsonParser.parseString(text("https://product-details.mozilla.org/1.0/firefox_versions.json")).getAsJsonObject();
            for (String key : List.of("FIREFOX_ESR", "FIREFOX_ESR_NEXT")) {
                String version = versions.has(key) ? versions.get(key).getAsString() : "";
                if (version.startsWith(LINE) && VERSION.matcher(version).matches() && compare(version, TESTED) >= 0) return version;
            }
        } catch (IOException | RuntimeException ignored) { }
        return TESTED;
    }

    void install(String version, Progress progress) throws IOException, InterruptedException {
        Files.createDirectories(directory);
        Path download = directory.resolve("download.part"), unpacked = directory.resolve("unpacked");
        delete(unpacked);
        String name = os.file.formatted(version), release = RELEASES + version + "/";
        try {
            progress.update("Looking for Firefox", 0);
            String expected = text(release + "SHA256SUMS").lines().filter(line -> line.endsWith("  " + name))
                    .map(line -> line.substring(0, 64)).findFirst().orElseThrow(() -> new IOException("Mozilla lists no Firefox for this computer"));
            download(release + name.replace(" ", "%20"), download, expected, progress);
            progress.update("Unpacking Firefox", 0);
            unpack(download, unpacked, version, progress);
            Path target = folder(version);
            delete(target);
            Files.move(unpacked, target);
            if (!Files.isRegularFile(program(version))) throw new IOException("The download holds no Firefox");
        } finally {
            Files.deleteIfExists(download);
            delete(unpacked);
        }
    }

    private void download(String address, Path target, String expected, Progress progress) throws IOException, InterruptedException {
        var response = http.send(HttpRequest.newBuilder(URI.create(address)).build(), HttpResponse.BodyHandlers.ofInputStream());
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new IOException(impossible); }
        try (var input = response.body(); var output = Files.newOutputStream(target)) {
            if (response.statusCode() != 200) throw new IOException("Mozilla answered with " + response.statusCode());
            long size = response.headers().firstValueAsLong("Content-Length").orElse(0), done = 0;
            byte[] buffer = new byte[1 << 16];
            for (int length; (length = input.read(buffer)) > 0; ) {
                if (Thread.interrupted()) throw new InterruptedException();
                output.write(buffer, 0, length);
                digest.update(buffer, 0, length);
                done += length;
                progress.update("Downloading Firefox", size > 0 ? (float)done / size : 0);
            }
        }
        if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expected)) throw new IOException("The download is damaged. Try it again");
    }

    private void unpack(Path download, Path target, String version, Progress progress) throws IOException, InterruptedException {
        Files.createDirectories(target);
        switch (os) {
            case WINDOWS -> {
                long[] done = {0};
                SevenZip.unpack(download, target, "core/", length -> {
                    done[0] += length;
                    // About this much, the bar only has to move.
                    progress.update("Unpacking Firefox", Math.min(1, done[0] / 360e6f));
                });
            }
            case MAC -> {
                Path volume = Files.createTempDirectory("vibe-firefox");
                run("hdiutil", "attach", "-nobrowse", "-readonly", "-mountpoint", volume.toString(), download.toString());
                try { run("cp", "-R", volume.resolve("Firefox.app").toString(), target.toString()); }
                finally {
                    run("hdiutil", "detach", "-force", volume.toString());
                    Files.deleteIfExists(volume);
                }
            }
            default -> run("tar", "-xJf", download.toString(), "--strip-components=1", "-C", target.toString());
        }
    }

    private static void run(String... command) throws IOException, InterruptedException {
        var process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!process.waitFor(5, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            throw new IOException(command[0] + " did not finish");
        }
        if (process.exitValue() != 0) throw new IOException(command[0] + " failed with " + process.exitValue());
    }

    private Path folder(String version) { return directory.resolve("firefox-" + version); }

    Path program(String version) {
        return folder(version).resolve(switch (os) {
            case WINDOWS -> "firefox.exe";
            case MAC -> "Firefox.app/Contents/MacOS/firefox";
            default -> "firefox";
        });
    }

    /** Writes Vibe's part into Firefox. Done before every start, since an update of Vibe may bring a new one. */
    void prepare(String version) throws IOException {
        Path root = os == Os.MAC ? folder(version).resolve("Firefox.app/Contents/Resources") : folder(version);
        copy("vibe-prefs.js", root.resolve("defaults/pref/vibe-prefs.js"));
        copy("vibe.cfg", root.resolve("vibe.cfg"));
        for (String file : FILES) copy(file, root.resolve("vibe").resolve(file));
        Path policies = root.resolve("distribution/policies.json");
        Files.createDirectories(policies.getParent());
        Files.writeString(policies, policies().toString());
        Files.createDirectories(profile());
    }

    /** The player agreed to Firefox's terms before the download, so Firefox does not have to ask again. */
    private static JsonObject policies() {
        var ublock = new JsonObject();
        // Firefox installs and updates it from Mozilla's add-on page. The player may still switch it off.
        ublock.addProperty("installation_mode", "normal_installed");
        ublock.addProperty("install_url", "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi");
        var extensions = new JsonObject();
        extensions.add("uBlock0@raymondhill.net", ublock);
        var drm = new JsonObject();
        drm.addProperty("Enabled", true);
        var policies = new JsonObject();
        policies.add("ExtensionSettings", extensions);
        policies.add("EncryptedMediaExtensions", drm);
        for (String name : List.of("DisableAppUpdate", "DisableTelemetry", "DisableFirefoxStudies", "DisableDefaultBrowserAgent",
                "DisableProfileRefresh", "SkipTermsOfUse", "DontCheckDefaultBrowser", "NoDefaultBookmarks")) policies.addProperty(name, true);
        policies.addProperty("OverrideFirstRunPage", "");
        policies.addProperty("OverridePostUpdatePage", "");
        // For networks that check their traffic with a certificate of their own.
        String certificate = System.getProperty("vibe.browser.certificate");
        if (certificate != null) {
            var files = new JsonArray();
            files.add(certificate);
            var certificates = new JsonObject();
            certificates.add("Install", files);
            policies.add("Certificates", certificates);
        }
        var root = new JsonObject();
        root.add("policies", policies);
        return root;
    }

    private static void copy(String name, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        try (var input = FirefoxInstall.class.getResourceAsStream("firefox/" + name)) {
            if (input == null) throw new IOException("Missing " + name);
            Files.write(target, input.readAllBytes());
        }
    }

    /** Removes older copies. One that is still in use on Windows goes next time. */
    void clean(String keep) {
        try (var folders = Files.list(directory)) {
            for (Path path : folders.toList()) {
                String name = path.getFileName().toString();
                if (name.startsWith("firefox-") && VERSION.matcher(name.substring(8)).matches() && !name.equals("firefox-" + keep)) delete(path);
            }
        } catch (IOException ignored) { }
    }

    private static void delete(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (var files = Files.walk(path)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        }
    }

    private String text(String address) throws IOException, InterruptedException {
        var response = http.send(HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(30)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) throw new IOException("Mozilla answered with " + response.statusCode());
        return response.body();
    }
}
