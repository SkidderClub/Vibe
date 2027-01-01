package dev.vibe.launcher.versions;

import dev.vibe.launcher.Check;
import dev.vibe.launcher.app.LauncherController;
import dev.vibe.launcher.core.AppPaths;
import dev.vibe.launcher.game.PublishedExtension;
import dev.vibe.launcher.core.AppLog;
import dev.vibe.launcher.core.ErrorCode;
import dev.vibe.launcher.core.LauncherException;
import dev.vibe.launcher.core.Settings;
import dev.vibe.launcher.game.LaunchMode;
import dev.vibe.launcher.install.ChangelogSection;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Release parsing, release notes, and the downloaded version store. */
public final class ReleaseTests {
    public static void run(Check check, Path temp) throws Exception {

        check.test("releases parse, drafts drop and assets get their checksum", () -> {
            String json = "[\n"
                    + " {\"tag_name\":\"v0.0.10\",\"name\":\"Vibe 0.0.10\",\"draft\":false,\"prerelease\":false,"
                    + "\"body\":\"## 0.0.10\\n\\n### Changes\\n- Fixed **crashes**\\n  on startup\\n- Added `GTA8`\","
                    + "\"published_at\":\"2026-10-01T10:00:00Z\",\"html_url\":\"https://github.com/VibeUpdate/VibeReleases/releases/tag/v0.0.10\","
                    + "\"assets\":[{\"name\":\"Vibe-1.8.9-0.0.10.jar\",\"browser_download_url\":\"https://github.com/x/0.0.10.jar\","
                    + "\"digest\":\"sha256:" + repeat("a", 64) + "\",\"size\":1234},"
                    + "{\"name\":\"Vibe-1.8.9-0.0.10.jar.sha256\",\"browser_download_url\":\"https://github.com/x/0.0.10.sha256\"}]},\n"
                    + " {\"tag_name\":\"v0.0.9\",\"name\":\"Draft\",\"draft\":true,\"assets\":[]},\n"
                    + " {\"tag_name\":\"v0.0.11-beta\",\"name\":\"Vibe 0.0.11 beta\",\"draft\":false,\"prerelease\":true,"
                    + "\"body\":\"\",\"published_at\":\"2026-10-20T10:00:00Z\",\"html_url\":\"https://github.com/x\","
                    + "\"assets\":[{\"name\":\"Vibe-1.8.9-0.0.11-beta.jar\",\"browser_download_url\":\"https://github.com/x/b.jar\",\"size\":99}]},\n"
                    + " {\"tag_name\":\"v0.0.8\",\"name\":\"Old\",\"draft\":false,\"prerelease\":false,\"body\":\"## 0.0.8\\n- Old\","
                    + "\"published_at\":\"2026-09-01T10:00:00Z\",\"html_url\":\"https://github.com/x\","
                    + "\"assets\":[{\"name\":\"Vibe-1.8.9-0.0.8.jar\",\"browser_download_url\":\"https://github.com/x/8.jar\"},"
                    + "{\"name\":\"Vibe-1.8.9-0.0.8.jar.sha256\",\"browser_download_url\":\"https://github.com/x/8.sha256\"}]}\n"
                    + "]";
            List<ReleaseCatalog.Release> releases = ReleaseCatalog.parse(json);
            Check.equal(3, releases.size());
            Check.equal("v0.0.11-beta", releases.get(0).tag);
            Check.isTrue(releases.get(0).prerelease, "pre-release flag");
            Check.equal("v0.0.10", releases.get(1).tag);
            Check.equal("0.0.10", releases.get(1).version());
            Check.equal(repeat("a", 64), releases.get(1).asset.sha256);
            Check.equal(1234L, releases.get(1).asset.size);
            Check.equal(null, releases.get(1).asset.sumUrl);
            Check.equal("https://github.com/x/8.sha256", releases.get(2).asset.sumUrl);
            Check.equal("", releases.get(2).asset.sha256);
            Check.isTrue(releases.get(1).published > releases.get(2).published, "newest first by date");
        });

        check.test("commit pre-releases sort after their base version and launcher releases are skipped", () -> {
            String json = "[\n"
                    + " {\"tag_name\":\"launcher-v2.2.0\",\"name\":\"Launcher 2.2.0\",\"prerelease\":false,\"published_at\":\"2026-10-26T10:00:00Z\","
                    + "\"assets\":[{\"name\":\"VibeLauncher.jar\",\"browser_download_url\":\"https://github.com/x/l.jar\"},"
                    + "{\"name\":\"VibeLauncher.jar.sha256\",\"browser_download_url\":\"https://github.com/x/l.sha256\"}]},\n"
                    + " {\"tag_name\":\"v0.0.6-dev.42\",\"prerelease\":true,\"published_at\":\"2026-10-25T10:00:00Z\","
                    + "\"assets\":[{\"name\":\"Vibe-1.8.9-0.0.6-dev.42.jar\",\"browser_download_url\":\"https://github.com/x/42.jar\","
                    + "\"digest\":\"sha256:" + repeat("b", 64) + "\"}]},\n"
                    + " {\"tag_name\":\"v0.0.6\",\"prerelease\":false,\"published_at\":\"2026-10-20T10:00:00Z\","
                    + "\"assets\":[{\"name\":\"Vibe-1.8.9-0.0.6.jar\",\"browser_download_url\":\"https://github.com/x/6.jar\","
                    + "\"digest\":\"sha256:" + repeat("c", 64) + "\"}]}\n"
                    + "]";
            List<ReleaseCatalog.Release> releases = ReleaseCatalog.parse(json);
            Check.equal(2, releases.size());
            Check.equal("0.0.6-dev.42", releases.get(0).version());
            Check.equal("Vibe-1.8.9-0.0.6-dev.42.jar", releases.get(0).asset.name);
            Check.isTrue(releases.get(0).prerelease, "commit builds are pre-releases");
            Check.equal("v0.0.6", releases.get(1).tag);
        });

        check.test("extensions are taken from the same release as the Fabric JAR", () -> {
            String json = "[{\"tag_name\":\"v1.0.0-dev.50\",\"prerelease\":true,\"assets\":["
                    + "{\"name\":\"Vibe-LocalGrim-Fabric-26.4-1.0.0-dev.50.jar\",\"browser_download_url\":\"https://github.com/x/grim.jar\","
                    + "\"digest\":\"sha256:" + repeat("d", 64) + "\",\"size\":9},"
                    + "{\"name\":\"Vibe-Gta-Fabric-26.4-1.0.0-dev.50.jar\",\"browser_download_url\":\"https://github.com/x/gta.jar\","
                    + "\"digest\":\"sha256:" + repeat("f", 64) + "\"},"
                    + "{\"name\":\"Vibe-Fabric-26.4-1.0.0-dev.50.jar\",\"browser_download_url\":\"https://github.com/x/vibe.jar\","
                    + "\"digest\":\"sha256:" + repeat("e", 64) + "\"}]},"
                    + "{\"tag_name\":\"v1.0.0\",\"assets\":[{\"name\":\"Vibe-Fabric-26.4-1.0.0.jar\",\"browser_download_url\":\"https://github.com/x/1.jar\"}]}]";
            List<ReleaseCatalog.Release> releases = ReleaseCatalog.parse(json);
            Check.equal("Vibe-Fabric-26.4-1.0.0-dev.50.jar", releases.get(0).fabricAsset.name);
            Check.equal(null, releases.get(0).asset);
            Check.equal(repeat("d", 64), releases.get(0).extensionAssets.get(PublishedExtension.LOCAL_GRIM).sha256);
            Check.equal(repeat("f", 64), releases.get(0).extensionAssets.get(PublishedExtension.GTA).sha256);
            Check.equal(null, releases.get(0).extensionAssets.get(PublishedExtension.COSMETIC));
            Check.isTrue(releases.get(1).extensionAssets.isEmpty(), "older releases have none");
        });

        check.test("extensions follow the installed Vibe version", () -> {
            Path root = Files.createDirectories(temp.resolve("localgrim"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally { System.clearProperty("vibe.launcher.home"); }
            AppLog log = new AppLog(root.resolve("logs"));
            VersionStore store = new VersionStore(paths, new Settings(paths.settingsFile(), log), log);
            Path folder = root.resolve("extensions-jar"), slot = folder.resolve(PublishedExtension.LOCAL_GRIM.managedJar());
            for (String tag : Arrays.asList("v1", "v2", "v3")) {
                Path directory = Files.createDirectories(store.directory(tag));
                try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(directory.resolve("Vibe-Fabric-26.4-" + tag + ".jar")))) {
                    zip.putNextEntry(new ZipEntry("fabric.mod.json"));
                    zip.write("{\"id\":\"vibe\"}".getBytes(StandardCharsets.UTF_8));
                }
                if (!tag.equals("v3")) Files.write(directory.resolve(PublishedExtension.LOCAL_GRIM.jarPrefix() + tag + ".jar"), tag.getBytes(StandardCharsets.UTF_8));
            }
            Check.isTrue(store.installExtension(PublishedExtension.LOCAL_GRIM, store.installed("v1", true), null, folder, dev.vibe.launcher.core.Progress.NONE), "cached build is reused offline");
            Check.equal("v1", new String(Files.readAllBytes(slot), StandardCharsets.UTF_8));
            Check.isTrue(store.installExtension(PublishedExtension.LOCAL_GRIM, store.installed("v2", true), null, folder, dev.vibe.launcher.core.Progress.NONE), "updated with Vibe");
            Check.equal("v2", new String(Files.readAllBytes(slot), StandardCharsets.UTF_8));
            Check.fails(IOException.class, () -> store.installExtension(PublishedExtension.LOCAL_GRIM, store.installed("v3", true), null, folder, dev.vibe.launcher.core.Progress.NONE));
            ReleaseCatalog.Release without = ReleaseCatalog.parse("[{\"tag_name\":\"v3\",\"assets\":[{\"name\":\"Vibe-Fabric-26.4-v3.jar\"}]}]").get(0);
            Check.isTrue(!store.installExtension(PublishedExtension.LOCAL_GRIM, store.installed("v3", true), without, folder, dev.vibe.launcher.core.Progress.NONE), "older versions have none");
            Check.equal(1, dev.vibe.launcher.core.FileUtil.children(folder).size());
        });

        check.test("an update downloads only the extensions that changed", () -> {
            Path root = Files.createDirectories(temp.resolve("unchanged-extensions"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally { System.clearProperty("vibe.launcher.home"); }
            AppLog log = new AppLog(root.resolve("logs"));
            VersionStore store = new VersionStore(paths, new Settings(paths.settingsFile(), log), log);
            Path folder = root.resolve("extensions-jar");
            PublishedExtension same = PublishedExtension.GTA, changed = PublishedExtension.COSMETIC;
            for (String tag : Arrays.asList("v1", "v2", "v3")) {
                Path directory = Files.createDirectories(store.directory(tag));
                try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(directory.resolve("Vibe-Fabric-26.4-" + tag + ".jar")))) {
                    zip.putNextEntry(new ZipEntry("fabric.mod.json"));
                    zip.write("{\"id\":\"vibe\"}".getBytes(StandardCharsets.UTF_8));
                }
            }
            byte[] old = "same build".getBytes(StandardCharsets.UTF_8);
            Files.write(store.directory("v1").resolve(same.jarPrefix() + "v1.jar"), old);
            Files.write(store.directory("v1").resolve(changed.jarPrefix() + "v1.jar"), old);
            for (PublishedExtension extension : Arrays.asList(same, changed))
                store.installExtension(extension, store.installed("v1", true), null, folder, dev.vibe.launcher.core.Progress.NONE);
            String hash = dev.vibe.launcher.core.Http.sha256(folder.resolve(same.managedJar()));

            // No server answers at these addresses, so only a reused file can succeed.
            ReleaseCatalog.Release second = extensionRelease("v2", same, hash, old.length, changed, repeat("a", 64));
            Path copy = store.directory("v2").resolve(same.jarPrefix() + "v2.jar");
            Check.isTrue(store.installExtension(same, store.installed("v2", true), second, folder, dev.vibe.launcher.core.Progress.NONE), "kept from the profile");
            Check.equal(hash, dev.vibe.launcher.core.Http.sha256(copy));
            Check.fails(IOException.class, () -> store.installExtension(changed, store.installed("v2", true), second, folder, dev.vibe.launcher.core.Progress.NONE));
            Check.isTrue(!Files.exists(store.directory("v2").resolve(changed.jarPrefix() + "v2.jar")), "another build is not taken for the new one");

            // Switched off, the extension is gone from the profile but still in the older version. A damaged copy is passed over.
            Files.delete(folder.resolve(same.managedJar()));
            Files.delete(copy);
            Files.write(copy, "damaged !!".getBytes(StandardCharsets.UTF_8));
            ReleaseCatalog.Release third = extensionRelease("v3", same, hash, old.length, changed, repeat("a", 64));
            Check.isTrue(store.installExtension(same, store.installed("v3", true), third, folder, dev.vibe.launcher.core.Progress.NONE), "taken from another version");
            Check.equal(hash, dev.vibe.launcher.core.Http.sha256(folder.resolve(same.managedJar())));

            // Removing the old version leaves the newer one intact.
            store.remove("v1", true);
            Check.equal(hash, dev.vibe.launcher.core.Http.sha256(store.directory("v3").resolve(same.jarPrefix() + "v3.jar")));
            Check.equal(2, dev.vibe.launcher.core.FileUtil.children(folder).size());
        });

        check.test("launches follow development builds until an older build is selected", () -> {
            Path root = Files.createDirectories(temp.resolve("version-selection"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally { System.clearProperty("vibe.launcher.home"); }
            AppLog log = new AppLog(root.resolve("logs"));
            Settings settings = new Settings(paths.settingsFile(), log);
            VersionStore store = new VersionStore(paths, settings, log);

            ReleaseCatalog.Release stable = localRelease(paths, "v0.0.7", false);
            ReleaseCatalog.Release development = localRelease(paths, "v0.0.7-dev.45", true);
            ReleaseCatalog.Release next = localRelease(paths, "v0.0.7-dev.46", true);

            Field catalog = LauncherController.class.getDeclaredField("releases");
            catalog.setAccessible(true);
            Method resolve = LauncherController.class.getDeclaredMethod("resolveVibeVersion");
            resolve.setAccessible(true);
            Method select = LauncherController.class.getDeclaredMethod("selectManualVersion", VersionStore.Installed.class);
            select.setAccessible(true);

            LauncherController controller = new LauncherController(paths, settings, log);
            try {
                controller.setMode(LaunchMode.VIBE);
                catalog.set(controller, Arrays.asList(development, stable));
                Check.equal(development.tag, ((VersionStore.Installed) resolve.invoke(controller)).tag);
                // An existing launcher has only the last active tag saved.
                settings.setSelectedVibeVersion(stable.tag);
                Check.equal(development.tag, ((VersionStore.Installed) resolve.invoke(controller)).tag);

                select.invoke(controller, store.installed(stable.tag));
                Check.equal(stable.tag, new Settings(paths.settingsFile(), log).pinnedVibeVersion());
                catalog.set(controller, Arrays.asList(next, development, stable));
                Check.equal(stable.tag, ((VersionStore.Installed) resolve.invoke(controller)).tag);

                select.invoke(controller, store.installed(next.tag));
                Check.equal("", new Settings(paths.settingsFile(), log).pinnedVibeVersion());
                catalog.set(controller, Collections.emptyList());
                Check.equal(next.tag, ((VersionStore.Installed) resolve.invoke(controller)).tag);
            } finally {
                controller.shutdown();
            }
        });

        check.test("release notes become sections", () -> {
            List<ChangelogSection> sections = ReleaseNotes.parse(
                    "## 0.0.6\n\n### Changes\n- Added **GTA8** in [docs](GTA8.md).\n  Continued here.\n- Second\n\n### Fixes\n* A crash\n");
            Check.equal(2, sections.size());
            Check.equal("Changes", sections.get(0).title);
            Check.equal("Added GTA8 in docs. Continued here.", sections.get(0).entries.get(0));
            Check.equal("Second", sections.get(0).entries.get(1));
            Check.equal("Fixes", sections.get(1).title);
            Check.equal("A crash", sections.get(1).entries.get(0));

            List<ChangelogSection> plain = ReleaseNotes.parse("- One\n- Two");
            Check.equal(1, plain.size());
            Check.equal("Changes", plain.get(0).title);
            Check.equal(2, plain.get(0).entries.size());
            Check.equal(0, ReleaseNotes.parse("   ").size());
        });

        check.test("the whole changelog is split into days and versions", () -> {
            List<Changelog.Entry> entries = Changelog.parse("# Vibe changelog\n\n## Unreleased\n\n### 27 December 2026\n\n#### New\n\n- A `page`\n  continued\n- Two\n"
                    + "\n#### Fixed\n- Three\n\n### 26 December 2026\n- Four\n\n## 1.0.0\n\n11 December 2026\n\n### Minecraft 26.4\n- Five\n"
                    + "\n## Vibe Legacy 1.8.9\n\n### 9 December 2026\n#### New\n- Six\n\n## v0.0.3\n- Seven");
            Check.equal(5, entries.size());
            Check.equal("27 December 2026", entries.get(0).title);
            Check.equal("", entries.get(0).detail);
            Check.equal(2, entries.get(0).groups.size());
            Check.equal("A page continued", entries.get(0).groups.get(0).entries.get(0));
            Check.equal("Fixed", entries.get(0).groups.get(1).title);
            Check.equal("", entries.get(1).groups.get(0).title);
            Check.equal("1.0.0", entries.get(2).title);
            Check.equal("11 December 2026", entries.get(2).detail);
            Check.equal("Vibe Legacy 1.8.9", entries.get(3).detail);
            Check.equal("Seven", entries.get(4).groups.get(0).entries.get(0));

            Path file = java.nio.file.Paths.get("launcher/build/classes/vibe-changelog.md");
            if (!Files.isRegularFile(file)) file = java.nio.file.Paths.get("build/classes/vibe-changelog.md");
            int bullets = 0, shown = 0;
            if (Files.isRegularFile(file)) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) if (line.startsWith("- ")) bullets++;
                for (Changelog.Entry entry : Changelog.bundled()) for (ChangelogSection group : entry.groups) shown += group.entries.size();
                Check.isTrue(bullets > 100, "the bundled changelog has its entries");
                Check.equal(bullets, shown);
            }
        });

        check.test("installed versions are read, linked and removed", () -> {
            Path root = Files.createDirectories(temp.resolve("store"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths = AppPaths.detect();
            System.clearProperty("vibe.launcher.home");
            AppLog log = new AppLog(root.resolve("logs"));
            Settings settings = new Settings(root.resolve("settings.properties"), log);
            VersionStore store = new VersionStore(paths, settings, log);

            Path folder = Files.createDirectories(paths.versions().resolve("v0.0.6"));
            writeJar(folder.resolve("Vibe-1.8.9-0.0.6.jar"));
            Properties meta = new Properties();
            meta.setProperty("tag", "v0.0.6");
            meta.setProperty("name", "Vibe 0.0.6");
            meta.setProperty("version", "0.0.6");
            meta.setProperty("asset", "Vibe-1.8.9-0.0.6.jar");
            meta.setProperty("published", "1790844000000");
            meta.setProperty("size", "1234");
            dev.vibe.launcher.core.FileUtil.writeProperties(folder.resolve("release.properties"), meta, "test");
            Files.write(folder.resolve("changelog.md"), "## 0.0.6\n- Fixed a crash\n".getBytes(StandardCharsets.UTF_8));

            List<VersionStore.Installed> installed = store.listInstalled();
            Check.equal(1, installed.size());
            Check.equal("0.0.6", installed.get(0).displayVersion());
            Check.equal("Vibe-1.8.9-0.0.6.jar", installed.get(0).jar.getFileName().toString());
            Check.equal("Fixed a crash", store.notes("v0.0.6").get(0).entries.get(0));

            Path mods = Files.createDirectories(paths.profile().resolve("mods"));
            Files.write(mods.resolve("Vibe-1.8.9-0.0.5.jar"), new byte[] { 1 });
            Files.write(mods.resolve("OptiFine.jar"), new byte[] { 2 });
            VersionStore.Installed selected = store.select("v0.0.6", mods);
            Check.equal("v0.0.6", settings.selectedVibeVersion());
            Check.isTrue(Files.isRegularFile(mods.resolve(selected.jar.getFileName())), "active JAR linked");
            Check.isTrue(!Files.exists(mods.resolve("Vibe-1.8.9-0.0.5.jar")), "old managed JAR removed");
            Check.isTrue(Files.exists(mods.resolve("OptiFine.jar")), "other mods survive");

            store.remove("v0.0.6");
            Check.equal(0, store.listInstalled().size());
            Check.equal("", settings.selectedVibeVersion());

            Files.write(Files.createDirectories(paths.versions().resolve("v0.0.7")).resolve("x.part"), new byte[] { 1 });
            store.cleanLeftovers();
            Check.isTrue(!Files.exists(paths.versions().resolve("v0.0.7").resolve("x.part")), "partial download removed");
        });

        check.test("a release without a checksum is not installed", () -> {
            Path root = Files.createDirectories(temp.resolve("unchecked"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths = AppPaths.detect();
            System.clearProperty("vibe.launcher.home");
            AppLog log = new AppLog(root.resolve("logs"));
            VersionStore store = new VersionStore(paths, new Settings(root.resolve("settings.properties"), log), log);
            List<ReleaseCatalog.Release> releases = ReleaseCatalog.parse("[{\"tag_name\":\"v0.0.9\",\"name\":\"\",\"body\":\"\","
                    + "\"published_at\":\"2026-10-01T10:00:00Z\",\"html_url\":\"https://github.com/x\","
                    + "\"assets\":[{\"name\":\"Vibe-1.8.9-0.0.9.jar\",\"browser_download_url\":\"https://github.com/x/9.jar\",\"size\":99}]}]");
            Check.equal(1, releases.size());
            try {
                store.install(releases.get(0), null);
                Check.isTrue(false, "an unverifiable JAR must be refused");
            } catch (LauncherException error) {
                Check.equal(ErrorCode.RELEASE_CHECKSUM, error.code);
            }
            Check.isTrue(!Files.exists(paths.versions().resolve("v0.0.9")), "nothing was downloaded");
        });

        check.test("a damaged file is not a Vibe JAR", () -> {
            Path html = temp.resolve("damaged.jar");
            Files.write(html, "<html>error</html>".getBytes(StandardCharsets.UTF_8));
            Check.isTrue(!VersionStore.isVibeJar(html), "HTML is refused");
            Check.isTrue(!VersionStore.isFabricVibeJar(html), "HTML is refused for Fabric");
            Path real = temp.resolve("real.jar");
            writeJar(real);
            Check.isTrue(VersionStore.isVibeJar(real), "a mod JAR is accepted");
            Path fabricJar = temp.resolve("Vibe-Fabric-26.4-0.0.8.jar");
            ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(fabricJar));
            try {
                zip.putNextEntry(new ZipEntry("fabric.mod.json"));
                zip.write("{\"id\":\"vibe\"}".getBytes(StandardCharsets.UTF_8));
            } finally {
                zip.close();
            }
            Check.isTrue(VersionStore.isFabricVibeJar(fabricJar), "Fabric 26.4 JAR is accepted");
        });

        check.test("dual Forge 1.8.9 and Fabric 26.4 release assets parse cleanly", () -> {
            String json = "[{\"tag_name\":\"v0.0.8\",\"name\":\"Vibe 0.0.8\",\"draft\":false,\"prerelease\":false,"
                    + "\"published_at\":\"2026-12-01T10:00:00Z\",\"html_url\":\"https://github.com/x\","
                    + "\"assets\":["
                    + "{\"name\":\"Vibe-1.8.9-0.0.8.jar\",\"browser_download_url\":\"https://github.com/x/189.jar\",\"digest\":\"sha256:" + repeat("a", 64) + "\"},"
                    + "{\"name\":\"Vibe-Fabric-26.4-0.0.8.jar\",\"browser_download_url\":\"https://github.com/x/264.jar\",\"digest\":\"sha256:" + repeat("b", 64) + "\"}"
                    + "]}]";
            List<ReleaseCatalog.Release> releases = ReleaseCatalog.parse(json);
            Check.equal(1, releases.size());
            Check.equal("Vibe-1.8.9-0.0.8.jar", releases.get(0).asset.name);
            Check.equal("Vibe-Fabric-26.4-0.0.8.jar", releases.get(0).fabricAsset.name);
            Check.equal(repeat("b", 64), releases.get(0).fabricAsset.sha256);
        });

        check.test("Fabric-only releases are offered independently of Legacy and can be pinned", () -> {
            Path root = Files.createDirectories(temp.resolve("fabric-version-selection"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally { System.clearProperty("vibe.launcher.home"); }
            AppLog log = new AppLog(root.resolve("logs"));
            Settings settings = new Settings(paths.settingsFile(), log);
            Check.equal(LaunchMode.VIBE_26_4, LaunchMode.parse(settings.launchMode()));
            VersionStore store = new VersionStore(paths, settings, log);
            ReleaseCatalog.Release legacy = localRelease(paths, "v0.0.8", false);
            ReleaseCatalog.Asset fabricAsset = new ReleaseCatalog.Asset("Vibe-Fabric-26.4-1.0.0.jar", "", "", null, 0);
            ReleaseCatalog.Release fabric = new ReleaseCatalog.Release("v1.0.0", "Vibe 1.0.0", "", "", 0, null, fabricAsset, false);
            ReleaseCatalog.Release oldFabric = new ReleaseCatalog.Release("v0.0.8", "Vibe 0.0.8", "", "", 0, legacy.asset, fabricAsset, false);
            writeFabricJar(Files.createDirectories(store.directory(fabric.tag)).resolve(fabricAsset.name), "vibe");
            writeFabricJar(store.directory(legacy.tag).resolve("Vibe-Fabric-26.4-0.0.8.jar"), "vibe");
            List<ReleaseCatalog.Release> releases = Arrays.asList(fabric, oldFabric);
            Check.equal(fabric, ReleaseCatalog.latest(releases, true));
            Check.equal(oldFabric, ReleaseCatalog.latest(releases, false));

            LauncherController controller = new LauncherController(paths, settings, log);
            try {
                Field catalog = LauncherController.class.getDeclaredField("releases");
                catalog.setAccessible(true);
                catalog.set(controller, releases);
                Method resolve = LauncherController.class.getDeclaredMethod("resolveVibeVersion", boolean.class);
                resolve.setAccessible(true);
                Check.equal(fabric.tag, ((VersionStore.Installed) resolve.invoke(controller, true)).tag);
                Method select = LauncherController.class.getDeclaredMethod("selectManualVersion", VersionStore.Installed.class);
                select.setAccessible(true);
                select.invoke(controller, store.installed(legacy.tag, true));
                Check.equal(legacy.tag, settings.pinnedVibeVersion(true));
                Check.equal("", settings.pinnedVibeVersion());
                Check.equal(legacy.tag, ((VersionStore.Installed) resolve.invoke(controller, true)).tag);
                store.remove(legacy.tag, true);
                Check.isTrue(store.installed(legacy.tag) != null, "removing the Fabric edition keeps the Legacy edition");
            } finally {
                controller.shutdown();
            }
        });

        check.test("Fabric activation preserves other mods and refuses a slot occupied by another mod", () -> {
            Path root = Files.createDirectories(temp.resolve("fabric-activation"));
            System.setProperty("vibe.launcher.home", root.toString());
            AppPaths paths;
            try { paths = AppPaths.detect(); }
            finally { System.clearProperty("vibe.launcher.home"); }
            AppLog log = new AppLog(root.resolve("logs"));
            VersionStore store = new VersionStore(paths, new Settings(paths.settingsFile(), log), log);
            Path mods = Files.createDirectories(store.modsDirectory264());
            Path other = mods.resolve("vibe-add-on.jar");
            Path similarlyNamed = mods.resolve("Vibe-Fabric-26.4-0.0.5.jar");
            Path obsolete = mods.resolve("vibe-0.0.7.jar");
            Path slot = mods.resolve("Vibe-Fabric-26.4-Launcher.jar");
            Path release = temp.resolve("fabric-release.jar");
            writeFabricJar(other, "extra");
            writeFabricJar(similarlyNamed, "extra");
            writeFabricJar(obsolete, "vibe");
            writeFabricJar(release, "vibe");
            writeFabricJar(slot, "extra");
            try {
                store.activateFabricJar(release, mods);
                throw new AssertionError("an unrelated mod occupies the destination");
            } catch (LauncherException error) {
                Check.equal(ErrorCode.MOD_NAME_TAKEN, error.code);
            }
            Check.isTrue(!VersionStore.isFabricVibeJar(slot), "the destination was kept");
            Check.isTrue(Files.isRegularFile(obsolete), "the old core was kept until a replacement is ready");
            Files.delete(slot);
            store.activateFabricJar(release, mods);
            store.activateFabricJar(slot, mods);
            Check.isTrue(VersionStore.isFabricVibeJar(slot), "the core is active");
            Check.isTrue(!Files.exists(obsolete), "the stale core is removed");
            Check.isTrue(Files.isRegularFile(other) && Files.isRegularFile(similarlyNamed), "unrelated mods survived");
        });
    }

    private static void writeFabricJar(Path file, String id) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\"}").getBytes(StandardCharsets.UTF_8));
        }
    }

    private static ReleaseCatalog.Release extensionRelease(String tag, PublishedExtension first, String firstHash, long firstSize,
            PublishedExtension second, String secondHash) throws IOException {
        return ReleaseCatalog.parse("[{\"tag_name\":\"" + tag + "\",\"assets\":["
                + "{\"name\":\"Vibe-Fabric-26.4-" + tag + ".jar\"},"
                + "{\"name\":\"" + first.jarPrefix() + tag + ".jar\",\"browser_download_url\":\"http://127.0.0.1:9/first.jar\","
                + "\"digest\":\"sha256:" + firstHash + "\",\"size\":" + firstSize + "},"
                + "{\"name\":\"" + second.jarPrefix() + tag + ".jar\",\"browser_download_url\":\"http://127.0.0.1:9/second.jar\","
                + "\"digest\":\"sha256:" + secondHash + "\",\"size\":" + firstSize + "}]}]").get(0);
    }

    private static ReleaseCatalog.Release localRelease(AppPaths paths, String tag, boolean prerelease) throws IOException {
        Path directory = Files.createDirectories(paths.versions().resolve(tag));
        writeJar(directory.resolve("Vibe-1.8.9-" + tag.substring(1) + ".jar"));
        ReleaseCatalog.Asset asset = new ReleaseCatalog.Asset("Vibe-1.8.9-" + tag.substring(1) + ".jar", "", "", null, 0);
        return new ReleaseCatalog.Release(tag, tag, "", "", 0, asset, prerelease);
    }

    private static void writeJar(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file));
        try {
            zip.putNextEntry(new ZipEntry("mcmod.info"));
            zip.write("[{\"modid\":\"vibe\"}]".getBytes(StandardCharsets.UTF_8));
        } finally {
            zip.close();
        }
    }

    private static String repeat(String value, int count) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < count; index++) builder.append(value);
        return builder.toString();
    }
}
