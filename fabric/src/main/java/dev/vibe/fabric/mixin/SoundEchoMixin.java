package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.audio.Library;
import dev.vibe.fabric.sound.SoundEchoes;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
abstract class SoundEchoMixin {
    @Unique private final SoundEchoes vibe$echoes = new SoundEchoes();

    @WrapOperation(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
    private float vibe$startVolume(SoundEngine engine, float volume, SoundSource source, Operation<Float> original,
                                   @Local(argsOnly = true) SoundInstance sound) {
        return original.call(engine, volume, source) * vibe$echoes.starting(sound);
    }

    @ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
    private float vibe$playingVolume(float volume, SoundInstance sound) { return volume * vibe$echoes.volume(sound); }

    @Inject(method = "play", at = @At("RETURN"))
    private void vibe$echo(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        vibe$echoes.started(sound, cir.getReturnValue());
    }

    @Inject(method = "updateSource", at = @At("HEAD"))
    private void vibe$playEchoes(CallbackInfo ci) { vibe$echoes.frame((SoundEngine)(Object)this); }

    @Inject(method = "tick", at = @At("TAIL"))
    private void vibe$forgetEchoes(CallbackInfo ci) { vibe$echoes.tick((SoundEngine)(Object)this); }

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void vibe$stopEchoes(SoundInstance sound, CallbackInfo ci) { vibe$echoes.stopped((SoundEngine)(Object)this, sound); }

    @Inject(method = "stop(Lnet/minecraft/resources/Identifier;Lnet/minecraft/sounds/SoundSource;)V", at = @At("HEAD"))
    private void vibe$stopEchoes(Identifier id, SoundSource source, CallbackInfo ci) { vibe$echoes.stopped(id, source); }

    @Inject(method = "stopAll", at = @At("HEAD"))
    private void vibe$clearEchoes(CallbackInfo ci) { vibe$echoes.clear(); }
}

/** Vanilla streams at most eight sounds. Music and one ambient loop would need ten when each plays five times. */
@Mixin(Library.class)
abstract class StreamingChannelsMixin {
    @ModifyArg(method = "init", at = @At(value = "INVOKE", target = "Ljava/lang/Math;clamp(JII)I", ordinal = 0), index = 2)
    private int vibe$streams(int maximum) { return 15; }
}
