package dev.vibe.fabric;

import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.ExtensionDescriptor;
import dev.vibe.fabric.extension.ExtensionManager;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.screen.HudLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class ExtensionManagerTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    public static final AtomicInteger TICKS = new AtomicInteger();
    public static final AtomicInteger SHUTDOWNS = new AtomicInteger();

    public static final class SampleExtension implements VibeExtension {
        @Override
        public void initialize(ExtensionContext context) {
            var opt = Modules.Option.number("Power", 5, 1, 10, 1);
            var mod = new Modules.Module("SampleExt", "Client", "Extension test module",
                    Modules.Option.toggle("Enabled", false), List.of(opt));
            context.registerModule(mod);
            context.registerService(String.class, "hello-extension");
            context.onTickStart(TICKS::incrementAndGet);
            context.onShutdown(SHUTDOWNS::incrementAndGet);
        }
    }

    public static final class FailingExtension implements VibeExtension {
        @Override
        public void initialize(ExtensionContext context) {
            var mod = new Modules.Module("RollbackExt", "Client", "Should roll back",
                    Modules.Option.toggle("Enabled", false), List.of());
            context.registerModule(mod);
            throw new IllegalStateException("boom");
        }
    }

    @Test
    public void loadsJarRegistersModuleServiceAndPersistsProfile() throws Exception {
        TICKS.set(0);
        SHUTDOWNS.set(0);
        Path gameDir = temp.newFolder("game").toPath();
        Path extDir = gameDir.resolve("vibe/extensions-jar");
        Files.createDirectories(extDir);
        writeExtensionJar(extDir.resolve("sample.jar"), """
                {
                  "apiVersion": 1,
                  "id": "sample_ext",
                  "name": "Sample Extension",
                  "version": "1.0.0",
                  "platform": "fabric-26.4",
                  "vibeVersion": "0.0.8",
                  "entrypoint": "dev.vibe.fabric.ExtensionManagerTest$SampleExtension"
                }
                """, SampleExtension.class);

        Modules modules = new Modules();
        ExtensionManager manager = new ExtensionManager(gameDir, modules, "0.0.8");
        manager.load();

        assertEquals(1, manager.getLoaded().size());
        assertEquals("sample_ext", manager.getLoaded().get(0).id);
        assertEquals("hello-extension", manager.getService(String.class));
        Modules.Module mod = modules.all.stream().filter(m -> m.matchesIdentity("SampleExt")).findFirst().orElse(null);
        assertNotNull(mod);

        manager.tickStart();
        assertEquals(1, TICKS.get());
        assertEquals("hello-extension", manager.queryService(String.class, value -> value, "vanilla"));
        assertEquals("vanilla", manager.queryService(String.class, value -> {
            throw new IllegalStateException("service fault");
        }, "vanilla"));
        assertNull(manager.getService(String.class));
        assertTrue(manager.getStatus().stream().anyMatch(status -> status.contains("Service disabled")));

        // Save JSON profile with extension module enabled, unload extension, verify session/profile preserves unknown module
        mod.enabled().set("On");
        mod.options().get(0).set("9");
        ClientSettings settings = new ClientSettings(gameDir.resolve("config/vibe"), new HudLayout());
        settings.saveProfile(modules, "with-ext");

        manager.close();
        assertEquals(1, SHUTDOWNS.get());
        assertNull(manager.getService(String.class));
        assertTrue(modules.all.stream().noneMatch(m -> m.matchesIdentity("SampleExt")));

        // Re-load extension in fresh Modules and restore profile
        Modules second = new Modules();
        ExtensionManager manager2 = new ExtensionManager(gameDir, second, "0.0.8");
        manager2.load();
        assertTrue(settings.loadProfile(second, "with-ext", false, true));
        Modules.Module restored = second.all.stream().filter(m -> m.matchesIdentity("SampleExt")).findFirst().orElseThrow();
        assertTrue(restored.active());
        assertEquals(9, restored.options().get(0).number());
        manager2.close();
    }

    @Test public void builtInCosmeticsAndExampleLoadBeforeConfiguration() throws Exception {
        var dir = temp.newFolder("bundled").toPath();
        var modules = new Modules();
        String key = "vibe.bundledExtensions";
        String prior = System.getProperty(key);
        System.setProperty(key, System.getProperty("vibe.exampleExtensionJar"));
        try (var manager = new ExtensionManager(dir, modules, System.getProperty("vibe.testVersion"))) {
            manager.loadBuiltin("cosmetica", "Cosmetica", new dev.vibe.extension.cosmetica.CosmeticaExtension());
            manager.load();
            assertEquals(List.of("cosmetica", "vibe_example"), manager.getLoaded().stream().map(e -> e.id).toList());
            assertNotNull(manager.getService(dev.vibe.fabric.extension.AvatarLayer.class));
            assertNotNull(manager.getService(dev.vibe.fabric.extension.FriendProfileProvider.class));
            assertTrue(modules.all.stream().map(Modules.Module::name).toList().containsAll(
                    List.of("Cosmetics", "Cosmetics Editor", "Test")));
        } finally {
            if (prior == null) System.clearProperty(key); else System.setProperty(key, prior);
        }
        assertTrue(modules.all.stream().noneMatch(m -> m.name().equals("Cosmetics")));
    }

    @Test
    public void loadsThePackagedMoveFixExampleFromDisk() throws Exception {
        Path gameDir = temp.newFolder("game-example").toPath();
        Path extensions = Files.createDirectories(gameDir.resolve("vibe/extensions-jar"));
        Files.copy(Path.of(System.getProperty("vibe.exampleExtensionJar")), extensions.resolve("example.jar"));
        Modules modules = new Modules();
        try (var manager = new ExtensionManager(gameDir, modules, "0.0.8")) {
            manager.load();
            assertEquals(List.of("vibe_example"), manager.getLoaded().stream().map(extension -> extension.id).toList());
            var example = modules.all.stream().filter(module -> module.name().equals("Test")).findFirst().orElseThrow();
            assertEquals("Movement", example.category());
            assertFalse(example.active());
            assertEquals(List.of("Yaw", "Pitch"), example.options().stream().map(Modules.Option::label).toList());
        }
        assertTrue(modules.all.stream().noneMatch(module -> module.name().equals("Test")));
    }

    @Test
    public void rollsBackFailedExtensionAndRejectsDuplicatesAndForgeOnly() throws Exception {
        Path gameDir = temp.newFolder("game-errors").toPath();
        Path extDir = gameDir.resolve("vibe/extensions-jar");
        Files.createDirectories(extDir);

        writeExtensionJar(extDir.resolve("a-fail.jar"), """
                {
                  "apiVersion": 1,
                  "id": "failing_ext",
                  "name": "Failing",
                  "version": "1.0.0",
                  "entrypoint": "dev.vibe.fabric.ExtensionManagerTest$FailingExtension"
                }
                """, FailingExtension.class);
        writeExtensionJar(extDir.resolve("b-forge.jar"), """
                {
                  "apiVersion": 1,
                  "id": "forge_only",
                  "name": "ForgeOnly",
                  "version": "1.0.0",
                  "platform": "forge-1.8.9",
                  "entrypoint": "dev.vibe.fabric.ExtensionManagerTest$SampleExtension"
                }
                """, SampleExtension.class);
        writeExtensionJar(extDir.resolve("c-dup1.jar"), """
                {
                  "apiVersion": 1,
                  "id": "dup_ext",
                  "name": "Dup 1",
                  "version": "1.0.0",
                  "entrypoint": "dev.vibe.fabric.ExtensionManagerTest$SampleExtension"
                }
                """, SampleExtension.class);
        writeExtensionJar(extDir.resolve("d-dup2.jar"), """
                {
                  "apiVersion": 1,
                  "id": "dup_ext",
                  "name": "Dup 2",
                  "version": "1.0.0",
                  "entrypoint": "dev.vibe.fabric.ExtensionManagerTest$SampleExtension"
                }
                """, SampleExtension.class);

        Modules modules = new Modules();
        ExtensionManager manager = new ExtensionManager(gameDir, modules, "0.0.8");
        manager.load();

        assertTrue(manager.getLoaded().isEmpty());
        assertTrue(modules.all.stream().noneMatch(m -> m.name().equals("RollbackExt")));
        assertTrue(manager.getStatus().stream().anyMatch(s -> s.contains("failing_ext")));
        assertTrue(manager.getStatus().stream().anyMatch(s -> s.contains("Duplicate")));
        assertTrue(manager.getStatus().stream().anyMatch(s -> s.contains("not Fabric 26.4")));
        manager.close();
    }

    private static void writeExtensionJar(Path jarPath, String descriptorJson, Class<?> entrypoint) throws IOException {
        String classEntry = entrypoint.getName().replace('.', '/') + ".class";
        byte[] classBytes;
        try (var in = entrypoint.getClassLoader().getResourceAsStream(classEntry)) {
            assertNotNull("Missing compiled class bytes for " + classEntry, in);
            classBytes = in.readAllBytes();
        }
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jarPath))) {
            out.putNextEntry(new JarEntry(ExtensionDescriptor.PATH));
            out.write(descriptorJson.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new JarEntry(classEntry));
            out.write(classBytes);
            out.closeEntry();
        }
    }
}
