package dev.vibe.launcher.game;

import dev.vibe.launcher.Check;
import dev.vibe.launcher.core.ErrorCode;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Account vault, mod library and the Gradle session, the latter against a fake gradlew. */
public final class GameTests {
    private GameTests() { }

    public static void run(Check check, Path temp) {
        check.test("vault yields names and types, never tokens", () -> {
            Path directory = Files.createDirectories(temp.resolve("accounts"));
            String offline = UUID.nameUUIDFromBytes("OfflinePlayer:Alex".getBytes(StandardCharsets.UTF_8)).toString();
            byte[] key = writeVault(directory, "{\"version\":2,\"accounts\":[{\"name\":\"Notch\",\"uuid\":\"069a79f4-44e9-4726-a5be-fca90e38aaf5\","
                    + "\"refreshToken\":\"TOP-SECRET\",\"application\":\"IAS\"},{\"name\":\"Alex\",\"uuid\":\"" + offline
                    + "\",\"refreshToken\":\"\",\"application\":\"IAS\"},{\"name\":\"bad name!\",\"uuid\":\"x\",\"refreshToken\":\"\"}]}");
            Files.write(directory.resolve("auto-login.txt"), ("offline:" + offline).getBytes(StandardCharsets.UTF_8));
            List<AccountVault.Account> accounts = AccountVault.read(directory);
            Check.equal(2, accounts.size());
            Check.equal("Notch", accounts.get(0).name);
            Check.isTrue(accounts.get(0).microsoft && !accounts.get(0).autoLogin, "Microsoft account");
            Check.isTrue(!accounts.get(1).microsoft && accounts.get(1).autoLogin, "offline auto-login account");
            // A different key must fail without echoing vault content.
            key[0] ^= 1;
            Files.write(directory.resolve("accounts.key"), key);
            IOException error = Check.fails(IOException.class, () -> AccountVault.read(directory));
            Check.isTrue(!String.valueOf(error.getMessage()).contains("SECRET"), "no content in error");
        });

        check.test("missing vault means no accounts", () -> Check.equal(0, AccountVault.read(temp.resolve("nowhere")).size()));

        check.test("vault problems carry their error code", () -> {
            Path noKey = Files.createDirectories(temp.resolve("accounts-no-key"));
            Files.write(noKey.resolve("accounts.vault"), new byte[64]);
            Check.equal(ErrorCode.ACCOUNT_KEY, ErrorCode.of(Check.fails(IOException.class, () -> AccountVault.read(noKey))));
            Path broken = Files.createDirectories(temp.resolve("accounts-broken"));
            Files.write(broken.resolve("accounts.vault"), "VIBEAC01-not-encrypted-with-this-key".getBytes(StandardCharsets.US_ASCII));
            Files.write(broken.resolve("accounts.key"), new byte[16]);
            Check.equal(ErrorCode.ACCOUNT_VAULT, ErrorCode.of(Check.fails(IOException.class, () -> AccountVault.read(broken))));
        });

        check.test("mcmod.info in both formats", () -> {
            ModLibrary.ModInfo plain = new ModLibrary.ModInfo();
            ModLibrary.parseMcmodInfo("[{\"modid\":\"p\",\"name\":\"§aPatcher\",\"version\":\"${version}\",\"mcversion\":\"1.8.9\",\"authorList\":[\"Sk1er\",\"LLC\"]}]", plain);
            Check.equal("Patcher", plain.name);
            Check.equal("", plain.version);
            Check.equal("Sk1er, LLC", plain.authors);
            ModLibrary.ModInfo listed = new ModLibrary.ModInfo();
            ModLibrary.parseMcmodInfo("{\"modListVersion\":2,\"modList\":[{\"modid\":\"k\",\"name\":\"Keystrokes\",\"mcversion\":\"1.12.2\"}]}", listed);
            Check.equal("Keystrokes", listed.name);
            ModLibrary.ModInfo broken = new ModLibrary.ModInfo();
            ModLibrary.parseMcmodInfo("{not json", broken);
            Check.equal("", broken.name);
        });

        check.test("mods import, reject, disable and list", () -> {
            Path source = Files.createDirectories(temp.resolve("downloads"));
            File good = jar(source.resolve("Patcher.jar"), "mcmod.info", "[{\"modid\":\"patcher\",\"name\":\"Patcher\",\"mcversion\":\"1.8.9\"}]");
            File old = jar(source.resolve("Map.jar"), "mcmod.info", "[{\"modid\":\"map\",\"name\":\"Map\",\"mcversion\":\"1.12.2\"}]");
            File optifine = jar(source.resolve("OptiFine.jar"), "optifine/OptiFineTweaker.class", "x");
            File fabric = jar(source.resolve("Sodium.jar"), "fabric.mod.json", "{}");
            File vibe = jar(source.resolve("Vibe.jar"), "mcmod.info", "[{\"modid\":\"vibe\",\"name\":\"Vibe\"}]");
            File text = Files.write(source.resolve("readme.txt"), new byte[] { 1 }).toFile();
            File broken = Files.write(source.resolve("broken.jar"), new byte[] { 1, 2, 3 }).toFile();
            ModLibrary library = new ModLibrary(temp.resolve("mods"));
            ModLibrary.ImportResult result = library.importFiles(Arrays.asList(good, old, optifine, fabric, vibe, text, broken));
            Check.equal(Arrays.asList("Patcher", "Map"), result.added);
            Check.equal(5, result.rejected.size());
            Check.equal(Arrays.asList(ErrorCode.MOD_OPTIFINE, ErrorCode.MOD_FABRIC, ErrorCode.MOD_VIBE, ErrorCode.MOD_NOT_JAR, ErrorCode.MOD_INVALID), result.rejectedCodes);
            Check.isTrue(result.rejected.get(1).endsWith("(VL-806)"), "code in the message: " + result.rejected.get(1));
            Check.equal(1, library.importFiles(Collections.singletonList(good)).rejected.size());
            List<ModLibrary.Mod> mods = library.list();
            Check.equal(2, mods.size());
            ModLibrary.Mod map = mods.get(0);
            Check.equal("Map", map.name);
            Check.isTrue(map.wrongVersion(), "1.12.2 flagged");
            Check.isTrue(!mods.get(1).wrongVersion(), "1.8.9 accepted");
            library.setEnabled(map, false);
            Check.isTrue(Files.isRegularFile(temp.resolve("mods/Map.jar.disabled")), "renamed to .disabled");
            ModLibrary.Mod disabled = library.list().get(0);
            Check.isTrue(!disabled.enabled, "listed as disabled");
            library.setEnabled(disabled, true);
            Check.isTrue(Files.isRegularFile(temp.resolve("mods/Map.jar")), "enabled again");
            library.delete(library.list().get(0));
            Check.equal(1, library.list().size());
        });

        check.test("extensions import by descriptor, persist switches and reject duplicate IDs", () -> {
            Path source = Files.createDirectories(temp.resolve("extension-downloads"));
            ModLibrary library = new ModLibrary(temp.resolve("extension-profile/mods"));
            ExtensionLibrary extensions = new ExtensionLibrary(library, temp.resolve("extension-profile/vibe/extensions.properties"));
            Check.equal(2, extensions.list(library.list()).size());
            File custom = extensionJar(source.resolve("shared.jar"), "custom_extension", "Custom extension", 1, true);
            ModLibrary.ImportResult added = library.importFiles(Collections.singletonList(custom));
            Check.equal(1, added.extensionsAdded);
            ModLibrary.Mod installed = library.list().get(0);
            Check.isTrue(installed.extension && installed.enabled, "classified as an enabled extension");
            Check.equal("custom_extension", installed.extensionId);
            Check.equal("Custom extension", installed.name);
            Check.equal("0.0.6", installed.requiredVibeVersion);
            extensions.setEnabled(extensions.list(library.list()).get(2), false);
            Check.isTrue(Files.isRegularFile(library.folder().resolve("shared.jar.disabled")), "disabled JAR ignored by Forge and Vibe");
            ExtensionLibrary restarted = new ExtensionLibrary(new ModLibrary(library.folder()), temp.resolve("extension-profile/vibe/extensions.properties"));
            Check.isTrue(!restarted.list(library.list()).get(2).enabled, "disabled after restart");
            File duplicate = extensionJar(source.resolve("renamed.jar"), "custom_extension", "Other name", 1, true);
            Check.equal(Collections.singletonList(ErrorCode.MOD_DUPLICATE), library.importFiles(Collections.singletonList(duplicate)).rejectedCodes);
            restarted.setEnabled(restarted.list(library.list()).get(2), true);
            Check.isTrue(Files.isRegularFile(library.folder().resolve("shared.jar")), "re-enabled in place");
            Path versioned = Files.createDirectories(library.folder().resolve("1.8.9"));
            Files.move(library.folder().resolve("shared.jar"), versioned.resolve("shared.jar"));
            Check.equal(1, library.list().size());
            Check.equal(1, library.importFiles(Collections.singletonList(duplicate)).rejected.size());
            restarted.setEnabled(restarted.list(library.list()).get(2), false);
            Check.isTrue(Files.isRegularFile(versioned.resolve("shared.jar.disabled")), "nested mods folder supported");
            restarted.delete(restarted.list(library.list()).get(2));
            Check.equal(0, library.list().size());
            Check.equal(2, restarted.list(library.list()).size());
        });

        check.test("public extension choices persist before installation and removal stays disabled", () -> {
            ModLibrary library = new ModLibrary(temp.resolve("public-profile/mods"));
            Path choices = temp.resolve("public-profile/vibe/extensions.properties");
            ExtensionLibrary extensions = new ExtensionLibrary(library, choices);
            Check.isTrue(extensions.list(library.list()).get(0).enabled, "Cosmetica is enabled by default");
            Check.isTrue(!extensions.list(library.list()).get(1).enabled, "example remains opt-in");
            extensions.setEnabled(extensions.list(library.list()).get(0), false);
            Check.isTrue(!new ExtensionLibrary(library, choices).list(library.list()).get(0).enabled, "explicit opt-out overrides the default before installation");
            extensions.setEnabled(extensions.list(library.list()).get(0), true);
            Check.equal("true", dev.vibe.launcher.core.FileUtil.readProperties(choices).getProperty("cosmetica"));
            Check.isTrue(new ExtensionLibrary(library, choices).list(library.list()).get(0).enabled, "pending selection survives restart");
            Check.equal(0, library.list().size());
            File jar = extensionJar(temp.resolve("public-cosmetica.jar"), "cosmetica", "Cosmetica", 1, true);
            library.importFiles(Collections.singletonList(jar));
            extensions.setEnabled(extensions.list(library.list()).get(0), false);
            Check.isTrue(!extensions.list(library.list()).get(0).enabled, "installed disabled state wins");
            Files.delete(choices);
            Check.isTrue(!extensions.list(library.list()).get(0).enabled, "disabled JAR overrides the default without a saved choice");
            extensions.delete(extensions.list(library.list()).get(0));
            Check.equal(0, library.list().size());
            Check.equal("false", dev.vibe.launcher.core.FileUtil.readProperties(choices).getProperty("cosmetica"));
            Check.isTrue(!extensions.list(library.list()).get(0).enabled, "removed extension is not reinstalled");
            library.importFiles(Collections.singletonList(jar));
            extensions.imported(Collections.singletonList("cosmetica"));
            Check.isTrue(extensions.list(library.list()).get(0).enabled, "a fresh import clears the removed choice");
            extensions.setEnabled(extensions.list(library.list()).get(0), false, false);
            Check.isTrue(library.list().get(0).enabled, "running client's JAR was left open and in place");
            Check.isTrue(!new ExtensionLibrary(library, choices).list(library.list()).get(0).enabled, "deferred disable persists for the next launch");
        });

        check.test("the Fabric profile offers every published extension, LocalGrim off until it is chosen", () -> {
            ModLibrary library = new ModLibrary(temp.resolve("fabric-profile/vibe/extensions-jar"));
            Path choices = temp.resolve("fabric-profile/vibe/extensions.properties");
            ExtensionLibrary extensions = new ExtensionLibrary(library, choices, true);
            Check.equal(PublishedExtension.values().length, extensions.list(library.list()).size());
            Check.isTrue(extensions.find("gta").enabled && extensions.find("clickgui").enabled, "features moved out of Vibe stay switched on");
            Check.isTrue(!extensions.find("legacyaiaura").enabled, "the AI aura test extension starts switched off");
            ExtensionLibrary.Entry entry = extensions.find("localgrim");
            Check.isTrue(entry.bundled && !entry.enabled && entry.installed == null, "available but switched off");
            extensions.setEnabled(entry, true);
            Check.isTrue(new ExtensionLibrary(library, choices, true).find("localgrim").enabled, "the choice waits for the next launch");
            library.importFiles(Collections.singletonList(extensionJar(temp.resolve("grim.jar"), "localgrim", "LocalGrim", 1, true)));
            Check.equal(PublishedExtension.values().length, extensions.list(library.list()).size());
            extensions.setEnabled(extensions.find("localgrim"), false, false);
            Check.isTrue(library.list().get(0).enabled, "an open JAR stays in place");
            extensions.applyChoices();
            Check.isTrue(!library.list().get(0).enabled, "the next launch applies the choice");
        });

        check.test("included mods are switched by renaming or skipping them", () -> {
            Path mods = Files.createDirectories(temp.resolve("included/mods"));
            BundledMods bundled = new BundledMods(mods, temp.resolve("included/vibe/mods.properties"));
            ModLibrary library = new ModLibrary(mods, true);
            for (BundledMods.Mod mod : bundled.list()) {
                Check.isTrue(bundled.enabled(mod), mod.label + " starts switched on");
                if (!mod.nested()) jar(mods.resolve(mod.fileName), "fabric.mod.json", "{\"id\":\"" + mod.id + "\"}");
            }
            Check.equal(0, library.list().size());
            Check.isTrue(bundled.skippedIds(library.list()).isEmpty(), "nothing is skipped");

            bundled.setEnabled(BundledMods.Mod.SODIUM, false);
            Check.isTrue(!bundled.enabled(BundledMods.Mod.IRIS), "Iris cannot run without Sodium");
            Check.isTrue(bundled.enabled(BundledMods.Mod.LITHIUM), "other mods stay on");
            Path sodium = mods.resolve(BundledMods.Mod.SODIUM.fileName), off = mods.resolve(BundledMods.Mod.SODIUM.fileName + ".disabled");
            Check.isTrue(Files.exists(sodium), "a running game keeps its files");
            bundled.applyFiles();
            Check.isTrue(!Files.exists(sodium) && Files.exists(off), "Fabric no longer sees Sodium");
            Check.equal(0, library.list().size());
            Check.equal(new java.util.LinkedHashSet<String>(Arrays.asList("sodium-extra", "reeses-sodium-options")), bundled.skippedIds(library.list()));

            bundled.setEnabled(BundledMods.Mod.IRIS, true);
            Check.isTrue(bundled.enabled(BundledMods.Mod.SODIUM), "Iris brings Sodium back");
            bundled.applyFiles();
            Check.isTrue(Files.exists(sodium) && !Files.exists(off), "the same file is used again");

            bundled.setEnabled(BundledMods.Mod.LITHIUM, false);
            Check.isTrue(bundled.skippedIds(library.list()).contains("lithium"), "packed into Vibe, so its ID is skipped");
            jar(mods.resolve("own-lithium.jar"), "fabric.mod.json", "{\"id\":\"lithium\"}");
            Check.isTrue(!bundled.skippedIds(library.list()).contains("lithium"), "the player's own copy keeps loading");
            bundled.setAll(false);
            for (BundledMods.Mod mod : bundled.list()) Check.isTrue(!bundled.enabled(mod), mod.label + " is switched off");
            bundled.setAll(true);
            for (BundledMods.Mod mod : bundled.list()) Check.isTrue(bundled.enabled(mod), mod.label + " is switched on");
        });

        check.test("extension validation rejects incompatible and incomplete archives", () -> {
            ModLibrary library = new ModLibrary(temp.resolve("bad-extension-profile/mods"));
            File wrongApi = extensionJar(temp.resolve("api.jar"), "wrong_api", "Bad API", 2, true);
            File incomplete = extensionJar(temp.resolve("missing.jar"), "missing", "Missing entrypoint", 1, false);
            File malformed = jar(temp.resolve("descriptor.jar"), "META-INF/vibe-extension.json", "not-json");
            File wrongSuffix = extensionJar(temp.resolve("extension.zip"), "zipped", "ZIP extension", 1, true);
            ModLibrary.ImportResult result = library.importFiles(Arrays.asList(wrongApi, incomplete, malformed, wrongSuffix));
            Check.equal(0, result.added.size());
            Check.equal(Arrays.asList(ErrorCode.MOD_INVALID, ErrorCode.MOD_INVALID, ErrorCode.MOD_INVALID, ErrorCode.MOD_NOT_JAR), result.rejectedCodes);
            File custom = extensionJar(temp.resolve("custom.jar"), "custom", "My extension", 1, true);
            library.importFiles(Collections.singletonList(custom));
            ExtensionLibrary extensions = new ExtensionLibrary(library, temp.resolve("bad-extension-profile/choices.properties"));
            Check.equal("custom", extensions.list(library.list()).get(2).id);
        });

        check.test("session reports output, readiness and exit code", () -> {
            Recorder recorder = runGame(temp.resolve("game-ok"), 0, false);
            Check.equal(Integer.valueOf(0), recorder.code);
            Check.isTrue(recorder.reachedGame, "ready file seen");
            Check.isTrue(recorder.stages.contains(GameSession.Stage.STARTING), "starting stage: " + recorder.stages);
            Check.equal(GameSession.Stage.RUNNING, recorder.stages.get(recorder.stages.size() - 1));
            Check.isTrue(recorder.lines.contains("[12:00:00] [Client thread/INFO]: M\u00fcnchen \u2713"), "UTF-8 output: " + recorder.lines);
            Check.isTrue(recorder.lines.contains("2% (2/3)") && recorder.lines.contains("100% (3/3)"), "carriage returns split lines: " + recorder.lines);
            Check.isTrue(recorder.log != null && Files.isRegularFile(recorder.log), "game log written");
        });

        check.test("a crash in the game output is diagnosed", () -> {
            Recorder recorder = runGame(temp.resolve("game-crash"), 1, true);
            Check.equal(Integer.valueOf(1), recorder.code);
            Check.isTrue(recorder.session != null, "session exists");
            Check.equal(ErrorCode.NATIVES, recorder.session.analyzer().gameFailure("").code);
        });

        check.test("a missing Java runtime fails with its error code", () -> {
            GameSession.Request request = new GameSession.Request();
            request.logFile = temp.resolve("missing-java/game.log");
            request.readyFile = temp.resolve("missing-java/ready");
            request.sessionFile = temp.resolve("missing-java/session.properties");
            request.launch = new dev.vibe.launcher.minecraft.LaunchCommand.Launch(
                    Arrays.asList("definitely-not-a-java-runtime"), temp, Collections.<String, String>emptyMap());
            dev.vibe.launcher.core.LauncherException error = Check.fails(dev.vibe.launcher.core.LauncherException.class,
                    () -> GameSession.start(request, new Recorder()));
            Check.equal(ErrorCode.JAVA_START, error.code);
        });
    }

    private static final class Recorder implements GameSession.Listener {
        final List<String> lines = Collections.synchronizedList(new ArrayList<String>());
        final List<GameSession.Stage> stages = Collections.synchronizedList(new ArrayList<GameSession.Stage>());
        final CountDownLatch done = new CountDownLatch(1);
        volatile Integer code;
        volatile boolean reachedGame;
        volatile String failure;
        volatile GameSession session;
        volatile Path log;

        @Override public void output(List<String> added) { lines.addAll(added); }
        @Override public void stage(GameSession.Stage stage) { stages.add(stage); }
        @Override public void exited(Integer exitCode, boolean reached, String summary) {
            code = exitCode;
            reachedGame = reached;
            failure = summary;
            done.countDown();
        }
    }

    private static Recorder runGame(Path work, int exitCode, boolean crash) throws Exception {
        String executable = Paths.get(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java").toString();
        Path log = work.resolve("game.log");
        Path ready = work.resolve("ready");
        GameSession.Request request = new GameSession.Request();
        request.logFile = log;
        request.readyFile = ready;
        request.sessionFile = work.resolve("session.properties");
        request.launch = new dev.vibe.launcher.minecraft.LaunchCommand.Launch(
                Arrays.asList(executable, "-Xms16m", "-Xmx96m", "-XX:+UseSerialGC", "-Dfile.encoding=UTF-8", "-cp", testClasspath(), FakeGame.class.getName(),
                        "--ready", ready.toString(), "--exit", Integer.toString(exitCode), crash ? "--crash" : "--ok"),
                work, Collections.<String, String>emptyMap());
        Recorder recorder = new Recorder();
        recorder.log = log;
        recorder.session = GameSession.start(request, recorder);
        if (!recorder.done.await(30, TimeUnit.SECONDS)) throw new AssertionError("session did not finish");
        Check.isTrue(!Files.exists(request.sessionFile), "session marker removed");
        return recorder;
    }

    /** The compiled test classes, so FakeGame can run in a separate JVM. */
    private static String testClasspath() {
        try {
            return Paths.get(GameTests.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static boolean isWindows() { return System.getProperty("os.name", "").toLowerCase().contains("win"); }

    private static File jar(Path file, String entry, String content) throws IOException {
        ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(file));
        output.putNextEntry(new ZipEntry(entry));
        output.write(content.getBytes(StandardCharsets.UTF_8));
        output.close();
        return file.toFile();
    }

    private static File extensionJar(Path file, String id, String name, int api, boolean entrypoint) throws IOException {
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(file))) {
            output.putNextEntry(new ZipEntry("META-INF/vibe-extension.json"));
            output.write(("{\"apiVersion\":" + api + ",\"id\":\"" + id + "\",\"name\":\"" + name
                    + "\",\"version\":\"1.0\",\"vibeVersion\":\"0.0.6\",\"entrypoint\":\"sample.Extension\"}").getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
            if (entrypoint) {
                output.putNextEntry(new ZipEntry("sample/Extension.class"));
                output.write(new byte[] { 1 });
                output.closeEntry();
            }
        }
        return file.toFile();
    }

    /** Encrypts like Vibe's AccountStore and returns the key. */
    private static byte[] writeVault(Path directory, String json) throws Exception {
        byte[] magic = "VIBEAC01".getBytes(StandardCharsets.US_ASCII), key = new byte[16], iv = new byte[12];
        new SecureRandom().nextBytes(key);
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(magic);
        byte[] encrypted = cipher.doFinal(json.getBytes(StandardCharsets.UTF_8));
        Files.write(directory.resolve("accounts.vault"), ByteBuffer.allocate(magic.length + iv.length + encrypted.length).put(magic).put(iv).put(encrypted).array());
        Files.write(directory.resolve("accounts.key"), key);
        return key;
    }
}
