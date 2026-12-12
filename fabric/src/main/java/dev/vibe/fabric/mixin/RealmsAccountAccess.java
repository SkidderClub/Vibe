package dev.vibe.fabric.mixin;

import com.mojang.realmsclient.RealmsAvailability;
import com.mojang.realmsclient.client.RealmsClient;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RealmsClient.class)
public interface RealmsAccountAccess {
    @Accessor("realmsClientInstance")
    static void vibe$setClient(RealmsClient client) { throw new AssertionError(); }

    @Mixin(RealmsAvailability.class)
    interface Availability {
        @Accessor("future")
        static void vibe$setResult(CompletableFuture<RealmsAvailability.Result> result) { throw new AssertionError(); }
    }
}
