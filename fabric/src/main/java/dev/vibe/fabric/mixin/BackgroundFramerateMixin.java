package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FramerateLimitTracker.class)
abstract class BackgroundFramerateMixin {
    @Shadow @Final private Minecraft minecraft;

    @ModifyReturnValue(method = "getThrottleReason", at = @At("RETURN"))
    private FramerateThrottleReason vibe$backgroundLimit(FramerateThrottleReason reason) {
        boolean tabbedOut = !minecraft.isWindowActive();
        boolean idle = reason == FramerateThrottleReason.LONG_AFK || reason == FramerateThrottleReason.SHORT_AFK;
        if (reason != FramerateThrottleReason.WINDOW_ICONIFIED && !(tabbedOut && idle)) return reason;
        return minecraft.level == null ? FramerateThrottleReason.OUT_OF_LEVEL_MENU : FramerateThrottleReason.NONE;
    }
}
