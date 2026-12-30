package dev.vibe.fabric.extension;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import io.netty.channel.Channel;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.jar.JarFile;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.Connection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Discovers optional extension JARs from <gameDir>/vibe/extensions-jar once at startup, before config restoration. */
public final class ExtensionManager implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger("Vibe extensions");

    final Path gameDirectory;
    final Modules modules;
    final String vibeVersion;
    final List<Guarded<Runnable>> tickStartCallbacks = new CopyOnWriteArrayList<>();
    final List<Guarded<Consumer<Minecraft>>> tickEndCallbacks = new CopyOnWriteArrayList<>();
    final List<Guarded<Consumer<GuiGraphicsExtractor>>> hudCallbacks = new CopyOnWriteArrayList<>();
    final List<Guarded<Consumer<LevelSubmitContext>>> worldCallbacks = new CopyOnWriteArrayList<>();
    final List<Guarded<BiConsumer<Connection, Channel>>> connectionCallbacks = new CopyOnWriteArrayList<>();
    final List<Guarded<ChatCommand>> commands = new CopyOnWriteArrayList<>();
    /** By identity: a module is a record, and its hash changes when an extension adds options. */
    final Map<Module, Function<Screen, Screen>> screens = new java.util.IdentityHashMap<>();
    final Map<Class<?>, Object> services = new HashMap<>();
    final List<Awaited<?>> awaited = new ArrayList<>();

    record Awaited<T>(String owner, Class<T> type, java.util.function.Consumer<T> callback) {
        void deliver(Object service) { callback.accept(type.cast(service)); }
    }

    final List<dev.vibe.fabric.screen.HudAddon> hudAddons = new CopyOnWriteArrayList<>();
    final List<LinkOpener> linkOpeners = new CopyOnWriteArrayList<>();

    public record LinkOpener(String owner, String label, java.util.function.Consumer<java.net.URI> opener) { }

    public List<dev.vibe.fabric.screen.HudAddon> hudAddons() { return hudAddons; }
    public List<LinkOpener> linkOpeners() { return linkOpeners; }

    public void openLink(LinkOpener entry, java.net.URI link) {
        try { entry.opener.accept(link); }
        catch (RuntimeException | LinkageError error) { report(entry.owner, "Could not open a link", error); }
    }

    private final List<ExtensionContext> contexts = new ArrayList<>();
    private final List<String> status = new ArrayList<>();
    private final List<ExtensionDescriptor> loaded = new ArrayList<>();
    private final Set<String> reported = new HashSet<>();
    private final List<Path> assetJars = new CopyOnWriteArrayList<>();
    private boolean discovered;

    public ExtensionManager(Path gameDirectory, Modules modules, String vibeVersion) {
        this.gameDirectory = gameDirectory;
        this.modules = modules;
        this.vibeVersion = vibeVersion;
    }

    public Path extensionsDirectory() {
        return gameDirectory.resolve("vibe").resolve("extensions-jar");
    }

    public void load() {
        if (discovered) return;
        discovered = true;
        Path dir = extensionsDirectory();
        List<Path> jars = new ArrayList<>();
        // Gradle supplies the example artifact directly. Leave user-installed files alone.
        for (String file : System.getProperty("vibe.bundledExtensions", "").split(java.io.File.pathSeparator))
            if (!file.isBlank()) jars.add(Path.of(file));
        int bundled = jars.size();
        if (Files.isDirectory(dir)) try (var stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(p -> p.toAbsolutePath().toString(), String.CASE_INSENSITIVE_ORDER))
                    .forEach(jars::add);
        } catch (IOException error) {
            report("extensions-jar", "Cannot scan extension directory", error);
        }

        Map<Path, ExtensionDescriptor> candidates = new LinkedHashMap<>();
        Map<String, Integer> ids = new HashMap<>();
        Map<String, Integer> entrypoints = new HashMap<>();
        for (Path jar : jars) {
            try (JarFile archive = new JarFile(jar.toFile())) {
                ExtensionDescriptor descriptor = ExtensionDescriptor.read(archive, vibeVersion);
                if (descriptor == null || loaded.stream().anyMatch(existing -> existing.id.equals(descriptor.id))) continue;
                if (bundled != 0 && !jars.subList(0, bundled).contains(jar)
                        && jars.subList(0, bundled).stream().map(candidates::get).filter(java.util.Objects::nonNull)
                        .anyMatch(b -> b.id.equals(descriptor.id))) continue;
                candidates.put(jar, descriptor);
                ids.merge(descriptor.id, 1, Integer::sum);
                entrypoints.merge(descriptor.entrypoint, 1, Integer::sum);
            } catch (Exception error) {
                report(jar.getFileName().toString(), "Cannot read extension", error);
            }
        }

        for (var entry : candidates.entrySet()) {
            Path jar = entry.getKey();
            ExtensionDescriptor descriptor = entry.getValue();
            if (ids.getOrDefault(descriptor.id, 0) > 1 || entrypoints.getOrDefault(descriptor.entrypoint, 0) > 1) {
                report(jar.getFileName().toString(), "Duplicate extension id or entrypoint: " + descriptor.id, null);
                continue;
            }
            ExtensionContext context = new ExtensionContext(this, descriptor, jar);
            URLClassLoader loader = null;
            try {
                loader = new URLClassLoader(new URL[] { jar.toUri().toURL() }, ExtensionManager.class.getClassLoader());
                URLClassLoader toClose = loader;
                context.addCleanup(() -> {
                    try { toClose.close(); } catch (IOException ignored) { }
                });
                Class<?> type = Class.forName(descriptor.entrypoint, false, loader);
                if (!VibeExtension.class.isAssignableFrom(type)) {
                    throw new IllegalArgumentException("Entrypoint must implement dev.vibe.fabric.extension.VibeExtension");
                }
                VibeExtension extension = (VibeExtension) type.getConstructor().newInstance();
                extension.initialize(context);
                contexts.add(context);
                loaded.add(descriptor);
                if (descriptor.assets) assetJars.add(jar);
                String message = descriptor.name + " " + descriptor.version + " loaded";
                status.add(message);
                LOG.info(message);
            } catch (Exception | LinkageError | AssertionError error) {
                context.close();
                if (loader != null) {
                    try { loader.close(); } catch (IOException ignored) { }
                }
                report(descriptor.id, "Initialization failed", error);
            }
        }
    }

    public List<ExtensionDescriptor> getLoaded() { return Collections.unmodifiableList(loaded); }
    public List<String> getStatus() { return Collections.unmodifiableList(status); }
    /** Files of running extensions whose assets belong to the game's resources. */
    public List<Path> getAssetJars() { return Collections.unmodifiableList(assetJars); }

    public boolean hasScreen(Module module) { return screens.containsKey(module); }
    public Set<Module> screenModules() { return Collections.unmodifiableSet(screens.keySet()); }

    /** The screen an extension opens for this module, or null. */
    public Screen openScreen(Module module, Screen parent) {
        var factory = screens.get(module);
        if (factory == null) return null;
        try { return factory.apply(parent); }
        catch (RuntimeException | LinkageError | AssertionError error) {
            report(module.legacyName(), "Screen could not open", error);
            return null;
        }
    }

    public List<ChatCommand> getCommands() { return commands.stream().filter(entry -> !entry.failed).map(entry -> entry.target).toList(); }

    /** Runs a command of an extension. Returns false when none has this name. */
    public boolean runCommand(String[] parts, String message) {
        for (var entry : commands) {
            if (entry.failed || !entry.target.names().contains(parts[0].toLowerCase(Locale.ROOT))) continue;
            try { entry.target.run(parts, message); }
            catch (RuntimeException | LinkageError | AssertionError error) {
                entry.failed = true;
                report(entry.id, "Command disabled after an error", error);
            }
            return true;
        }
        return false;
    }

    public <T> T getService(Class<T> type) { return type.cast(services.get(type)); }

    public <T, R> R queryService(Class<T> type, Function<T, R> action, R fallback) {
        T service = getService(type);
        if (service == null) return fallback;
        try {
            R result = action.apply(service);
            return result == null ? fallback : result;
        } catch (RuntimeException | LinkageError | AssertionError error) {
            services.remove(type, service);
            report(type.getSimpleName(), "Service disabled after an error", error);
            return fallback;
        }
    }

    public void tickStart() {
        for (Guarded<Runnable> cb : tickStartCallbacks) {
            if (cb.failed) continue;
            try { cb.target.run(); }
            catch (RuntimeException | LinkageError | AssertionError error) {
                cb.failed = true;
                report(cb.id, "Tick callback disabled after an error", error);
            }
        }
    }

    public void tickEnd(Minecraft client) {
        for (Guarded<Consumer<Minecraft>> cb : tickEndCallbacks) {
            if (cb.failed) continue;
            try { cb.target.accept(client); }
            catch (RuntimeException | LinkageError | AssertionError error) {
                cb.failed = true;
                report(cb.id, "Tick callback disabled after an error", error);
            }
        }
    }

    public void connectionOpened(Connection connection, Channel channel) {
        for (Guarded<BiConsumer<Connection, Channel>> cb : connectionCallbacks) {
            if (cb.failed) continue;
            try { cb.target.accept(connection, channel); }
            catch (RuntimeException | LinkageError | AssertionError error) {
                cb.failed = true;
                report(cb.id, "Connection callback disabled after an error", error);
            }
        }
    }

    public void renderHud(GuiGraphicsExtractor graphics) {
        for (Guarded<Consumer<GuiGraphicsExtractor>> cb : hudCallbacks) {
            if (cb.failed) continue;
            try { cb.target.accept(graphics); }
            catch (RuntimeException | LinkageError | AssertionError error) {
                cb.failed = true;
                report(cb.id, "HUD callback disabled after an error", error);
            }
        }
    }

    public void renderWorld(LevelSubmitContext context) {
        for (Guarded<Consumer<LevelSubmitContext>> cb : worldCallbacks) {
            if (cb.failed) continue;
            try { cb.target.accept(context); }
            catch (RuntimeException | LinkageError | AssertionError error) {
                cb.failed = true;
                report(cb.id, "World render callback disabled after an error", error);
            }
        }
    }

    public void shutdown() {
        for (ExtensionContext context : contexts) context.shutdown();
    }

    @Override
    public void close() {
        for (int i = contexts.size() - 1; i >= 0; i--) contexts.get(i).close();
        contexts.clear();
        loaded.clear();
    }

    void report(String id, String message, Throwable error) {
        String detail = id + ": " + message + (error == null ? "" : " (" + error + ")");
        if (reported.add(detail)) {
            status.add(detail);
            if (error == null) LOG.error(detail);
            else LOG.error(detail, error);
        }
    }

    static final class Guarded<T> {
        final String id;
        final T target;
        boolean failed;

        Guarded(String id, T target) {
            this.id = id;
            this.target = target;
        }
    }
}
