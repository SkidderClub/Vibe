package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.account.AccountPackCache;
import dev.vibe.account.FabricAccounts;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadQueue;
import net.minecraft.client.resources.server.DownloadQueue.BatchConfig;
import net.minecraft.client.resources.server.DownloadQueue.BatchResult;
import net.minecraft.client.resources.server.DownloadQueue.DownloadRequest;
import net.minecraft.client.resources.server.DownloadedPackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

final class AccountPackCacheMixin {
    @Mixin(DownloadedPackSource.class)
    abstract static class Source {
        @WrapOperation(method = "<init>", at = @At(value = "NEW",
                target = "(Ljava/nio/file/Path;)Lnet/minecraft/client/resources/server/DownloadQueue;"))
        private DownloadQueue vibe$skipSharedQueue(Path directory, Operation<DownloadQueue> vanilla) {
            // The downloader below creates and closes the account's queue for each batch.
            return null;
        }

        @WrapWithCondition(method = "close", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/resources/server/DownloadQueue;close()V"))
        private boolean vibe$hasSharedQueue(DownloadQueue queue) {
            return queue != null;
        }
    }

    @Mixin(targets = "net.minecraft.client.resources.server.DownloadedPackSource$4")
    abstract static class Downloader {
        @WrapOperation(method = "download", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/resources/server/DownloadQueue;downloadBatch(Lnet/minecraft/client/resources/server/DownloadQueue$BatchConfig;Ljava/util/Map;)Ljava/util/concurrent/CompletableFuture;"))
        private CompletableFuture<BatchResult> vibe$downloadForActiveAccount(DownloadQueue queue, BatchConfig config,
                Map<UUID, DownloadRequest> requests, Operation<CompletableFuture<BatchResult>> vanilla) {
            return AccountPackCache.download(FabricAccounts.directory(), Minecraft.getInstance().getUser(), config, requests);
        }
    }
}
