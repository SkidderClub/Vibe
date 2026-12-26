package dev.vibe.fabric.extension;

import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import io.netty.channel.Channel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.Connection;

/** Startup registration API for Fabric 26.4 extensions. All registrations roll back on failure. */
public final class ExtensionContext {
    private final ExtensionManager owner;
    private final ExtensionDescriptor descriptor;
    private final Path source;
    private final List<Runnable> cleanup = new ArrayList<>();
    private final List<Runnable> shutdown = new ArrayList<>();
    private boolean closed;
    private boolean stopped;

    ExtensionContext(ExtensionManager owner, ExtensionDescriptor descriptor, Path source) {
        this.owner = owner;
        this.descriptor = descriptor;
        this.source = source;
    }

    public String getId() { return descriptor.id; }
    public ExtensionDescriptor getDescriptor() { return descriptor; }
    public Path getSource() { return source; }
    public Path getGameDirectory() { return owner.gameDirectory; }
    public Path getDataDirectory() { return owner.gameDirectory.resolve("vibe").resolve("extensions").resolve(getId()); }
    public Modules getModules() { return owner.modules; }

    public <T> T registerService(Class<T> type, T service) {
        checkOpen();
        if (type == null || service == null || !type.isInstance(service)) throw new IllegalArgumentException("Invalid service");
        if (owner.services.containsKey(type)) throw new IllegalArgumentException("Service already registered: " + type.getName());
        owner.services.put(type, service);
        cleanup.add(() -> owner.services.remove(type, service));
        return service;
    }

    public Module registerModule(Module module) {
        checkOpen();
        if (module == null || module.name() == null || module.name().isBlank()) {
            throw new IllegalArgumentException("Invalid module");
        }
        String key = module.key();
        for (Module existing : owner.modules.all) {
            if (existing.key().equalsIgnoreCase(key)) {
                throw new IllegalArgumentException("Module id already registered: " + module.name());
            }
        }
        owner.modules.registerDynamic(module);
        cleanup.add(() -> owner.modules.unregisterDynamic(module));
        return module;
    }

    public void onTickStart(Runnable callback) {
        checkOpen();
        if (callback == null) throw new IllegalArgumentException("Missing tick callback");
        var entry = new ExtensionManager.Guarded<>(getId(), callback);
        owner.tickStartCallbacks.add(entry);
        cleanup.add(() -> owner.tickStartCallbacks.remove(entry));
    }

    public void onTickEnd(Consumer<Minecraft> callback) {
        checkOpen();
        if (callback == null) throw new IllegalArgumentException("Missing tick callback");
        var entry = new ExtensionManager.Guarded<>(getId(), callback);
        owner.tickEndCallbacks.add(entry);
        cleanup.add(() -> owner.tickEndCallbacks.remove(entry));
    }

    public void onHudRender(Consumer<GuiGraphicsExtractor> callback) {
        checkOpen();
        if (callback == null) throw new IllegalArgumentException("Missing HUD render callback");
        var entry = new ExtensionManager.Guarded<>(getId(), callback);
        owner.hudCallbacks.add(entry);
        cleanup.add(() -> owner.hudCallbacks.remove(entry));
    }

    public void onWorldRender(Consumer<LevelSubmitContext> callback) {
        checkOpen();
        if (callback == null) throw new IllegalArgumentException("Missing world render callback");
        var entry = new ExtensionManager.Guarded<>(getId(), callback);
        owner.worldCallbacks.add(entry);
        cleanup.add(() -> owner.worldCallbacks.remove(entry));
    }

    /**
     * Called for every outgoing connection once its pipeline is built, on its network thread and before the first packet.
     * Server list pings are included. Keep the callback short.
     */
    public void onConnection(BiConsumer<Connection, Channel> callback) {
        checkOpen();
        if (callback == null) throw new IllegalArgumentException("Missing connection callback");
        var entry = new ExtensionManager.Guarded<>(getId(), callback);
        owner.connectionCallbacks.add(entry);
        cleanup.add(() -> owner.connectionCallbacks.remove(entry));
    }

    public void onShutdown(Runnable callback) {
        checkOpen();
        if (callback == null) throw new IllegalArgumentException("Missing shutdown callback");
        shutdown.add(callback);
    }

    private void checkOpen() { if (closed) throw new IllegalStateException("Extension is closed"); }
    void addCleanup(Runnable callback) { if (callback != null) cleanup.add(callback); }

    void close() {
        if (closed) return;
        closed = true;
        shutdown();
        for (int i = cleanup.size() - 1; i >= 0; i--) run(cleanup.get(i));
    }

    void shutdown() {
        if (stopped) return;
        stopped = true;
        for (int i = shutdown.size() - 1; i >= 0; i--) run(shutdown.get(i));
    }

    private void run(Runnable callback) {
        try { callback.run(); }
        catch (RuntimeException | LinkageError | AssertionError error) {
            owner.report(getId(), "Cleanup failed", error);
        }
    }
}
