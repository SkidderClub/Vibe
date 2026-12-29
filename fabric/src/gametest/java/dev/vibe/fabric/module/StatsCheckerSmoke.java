package dev.vibe.fabric.module;

import com.mojang.authlib.GameProfile;
import dev.vibe.fabric.VibeFabric;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;

/** Exercises the normal command tree, server response, chat filter and temporary target paths locally. */
public final class StatsCheckerSmoke {
    private StatsCheckerSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var commandsSent = new AtomicInteger();
        var visibleReplies = new AtomicInteger();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            for (var period : SkyWarsStatsReply.Period.values()) {
                dispatcher.register(Commands.literal(period.command)
                        .then(Commands.argument("name", StringArgument.word()).executes(command -> {
                            commandsSent.incrementAndGet();
                            String name = StringArgument.getString(command, "name");
                            String response = switch (name) {
                                case "PrivateStats" -> "[SkyWars] Die Statistiken von diesem Spieler sind versteckt";
                                case "NickedStats" -> nickedCard(name, period.header);
                                default -> card(name, period.header);
                            };
                            command.getSource().getPlayerOrException().sendSystemMessage(Component.literal(response));
                            return 1;
                        })));
            }
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String text = message.getString();
            if (text.startsWith("-= Statistiken") || text.contains("sind versteckt")) visibleReplies.incrementAndGet();
        });
        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            session.getConnection().waitForChunksRender();
            session.getServer().runCommand("tp @a 0.5 -59 0.5 0 0");
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 120);
            var module = VibeFabric.MODULES.statsChecker;
            context.runOnClient(c -> {
                identifyLocalServer(c.getConnection());
                String[] names = {"GoodStats", "PrivateStats", "NickedStats"};
                for (int i = 0; i < names.length; i++) {
                    var remote = new RemotePlayer(c.level, new GameProfile(UUID.randomUUID(), names[i]));
                    remote.setId(264099 + i);
                    remote.setPos(c.player.getX() + 2 * (i - 1), c.player.getY(), c.player.getZ() + 6);
                    remote.setYRot(180);
                    remote.setYHeadRot(180);
                    c.level.addEntity(remote);
                }
                module.autoTarget.set("Off");
                module.delay.set("250");
                module.module.enabled().set("On");
            });
            context.waitTicks(25);
            if (commandsSent.get() != 0) throw new AssertionError("Queried a relay before verifying SkyWars");
            session.getServer().runOnServer(server -> {
                var self = server.getPlayerList().getPlayers().getFirst();
                new Commands(dispatcher -> dispatcher.register(Commands.literal("lobby").executes(command -> 1)))
                        .sendCommands(self);
                self.sendSystemMessage(Component.literal("[SkyWars] Map: Pirates von GommeHD.net Buildteam"));
            });
            context.waitTicks(10);
            if (commandsSent.get() != 0) throw new AssertionError("Queried SkyWars without /stats availability");
            session.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().sendSystemMessage(
                    Component.literal("[SkyWars] Mit /stats und /level kannst du alle deine Statistiken einsehen")));
            context.waitFor(c -> {
                var good = module.rows("GoodStats");
                var hidden = module.rows("PrivateStats");
                var nicked = module.rows("NickedStats");
                return good.size() == 3 && !good.getFirst().monthly().isEmpty() && !good.getFirst().allTime().isEmpty()
                        && hidden.size() == 1 && hidden.getFirst().label().equals("Stats: Hidden")
                        && nicked.size() == 1 && nicked.getFirst().label().equals("Stats: Nicked")
                        && VibeFabric.TARGETS.isPriority("NickedStats");
            }, 200);
            context.waitTicks(10);
            if (commandsSent.get() != 4 || visibleReplies.get() != 0)
                throw new AssertionError("Unexpected requests or visible stat replies");
            context.runOnClient(c -> {
                if (VibeFabric.TARGETS.isPriority("GoodStats") || VibeFabric.TARGETS.isPriority("PrivateStats"))
                    throw new AssertionError("Expected only the nicked player to be targeted");
                module.autoTarget.set("On");
            });
            context.waitFor(c -> VibeFabric.TARGETS.isPriority("GoodStats"), 40);
            context.takeScreenshot("stats-checker-overhead");
            context.runOnClient(c -> module.module.enabled().set("Off"));
            context.waitFor(c -> !VibeFabric.TARGETS.isPriority("GoodStats") && !VibeFabric.TARGETS.isPriority("NickedStats")
                    && module.rows("NickedStats").isEmpty(), 40);
        }
    }

    private static String card(String name, String period) {
        return """
                -= Statistiken von %s (%s) =-
                Position im Ranking: 2
                Punkte: 1.521
                Kills: 76
                Deaths: 10
                K/D: 7.6
                Gespielte Spiele: 20
                Gewonnene Spiele: 11
                Siegesquote: 55 %%
                -----------------------
                """.formatted(name, period);
    }

    private static String nickedCard(String name, String period) {
        return """
                -= Statistiken von %s (%s) =-
                Position im Ranking: -1
                Punkte: 0
                Kills: 0
                Deaths: 0
                K/D: 0
                Gespielte Spiele: 0
                Gewonnene Spiele: 0
                Siegesquote: 0 %%
                -----------------------
                """.formatted(name, period);
    }

    private static void identifyLocalServer(ClientPacketListener connection) {
        try {
            var field = ClientCommonPacketListenerImpl.class.getDeclaredField("serverData");
            field.setAccessible(true);
            field.set(connection, new ServerData("Stats fixture", "test.eu-fra.liquidproxy.net", ServerData.Type.OTHER));
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Could not label the local test connection", error);
        }
    }
}
