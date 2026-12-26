package dev.vibe.localgrim;

import dev.vibe.fabric.command.FabricCommands;
import dev.vibe.fabric.extension.ExtensionContext;
import dev.vibe.fabric.extension.VibeExtension;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs Grim Anticheat inside the client, as if every joined server had it installed, and prints what it flags. */
public final class LocalGrimExtension implements VibeExtension {
    private static final Logger LOG = LoggerFactory.getLogger("LocalGrim");
    private final List<ConnectionTap> taps = new CopyOnWriteArrayList<>();
    private Module module;
    private Option output;
    private Option experimental;
    private boolean reported;

    @Override public void initialize(ExtensionContext context) {
        output = Option.choice("Output", "Every flag", "Every flag", "Alerts");
        experimental = Option.toggle("Experimental checks", false);
        module = context.registerModule(new Module("LocalGrim", "Client",
                "Checks your packets with Grim Anticheat on any server and prints its flags in chat",
                Option.toggle("Enabled", false), List.of(output, experimental)));

        // Loading Grim takes a moment, so it does not hold up the game's start.
        var engine = CompletableFuture.supplyAsync(() -> start(context.getSource(), context.getDataDirectory()),
                task -> Thread.ofPlatform().daemon().name("LocalGrim start").start(task));
        // Grim has to see a connection from its first packet, so it follows along even while the module is off.
        context.onConnection((connection, channel) -> {
            var tap = new ConnectionTap(channel, pings -> engine.join().open(connection, channel,
                    ViaFabricProtocols.targetProtocol(connection), pings));
            tap.install();
            taps.removeIf(old -> !old.open());
            taps.add(tap);
        });
        context.onTickEnd(client -> {
            if (!engine.isDone()) return;
            if (engine.isCompletedExceptionally()) {
                if (module.active() && !reported && client.player != null) {
                    reported = true;
                    FabricCommands.say("LocalGrim could not start. The game log has the reason.");
                }
                return;
            }
            engine.join().settings(output.value().equals("Every flag"), experimental.on());
            for (ConnectionTap tap : taps) {
                var session = tap.session();
                if (session != null) session.tick(client);
            }
        });
        context.onShutdown(() -> {
            if (engine.isDone() && !engine.isCompletedExceptionally()) engine.join().stop();
        });
    }

    private GrimEngine start(Path jar, Path data) {
        try {
            var loader = new EngineLoader(jar.toUri().toURL(), LocalGrimExtension.class.getClassLoader());
            Thread.currentThread().setContextClassLoader(loader);
            return (GrimEngine) Class.forName("dev.vibe.localgrim.engine.LocalGrimEngine", true, loader)
                    .getConstructor(Path.class, GrimEngine.Output.class).newInstance(data, new Chat());
        } catch (Exception | LinkageError error) {
            LOG.error("Could not start Grim", error);
            throw new IllegalStateException(error);
        }
    }

    private final class Chat implements GrimEngine.Output {
        @Override public void alert(Component message) {
            var client = Minecraft.getInstance();
            client.execute(() -> {
                if (module.active() && client.gui != null && client.gui.hud != null)
                    client.gui.hud.getChat().addClientSystemMessage(message);
            });
        }

        @Override public void note(String message) {
            Minecraft.getInstance().execute(() -> { if (module.active()) FabricCommands.say(message); });
        }
    }
}
