package dev.vibe.fabric.module;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.rotation.GrimMoveFixSmoke;
import dev.vibe.fabric.screen.ViaFabricProtocols;
import dev.vibe.fabric.screen.VibeHome;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.world.phys.Vec3;

/** Plays on a server without Grim and checks that LocalGrim flags cheats and nothing else. */
public final class LocalGrimSmoke {
    private final ClientGameTestContext context;
    private final Consumer<String> server;
    private final boolean legacy = Boolean.getBoolean("vibe.localGrimLegacy");
    private final Module module;
    private final AtomicInteger pongs = new AtomicInteger();

    private LocalGrimSmoke(ClientGameTestContext context, Consumer<String> server) {
        this.context = context;
        this.server = server;
        module = VibeFabric.MODULES.all.stream().filter(m -> m.name().equals("LocalGrim")).findFirst()
                .orElseThrow(() -> new AssertionError("LocalGrim is not loaded: " + VibeFabric.EXTENSIONS.getStatus()));
    }

    /** Uses a singleplayer world, or a loopback server whose folder is given and which is already running. */
    public static void verify(ClientGameTestContext context) {
        String folder = System.getProperty("vibe.localGrimServer", "");
        if (folder.isEmpty()) {
            try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
                session.getConnection().waitForChunksRender();
                var smoke = new LocalGrimSmoke(context, session.getServer()::runCommand);
                smoke.countPongs(session.getServer());
                smoke.run("singleplayer");
            }
            return;
        }
        var properties = new Properties();
        try (var input = Files.newInputStream(Path.of(folder, "server.properties"))) { properties.load(input); }
        catch (IOException error) { throw new UncheckedIOException(error); }
        if (!"127.0.0.1".equals(properties.getProperty("server-ip"))) throw new AssertionError("The test server must bind to loopback");
        var smoke = new LocalGrimSmoke(context, text -> GrimMoveFixSmoke.rcon(Integer.parseInt(properties.getProperty("rcon.port")),
                properties.getProperty("rcon.password"), text));
        for (int join = 0; join < (smoke.legacy ? 1 : 2); join++) {
            context.runOnClient(c -> {
                var data = new ServerData("LocalGrim", "127.0.0.1:" + properties.getProperty("server-port"), ServerData.Type.OTHER);
                if (smoke.legacy && !ViaFabricProtocols.configureMiniblox(data)) throw new AssertionError("Could not select protocol 47");
                ConnectScreen.startConnecting(new VibeHome(), c, ServerAddress.parseString(data.ip), data, false, null);
            });
            context.waitFor(c -> c.level != null && c.player != null && c.gui.screen() == null, 1200);
            context.waitTicks(60);
            smoke.run(Path.of(folder).getFileName() + "-" + join);
            context.runOnClient(c -> c.disconnect(new VibeHome(), false));
            context.waitTicks(20);
        }
    }

    private void command(String text) { server.accept(text); }

    private void countPongs(TestServerContext server) {
        server.runOnServer(s -> {
            try {
                var field = Connection.class.getDeclaredField("channel");
                field.setAccessible(true);
                for (Connection connection : s.getConnection().getConnections())
                    ((Channel) field.get(connection)).pipeline().addBefore("packet_handler", "pong_counter", new ChannelInboundHandlerAdapter() {
                        @Override public void channelRead(ChannelHandlerContext ctx, Object message) {
                            if (message instanceof ServerboundPongPacket) pongs.incrementAndGet();
                            ctx.fireChannelRead(message);
                        }
                    });
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
    }

    private void run(String name) {
        if (!module.category().equals("Client")) throw new AssertionError("LocalGrim is in " + module.category());
        command("gamemode survival @a");
        command("difficulty peaceful");
        command(legacy ? "kill @e[type=Pig]" : "kill @e[type=pig]");
        command("clear @a");
        command(legacy ? "effect @a resistance 99999 255 true" : "effect give @a resistance infinite 255 true");
        command("tp @a 0.5 101 0.5 0 0");
        context.waitTicks(20);
        command("fill -20 100 -20 20 110 20 air");
        command("fill -20 99 -20 20 99 20 stone");
        command("tp @a 0.5 100 0.5 0 0");
        context.waitFor(c -> c.player.onGround() && Math.abs(c.player.getX() - .5) < .01, 200);
        context.waitTicks(100);
        context.runOnClient(c -> {
            module.enabled().set("On");
            c.gui.hud.getChat().clearMessages(false);
        });

        clean("standing", () -> context.waitTicks(40));
        clean("walking", () -> hold(c -> c.options.keyUp.setDown(true), 30));
        clean("sprint jumping", () -> hold(c -> {
            c.options.keyUp.setDown(true);
            c.options.keySprint.setDown(true);
            c.options.keyJump.setDown(true);
        }, 60));
        command("tp @a 0.5 100 0.5 90 20");
        context.waitTicks(20);
        clean("sneaking", () -> hold(c -> {
            c.options.keyShift.setDown(true);
            c.options.keyLeft.setDown(true);
        }, 30));
        clean("teleport", () -> {
            command("tp @a 5.5 105 5.5 0 90");
            context.waitTicks(40);
        });
        command("give @a stone 32");
        command(legacy ? "effect @a speed 5 2" : "effect give @a speed 5 2");
        context.waitTicks(10);
        clean("speed effect", () -> hold(c -> c.options.keyUp.setDown(true), 20));
        clean("placing and breaking", () -> {
            command("setblock 5 100 8 dirt");
            command("tp @a 5.5 100 5.5 0 30");
            context.waitTicks(10);
            hold(c -> c.options.keyAttack.setDown(true), 40);
            hold(c -> c.options.keyUse.setDown(true), 6);
        });
        if (!legacy) clean("changing dimension", () -> {
            command("execute in minecraft:the_nether run tp @a 0.5 200 0.5");
            context.waitFor(c -> c.level != null && c.player != null && c.level.dimension().identifier().getPath().equals("the_nether"), 400);
            context.waitTicks(40);
            command("execute in minecraft:overworld run tp @a 0.5 100 0.5 0 0");
            context.waitFor(c -> c.level != null && c.player != null && c.level.dimension().identifier().getPath().equals("overworld"), 400);
            context.waitTicks(100);
        });

        flagged("hovering", "Simulation", () -> {
            context.runOnClient(c -> c.player.setPos(c.player.getX(), c.player.getY() + .4, c.player.getZ()));
            for (int i = 0; i < 15; i++) {
                context.runOnClient(c -> c.player.setDeltaMovement(Vec3.ZERO));
                context.waitTick();
            }
        });
        context.takeScreenshot("localgrim-" + name + "-flags");
        context.waitTicks(40);
        clean("after cheating", () -> hold(c -> c.options.keyUp.setDown(true), 30));
        flagged("speed", "Simulation", () -> {
            for (int i = 0; i < 10; i++) {
                context.runOnClient(c -> c.player.setDeltaMovement(.6, c.player.getDeltaMovement().y, 0));
                context.waitTick();
            }
        });
        context.waitTicks(40);
        command("tp @a 0.5 100 0.5 0 0");
        command(legacy ? "summon Pig 0.5 100 5.5 {NoAI:1}" : "summon minecraft:pig 0.5 100 5.5 {NoAI:1b}");
        context.waitTicks(20);
        flagged("reach", "Reach|Hitboxes", () -> {
            for (int i = 0; i < 3; i++) {
                context.runOnClient(c -> {
                    for (var entity : c.level.entitiesForRendering())
                        if (entity instanceof net.minecraft.world.entity.animal.pig.Pig) {
                            c.gameMode.attack(c.player, entity);
                            c.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
                        }
                });
                context.waitTicks(15);
            }
        });
        command(legacy ? "tp @e[type=Pig] 0.5 100 2.8" : "tp @e[type=pig] 0.5 100 2.8");
        context.waitTicks(20);
        clean("vanilla attack", () -> {
            for (int i = 0; i < 3; i++) {
                context.runOnClient(c -> c.options.keyAttack.setDown(true));
                context.waitTicks(2);
                context.runOnClient(c -> c.options.keyAttack.setDown(false));
                context.waitTicks(15);
            }
        });
        if (!failures.isEmpty()) throw new AssertionError("Vanilla play was flagged: " + failures);
        context.runOnClient(c -> module.enabled().set("Off"));
        context.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
        for (int i = 0; i < 10; i++) {
            context.runOnClient(c -> c.player.setDeltaMovement(-.6, .1, 0));
            context.waitTick();
        }
        context.waitTicks(5);
        if (!lines().isEmpty()) throw new AssertionError("LocalGrim printed while it was off: " + lines());
        if (pongs.get() != 0) throw new AssertionError(pongs + " of LocalGrim's pongs reached the server");
        VibeFabric.LOGGER.info("LocalGrim smoke passed on {}", name);
    }

    private interface Keys { void press(Minecraft client); }

    private void hold(Keys keys, int ticks) {
        context.runOnClient(keys::press);
        context.waitTicks(ticks);
        context.runOnClient(c -> {
            for (var key : List.of(c.options.keyUp, c.options.keyLeft, c.options.keyJump, c.options.keySprint, c.options.keyShift,
                    c.options.keyAttack, c.options.keyUse)) key.setDown(false);
        });
        context.waitTicks(10);
    }

    private void clean(String what, Runnable action) {
        context.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
        action.run();
        context.waitTicks(5);
        var flags = lines();
        VibeFabric.LOGGER.info("LocalGrim {}: {}", what, flags);
        if (!flags.isEmpty()) failures.add(what + ": " + flags);
    }

    private final List<String> failures = new ArrayList<>();

    private void flagged(String what, String check, Runnable action) {
        if (!failures.isEmpty()) throw new AssertionError("Vanilla play was flagged: " + failures);
        context.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
        action.run();
        context.waitTicks(5);
        var flags = lines();
        VibeFabric.LOGGER.info("LocalGrim {}: {}", what, flags);
        if (flags.stream().noneMatch(line -> line.matches(".*(" + check + ").*"))) throw new AssertionError(what + " was not flagged: " + flags);
    }

    /** Grim's lines only, so command feedback does not count. */
    private List<String> lines() {
        return context.computeOnClient(c -> {
            try {
                var field = ChatComponent.class.getDeclaredField("allMessages");
                field.setAccessible(true);
                var found = new ArrayList<String>();
                for (Object message : (List<?>) field.get(c.gui.hud.getChat())) {
                    String text = ((GuiMessage) message).content().getString();
                    if (text.contains("Grim")) found.add(text);
                }
                return found;
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
    }
}
