package dev.vibe.fabric.screen;

import static com.mojang.blaze3d.platform.InputConstants.KEY_RETURN;

import com.google.common.hash.Hashing;
import com.mojang.authlib.GameProfile;
import com.sun.net.httpserver.HttpServer;
import dev.vibe.account.Account;
import dev.vibe.account.AccountPackCache;
import dev.vibe.account.FabricAccounts;
import dev.vibe.account.LiveAccountSession;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.ServerPackStatus;
import net.minecraft.client.resources.server.ServerPackManager.PackPromptStatus;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.ServerLinks;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.flag.FeatureFlags;

public final class AccountPackSmoke {
    private AccountPackSmoke() { }

    private record Visit(Account account, ServerPackStatus previous, boolean decline) { }

    public static void verify(ClientGameTestContext context) {
        try {
            run(context);
        } catch (IOException error) {
            throw new AssertionError(error);
        }
    }

    private static void run(ClientGameTestContext context) throws IOException {
        byte[] zip = makePack();
        UUID packId = UUID.randomUUID();
        String hash = Hashing.sha1().hashBytes(zip).toString();
        var users = new CopyOnWriteArrayList<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/pack.zip", exchange -> {
                try (exchange) {
                    users.add(exchange.getRequestHeaders().getFirst("X-Minecraft-Username"));
                    exchange.sendResponseHeaders(200, zip.length);
                    exchange.getResponseBody().write(zip);
                }
            });
            server.start();
            var url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/pack.zip");
            var directory = FabricAccounts.directory();
            var vault = new FabricAccounts(directory);
            var first = vault.addOffline("FirstPackUser");
            var second = vault.addOffline("SecondPackUser");
            var decliner = vault.addOffline("DeclinePackUser");
            var listing = new ServerData("Pack server", "packs.example.test", ServerData.Type.OTHER);
            // Simulate an existing servers.dat entry accepted before choices were per account.
            listing.setResourcePackStatus(ServerPackStatus.ENABLED);
            var packet = new ClientboundResourcePackPushPacket(packId, url.toString(), hash, false, Optional.empty());
            for (Visit visit : List.of(new Visit(first, ServerPackStatus.PROMPT, false),
                    new Visit(decliner, ServerPackStatus.PROMPT, true), new Visit(decliner, ServerPackStatus.DISABLED, true),
                    new Visit(second, ServerPackStatus.PROMPT, false), new Visit(first, ServerPackStatus.ENABLED, false))) {
                var account = visit.account();
                var user = vault.resolveUser(account);
                boolean decline = visit.decline();
                var feedback = new AtomicReference<CompletableFuture<Void>>();
                context.runOnClient(client -> {
                    feedback.set(request(client, user, listing, packet, visit.previous(), decline));
                });
                context.waitFor(client -> feedback.get().isDone(), 240);
                if (decline) {
                    if (!feedback.get().isCompletedExceptionally()) throw new AssertionError("Declined pack was applied");
                } else {
                    feedback.get().join();
                }
                var folder = AccountPackCache.folder(directory, account.getUuid());
                if (Files.isRegularFile(folder.resolve(packId.toString()).resolve(hash)) == decline) {
                    throw new AssertionError("Unexpected pack download in " + folder);
                }
                var expected = decline ? ServerPackStatus.DISABLED : ServerPackStatus.ENABLED;
                if (AccountPackCache.preference(directory, account.getUuid(), "PACKS.example.test:25565") != expected
                        || AccountPackCache.preference(directory, account.getUuid(), "packs.example.test:25566")
                        != ServerPackStatus.PROMPT || listing.getResourcePackStatus() != ServerPackStatus.ENABLED) {
                    throw new AssertionError("Pack preference was not saved for this account and server");
                }
                context.runOnClient(client -> client.clearDownloadedResourcePacks());
                context.waitFor(client -> client.gui.overlay() == null && client.getResourcePackRepository().getSelectedIds().stream()
                        .noneMatch(id -> id.startsWith("server/")), 240);
            }
            if (!users.equals(List.of(first.getName(), second.getName()))) {
                throw new AssertionError("Expected one download per account and a cache hit on return. Got " + users);
            }
            context.runOnClient(client -> editPreference(client, listing));
            if (AccountPackCache.preference(directory, first.getUuid(), listing.ip) != ServerPackStatus.PROMPT
                    || AccountPackCache.preference(directory, second.getUuid(), listing.ip) != ServerPackStatus.ENABLED) {
                throw new AssertionError("The server editor did not reset the pack prompt for just the active account");
            }
            vault.remove(second);
            if (Files.exists(AccountPackCache.folder(directory, second.getUuid()))
                    || AccountPackCache.preference(directory, second.getUuid(), listing.ip) != ServerPackStatus.PROMPT
                    || !Files.isDirectory(AccountPackCache.folder(directory, first.getUuid()))) {
                throw new AssertionError("Account removal did not isolate server pack cleanup");
            }
        } finally {
            server.stop(0);
        }
    }

    private static void editPreference(Minecraft client, ServerData listing) {
        var parent = client.gui.screen();
        var draft = new ServerData(listing.name, listing.ip, listing.type());
        draft.setResourcePackStatus(ServerPackStatus.DISABLED);
        var screen = new ManageServerScreen(parent, Component.literal("Edit pack server"),
                saved -> client.gui.setScreen(parent), draft);
        client.gui.setScreen(screen);
        var cycle = screen.children().stream().filter(CycleButton.class::isInstance).map(CycleButton.class::cast)
                .findFirst().orElseThrow();
        if (cycle.getValue() != ServerPackStatus.ENABLED) throw new AssertionError("The editor did not read the pack choice");
        var enter = new KeyEvent(KEY_RETURN, 0, 0, false);
        cycle.onPress(enter);
        cycle.onPress(enter);
        if (cycle.getValue() != ServerPackStatus.PROMPT) throw new AssertionError("The editor did not select Prompt");
        screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .findFirst().orElseThrow().onPress(enter);
    }

    private static CompletableFuture<Void> request(Minecraft client, User user, ServerData listing,
            ClientboundResourcePackPushPacket packet, ServerPackStatus previous, boolean decline) {
        try {
            ((LiveAccountSession) client).vibe$useSession(LiveAccountSession.prepare(client, user));
        } catch (IOException error) {
            throw new AssertionError(error);
        }
        var connection = new Connection(PacketFlow.CLIENTBOUND);
        var cookie = new CommonListenerCookie(new LevelLoadTracker(), new GameProfile(user.getProfileId(), user.getName()),
                null, RegistryAccess.EMPTY, FeatureFlags.DEFAULT_FLAGS, null, listing, null, Map.of(), null, Map.of(),
                ServerLinks.EMPTY, Map.of(), false, null);
        var listener = new ClientConfigurationPacketListenerImpl(client, connection, cookie);
        var source = client.getDownloadedPackSource();
        // Model the initial state set by the network connector before the server offers a pack.
        if (previous == ServerPackStatus.ENABLED) source.allowServerPacks();
        if (previous == ServerPackStatus.DISABLED) source.rejectServerPacks();
        var feedback = source.waitForPackFeedback(packet.id());
        var parent = client.gui.screen();
        listener.handleResourcePackPush(packet);
        if (previous == ServerPackStatus.PROMPT) {
            if (!(client.gui.screen() instanceof ConfirmScreen prompt)) {
                throw new AssertionError("A fresh account did not receive the pack prompt");
            }
            var buttons = prompt.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
            buttons.get(decline ? 1 : 0).onPress(new KeyEvent(KEY_RETURN, 0, 0, false));
        } else if (parent != client.gui.screen()) {
            throw new AssertionError("Returning account was prompted again");
        }
        return feedback;
    }

    private static byte[] makePack() throws IOException {
        var format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
        String version = "[" + format.major() + "," + format.minor() + "]";
        String metadata = "{\"pack\":{\"description\":\"Account cache game test\",\"min_format\":"
                + version + ",\"max_format\":" + version + "}}";
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write(metadata.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
