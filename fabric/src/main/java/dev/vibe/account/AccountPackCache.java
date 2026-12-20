package dev.vibe.account;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.User;
import net.minecraft.client.resources.server.DownloadQueue;
import net.minecraft.client.resources.server.DownloadQueue.BatchConfig;
import net.minecraft.client.resources.server.DownloadQueue.BatchResult;
import net.minecraft.client.resources.server.DownloadQueue.DownloadRequest;
import net.minecraft.util.Util;

/** Downloads and their logs belong to the profile in use when a pack is requested. */
public final class AccountPackCache {
    private static final Map<Path, CompletableFuture<BatchResult>> pending = new HashMap<>();

    private AccountPackCache() { }

    public static Path folder(Path accounts, UUID profileId) {
        return accounts.toAbsolutePath().normalize().resolve("server-resource-packs").resolve(profileId.toString());
    }

    public static synchronized CompletableFuture<BatchResult> download(Path accounts, User user, BatchConfig vanilla,
            Map<UUID, DownloadRequest> requests) {
        Path target = folder(accounts, user.getProfileId());
        var headers = new HashMap<>(vanilla.headers());
        headers.put("X-Minecraft-Username", user.getName());
        headers.put("X-Minecraft-UUID", com.mojang.util.UndashedUuid.toString(user.getProfileId()));
        var config = new BatchConfig(vanilla.hashFunction(), vanilla.maxSize(), Map.copyOf(headers),
                vanilla.proxy(), vanilla.listener());
        var batch = Map.copyOf(requests);

        // Use the native queue just for the batch. Close its log before allowing the folder
        // to be deleted, including on Windows, where an open log can prevent deletion.
        var previous = pending.getOrDefault(target, CompletableFuture.completedFuture(null));
        var result = previous.handleAsync((ignored, failure) -> start(target, config, batch), Util.nonCriticalIoPool())
                .thenCompose(download -> download)
                .exceptionally(error -> {
                    LogUtils.getLogger().warn("Could not cache the server resource pack in {}", target, error);
                    return new BatchResult(Map.of(), Set.copyOf(batch.keySet()));
                });
        pending.put(target, result);
        result.whenComplete((ignored, error) -> completed(target, result));
        return result;
    }

    private static CompletableFuture<BatchResult> start(Path target, BatchConfig config, Map<UUID, DownloadRequest> batch) {
        try {
            Files.createDirectories(target.getParent().getParent());
            var queue = new DownloadQueue(checkedPath(target));
            try {
                return queue.downloadBatch(config, batch).whenComplete((ignored, error) -> close(queue));
            } catch (RuntimeException error) {
                close(queue);
                throw error;
            }
        } catch (IOException error) {
            return CompletableFuture.failedFuture(error);
        }
    }

    private static void close(DownloadQueue queue) {
        try {
            queue.close();
        } catch (IOException error) {
            LogUtils.getLogger().warn("Could not close the server resource pack log", error);
        }
    }

    private static synchronized void completed(Path target, CompletableFuture<BatchResult> result) {
        pending.remove(target, result);
    }

    static synchronized void delete(Path accounts, UUID profileId) throws IOException {
        Path target = folder(accounts, profileId);
        var active = pending.get(target);
        if (active != null && !active.isDone()) {
            throw new IOException("Server resource packs are still downloading. Try removing the account again shortly.");
        }
        if (Files.notExists(target.getParent(), LinkOption.NOFOLLOW_LINKS)) return;
        Path directory = checkedPath(target);
        if (Files.notExists(directory, LinkOption.NOFOLLOW_LINKS)) return;
        Files.walkFileTree(directory, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attributes) throws IOException {
                requireRealDirectory(path);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path path, IOException error) throws IOException {
                if (error != null) throw error;
                Files.delete(path);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static Path checkedPath(Path target) throws IOException {
        Path root = target.getParent();
        Path realRoot = root.getParent().toRealPath().resolve(root.getFileName());
        Path directory = realRoot.resolve(target.getFileName());
        requireRealDirectory(realRoot);
        requireRealDirectory(directory);
        return directory;
    }

    private static void requireRealDirectory(Path path) throws IOException {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.equals(path.toRealPath())) {
            throw new IOException("Server resource pack cache path is not a local directory: " + path);
        }
    }
}
