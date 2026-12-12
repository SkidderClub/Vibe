package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Sample the client sky, fog and light curves at the selected time. Leave the world clock untouched. */
@Mixin(AttributeTrackSampler.class)
abstract class AmbienceTimeMixin {
    @Shadow @Final private ClockManager clockManager;
    @Shadow @Final private Holder<WorldClock> clock;

    @ModifyExpressionValue(method = {"sampleArgument", "applyTimeBased"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/clock/ClockInstance;totalTicks()J"))
    private long vibe$time(long ticks) {
        if (!(clockManager instanceof ClientClockManager) || !clock.is(WorldClocks.OVERWORLD)) return ticks;
        var visual = VibeFabric.MODULES.visuals;
        if (!visual.ambience.active() || !visual.atmosphere.timeActive()) return ticks;
        return ticks - Math.floorMod(ticks, 24000L) + visual.atmosphere.ticks();
    }
}
