package dev.vibe.fabric.screen;

import com.google.common.hash.Hashing;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.SharedConstants;
import net.minecraft.server.packs.PackType;

public final class AccountPackSmoke {
    private AccountPackSmoke() { }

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
            var url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/pack.zip").toURL();
            var directory = FabricAccounts.directory();
            var vault = new FabricAccounts(directory);
            var first = vault.addOffline("FirstPackUser");
            var second = vault.addOffline("SecondPackUser");
            for (Account account : List.of(first, second, first)) {
                var user = vault.resolveUser(account);
                var feedback = new AtomicReference<CompletableFuture<Void>>();
                context.runOnClient(client -> {
                    try {
                        ((LiveAccountSession)client).vibe$useSession(LiveAccountSession.prepare(client, user));
                    } catch (IOException error) {
                        throw new AssertionError(error);
                    }
                    var source = client.getDownloadedPackSource();
                    source.allowServerPacks();
                    feedback.set(source.waitForPackFeedback(packId));
                    source.pushPack(packId, url, hash);
                });
                context.waitFor(client -> feedback.get().isDone(), 240);
                feedback.get().join();
                if (!Files.isRegularFile(AccountPackCache.folder(directory, account.getUuid())
                        .resolve(packId.toString()).resolve(hash))) {
                    throw new AssertionError("Native download did not use the active account folder");
                }
                context.runOnClient(client -> client.clearDownloadedResourcePacks());
                context.waitFor(client -> client.getResourcePackRepository().getSelectedIds().stream()
                        .noneMatch(id -> id.startsWith("server/")), 240);
            }
            if (!users.equals(List.of(first.getName(), second.getName()))) {
                throw new AssertionError("Expected one download per account and a cache hit on return. Got " + users);
            }
            vault.remove(second);
            if (Files.exists(AccountPackCache.folder(directory, second.getUuid()))
                    || !Files.isDirectory(AccountPackCache.folder(directory, first.getUuid()))) {
                throw new AssertionError("Account removal did not isolate server pack cleanup");
            }
        } finally {
            server.stop(0);
        }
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
