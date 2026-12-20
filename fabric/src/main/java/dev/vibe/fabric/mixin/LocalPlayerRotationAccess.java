package dev.vibe.fabric.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface LocalPlayerRotationAccess {
    @Accessor("yRotLast")
    float vibe$lastSentYaw();

    @Accessor("xRotLast")
    float vibe$lastSentPitch();
}
