package dev.vibe.fabric.extension;

import com.google.gson.JsonObject;
import dev.vibe.fabric.module.Modules;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudAddon;
import io.netty.channel.Channel;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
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
        for (var waiting : List.copyOf(owner.awaited)) if (waiting.type() == type) waiting.deliver(service);
        return service;
    }

    /** Runs once with the service of another extension, now or when that one loads. Extensions load in no fixed order. */
    public <T> void whenService(Class<T> type, Consumer<T> callback) {
        checkOpen();
        var waiting = new ExtensionManager.Awaited<>(getId(), type, callback);
        owner.awaited.add(waiting);
        cleanup.add(() -> owner.awaited.remove(waiting));
        T service = owner.getService(type);
        if (service != null) waiting.deliver(service);
    }

    public Module registerModule(Module module) { return registerModule(module, null); }

    /** Lists the module right after the one with this key, or last when that one is missing. */
    public Module registerModule(Module module, String afterKey) {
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
        owner.modules.registerDynamic(module, afterKey);
        cleanup.add(() -> owner.modules.unregisterDynamic(module));
        return module;
    }

    /**
     * Opens a screen from the module's row in the ClickGUI and from its key. The function receives the screen to return to, or null.
     * The module itself has no enabled option.
     */
    public void registerScreen(Module module, Function<Screen, Screen> screen) {
        checkOpen();
        if (module == null || screen == null || owner.screens.containsKey(module)) throw new IllegalArgumentException("Invalid module screen");
        owner.screens.put(module, screen);
        cleanup.add(() -> owner.screens.remove(module));
    }

    /** Adds settings to one of Vibe's modules, behind one of its own. Works for ClickGUI and modules of extensions. */
    public void registerOptions(Module module, Option after, List<Option> options) {
        checkOpen();
        module.options().addAll(module.options().indexOf(after) + 1, options);
        cleanup.add(() -> module.options().removeAll(options));
    }

    /** Offers another value in a list of Vibe. A saved value is kept while the extension that offers it is missing. */
    public void registerChoice(Option option, String choice, String after) {
        checkOpen();
        option.addChoice(choice, after);
        cleanup.add(() -> option.removeChoice(choice));
    }

    /** Shares the target of an aura with Vibe, and turns it off when KillAura starts. */
    public void registerAura(AuraProvider aura) {
        checkOpen();
        owner.modules.combat.auras.add(aura);
        cleanup.add(() -> owner.modules.combat.auras.remove(aura));
    }

    public void registerCommand(ChatCommand command) {
        checkOpen();
        if (owner.commands.stream().anyMatch(existing -> !java.util.Collections.disjoint(existing.target.names(), command.names())))
            throw new IllegalArgumentException("Command already registered: " + command.names());
        var entry = new ExtensionManager.Guarded<>(getId(), command);
        owner.commands.add(entry);
        cleanup.add(() -> owner.commands.remove(entry));
    }

    /**
     * Converts saved settings of a module from an older layout. Return the given object when there is nothing to convert.
     * @param oldLabels the old setting names, also looked up in .properties configs
     */
    public void registerMigration(Module module, UnaryOperator<JsonObject> migration, String... oldLabels) {
        checkOpen();
        var entry = new Modules.Migration(module, migration, List.of(oldLabels));
        owner.modules.migrations.add(entry);
        cleanup.add(() -> owner.modules.migrations.remove(entry));
    }

    /** Adds a ClickGUI theme. Its colors come from {@link dev.vibe.fabric.screen.Glass.Theme}. */
    public void registerClickTheme(String name, String after, Supplier<? extends ClickThemeDesign> design) {
        checkOpen();
        var theme = Glass.Theme.from(name);
        ClickThemeDesign.register(theme, design);
        cleanup.add(() -> ClickThemeDesign.unregister(theme));
        registerChoice(owner.modules.theme, name, after);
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

    /** Adds an element to Vibe's HUD and its editor. */
    public void registerHud(HudAddon addon) {
        checkOpen();
        if (addon == null) throw new IllegalArgumentException("Missing HUD element");
        owner.hudAddons.add(addon);
        cleanup.add(() -> owner.hudAddons.remove(addon));
    }

    /** Offers another way to open a web address in Minecraft's question before a link opens. */
    public void registerLinkOpener(String label, Consumer<URI> opener) {
        checkOpen();
        if (label == null || label.isBlank() || opener == null) throw new IllegalArgumentException("Invalid link opener");
        var entry = new ExtensionManager.LinkOpener(getId(), label, opener);
        owner.linkOpeners.add(entry);
        cleanup.add(() -> owner.linkOpeners.remove(entry));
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
