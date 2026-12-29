package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.ParticleModifier;
import dev.vibe.fabric.render.ParticleGlow;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A slow particle ticks less often. Drawing it follows its own clock, so that it still moves in every frame. */
@Mixin(Particle.class)
abstract class ParticleClockMixin implements ParticleModifier.Clock {
    @Shadow public abstract void tick();
    @Shadow public abstract boolean isAlive();
    @Unique private double vibe$time;
    @Unique private int vibe$ticks;

    @Override public void vibe$advance(double ticks) {
        vibe$time += ticks;
        vibe$catchUp(0);
    }

    @Override public float vibe$catchUp(double ahead) {
        double time = vibe$time + ahead;
        int tick = (int)Math.floor(time);
        while (vibe$ticks <= tick && isAlive()) {
            vibe$ticks++;
            tick();
        }
        return (float)(time - tick);
    }
}

@Mixin(ParticleGroup.class)
abstract class ParticleSpeedMixin {
    @WrapOperation(method = "tickParticle", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;tick()V"))
    private void vibe$particleSpeed(Particle particle, Operation<Void> original) {
        var modifier = VibeFabric.MODULES.visuals.particleModifier;
        if (particle instanceof SingleQuadParticle && modifier.module.active())
            ((ParticleModifier.Clock)particle).vibe$advance(modifier.speed());
        else original.call(particle);
    }
}

@Mixin(QuadParticleGroup.class)
abstract class ParticleMotionMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/SingleQuadParticle;extract(Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState;Lnet/minecraft/client/Camera;F)V"))
    private void vibe$particleTime(SingleQuadParticle particle, QuadParticleRenderState state, Camera camera, float partial, Operation<Void> original) {
        var modifier = VibeFabric.MODULES.visuals.particleModifier;
        if (modifier.module.active()) {
            partial = ((ParticleModifier.Clock)particle).vibe$catchUp(partial * modifier.speed());
            if (!particle.isAlive()) return;
        }
        original.call(particle, state, camera, partial);
    }
}

@Mixin(ParticleEngine.class)
abstract class ParticleGlowFrameMixin {
    @Inject(method = "extract", at = @At("HEAD"))
    private void vibe$beginGlow(ParticlesRenderState state, Frustum frustum, Camera camera, float partial, CallbackInfo ci) { ParticleGlow.begin(); }
}

@Mixin(SingleQuadParticle.class)
abstract class ParticleGlowMixin extends Particle {
    @Shadow protected float rCol;
    @Shadow protected float gCol;
    @Shadow protected float bCol;
    @Shadow protected float alpha;
    @Shadow protected TextureAtlasSprite sprite;
    @Shadow public abstract float getQuadSize(float partial);

    private ParticleGlowMixin() { super(null, 0, 0, 0); }

    @Inject(method = "extract", at = @At("HEAD"))
    private void vibe$glow(QuadParticleRenderState state, Camera camera, float partial, CallbackInfo ci) {
        if (sprite == null || !VibeFabric.MODULES.visuals.particleModifier.glowing()) return;
        ParticleGlow.add(Mth.lerp(partial, xo, x), Mth.lerp(partial, yo, y), Mth.lerp(partial, zo, z), getQuadSize(partial),
                sprite.contents(), rCol, gCol, bCol, alpha);
    }
}

@Mixin(SpriteContents.class)
interface SpritePixelsMixin extends ParticleGlow.Pixels {
    @Accessor("originalImage") @Override NativeImage vibe$pixels();
}
