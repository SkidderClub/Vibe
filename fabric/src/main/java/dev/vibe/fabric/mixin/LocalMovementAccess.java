package dev.vibe.fabric.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface LocalMovementAccess {
    @Accessor("yLast")
    double vibe$lastReportedY();

    @Accessor("positionReminder")
    void vibe$resetPositionReminder(int ticks);
}
