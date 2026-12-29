package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.render.NanoGlow;
import dev.vibe.fabric.render.WorldProjection;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow private void bobHurt(CameraRenderState camera, PoseStack pose) { throw new AssertionError(); }
    @Shadow private void bobView(CameraRenderState camera, PoseStack pose) { throw new AssertionError(); }

    @org.spongepowered.asm.mixin.Unique
    private final dev.vibe.fabric.render.WorldPostEffects vibe$worldEffects = new dev.vibe.fabric.render.WorldPostEffects();

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void vibe$blockOutline(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (VibeFabric.MODULES.visuals.blockOverlay.module.active()) ci.setReturnValue(false);
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void vibe$beginChunkFrame(CallbackInfo ci) {
        dev.vibe.fabric.render.ChunkMotion.frame();
        NanoGlow.begin();
    }

    @Inject(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
    private void vibe$extractSceneProjection(CallbackInfo ci) {
        var state = ((GameRenderer)(Object)this).gameRenderState();
        if (!state.shouldRenderLevel) return;
        var camera = state.levelRenderState.cameraRenderState;
        var pose = new PoseStack();
        bobHurt(camera, pose);
        if (state.optionsRenderState.bobView) bobView(camera, pose);
        var projection = new Matrix4f(camera.projectionMatrix).mul(pose.last().pose());
        // GUI extraction happens before renderLevel applies its portal and nausea transform.
        var player = state.levelRenderState.playerRenderState;
        float scale = state.optionsRenderState.screenEffectScale;
        float intensity = Math.max(player.portalEffectIntensity, player.nauseaEffectIntensity) * scale * scale;
        if (intensity > 0) {
            float stretch = 5 / (intensity * intensity + 5) - intensity * .04f;
            var axis = new Vector3f(0, Mth.SQRT_OF_TWO / 2, Mth.SQRT_OF_TWO / 2);
            float angle = player.spinningEffectAngle * Mth.DEG_TO_RAD;
            projection.rotate(angle, axis).scale(1 / (stretch * stretch), 1, 1).rotate(-angle, axis);
        }
        WorldProjection.capture(camera, projection);
    }

    // Tell LevelRenderer that a post effect needs the scene depth. Otherwise even a
    // single always-on-top gizmo clears it to zero before renderLevel returns.
    @ModifyArg(method = "renderLevel", index = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"))
    private boolean vibe$preserveSceneDepth(boolean postEffects) {
        var overlay = VibeFabric.MODULES.visuals.blockOverlay;
        return postEffects || VibeFabric.MODULES.players.module.active() && VibeFabric.MODULES.players.modes.selected("Skeletal")
                || overlay.module.active() && overlay.glow.isEnabled() && !overlay.throughWalls.isEnabled()
                || VibeFabric.MODULES.world.scaffoldAndBlockIn.preview() != null
                || dev.vibe.fabric.render.DepthFog.active() || VibeFabric.VISUAL_FEEDBACK.hasHitMaterials()
                || VibeFabric.DECORATIONS.hasGlow() || VibeFabric.DECORATIONS.hasFireflies()
                || VibeFabric.DECORATIONS.hasCuteVisuals() || dev.vibe.fabric.render.ParticleGlow.active()
                || VibeFabric.MODULES.visuals.trajectories.active() && VibeFabric.MODULES.visuals.trajectory.glow.isEnabled()
                || VibeFabric.MODULES.movement.targetStrafe.hasRadiusGlow();
    }

    // render3dHud may clear the main depth attachment for the first-person hand.
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void vibe$worldFog(CallbackInfo ci) {
        var renderer = (GameRenderer)(Object)this;
        var target = renderer.mainRenderTarget();
        var camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
        dev.vibe.fabric.render.DepthFog.INSTANCE.whole(target, camera);
        dev.vibe.fabric.render.SkeletalRenderer.render(target, camera);
        VibeFabric.DECORATIONS.fireflies(target, camera);
        VibeFabric.DECORATIONS.cuteVisuals(target, camera);
        VibeFabric.VISUAL_FEEDBACK.hitMaterials(target, camera);
        NanoGlow.render(target, camera);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void vibe$worldEffects(CallbackInfo ci) {
        vibe$worldEffects.draw(((GameRenderer)(Object)this).mainRenderTarget());
        dev.vibe.phone.FabricPhoneRenderer.INSTANCE.captureWorld(net.minecraft.client.Minecraft.getInstance());
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void vibe$closeWorldEffects(CallbackInfo ci) {
        VibeFabric.VISUAL_FEEDBACK.closeHitMaterials();
        NanoGlow.close();
        dev.vibe.fabric.render.DepthFog.INSTANCE.close();
        dev.vibe.fabric.render.HeldGlow.close();
        vibe$worldEffects.close();
    }

    @ModifyArgs(method = "render3dHud", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"))
    private void vibe$handAspect(Args args) {
        var visual = VibeFabric.MODULES.visuals;
        if (visual.aspectRatio.active() && visual.aspectHand.on()) args.set(3, (float)args.get(4) * visual.aspect());
    }

    @WrapOperation(method = "render3dHud", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    private void vibe$glowHand(GameRenderer renderer, CameraRenderState camera, PlayerRenderState player,
                               GpuTextureView depth, Operation<Void> draw) {
        draw.call(renderer, camera, player, depth);
        dev.vibe.fabric.render.HeldGlow.draw(renderer.mainRenderTarget(), depth, camera);
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void vibe$noBob(CameraRenderState camera, PoseStack pose, CallbackInfo callback) {
        if (VibeFabric.MODULES.noBob.active()) callback.cancel();
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "bobView", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/level/CameraEntityRenderState;bob:F"))
    private float vibe$rewoundBobbing(float original) { return VibeFabric.MODULES.movement.fly.rewound.bob(original); }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void vibe$noHurt(CameraRenderState camera, PoseStack pose, CallbackInfo callback) {
        if (VibeFabric.MODULES.noHurtCam.active()) callback.cancel();
    }

    /** The camera left the player's head, so the hand doesn't belong in the view. */
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "renderItemInHand",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"))
    private boolean vibe$hideFreecamHand(boolean firstPerson) {
        return firstPerson && !VibeFabric.CAMERA.flying();
    }
}
