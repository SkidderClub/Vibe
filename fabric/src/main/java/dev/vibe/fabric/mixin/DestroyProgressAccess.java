package dev.vibe.fabric.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface DestroyProgressAccess {
    @Accessor("destroyProgress")
    float vibe$progress();

    @Accessor("destroyBlockPos")
    net.minecraft.core.BlockPos vibe$destroyBlockPos();
}
