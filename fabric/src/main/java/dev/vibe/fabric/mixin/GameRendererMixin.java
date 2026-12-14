package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @org.spongepowered.asm.mixin.Unique
    private final dev.vibe.fabric.render.WorldPostEffects vibe$worldEffects = new dev.vibe.fabric.render.WorldPostEffects();
    @org.spongepowered.asm.mixin.Unique
    private final dev.vibe.fabric.render.DepthFog vibe$depthFog = new dev.vibe.fabric.render.DepthFog();

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void vibe$blockOutline(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (VibeFabric.MODULES.visuals.blockOverlay.module.active()) ci.setReturnValue(false);
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void vibe$beginChunkFrame(CallbackInfo ci) { dev.vibe.fabric.render.ChunkMotion.frame(); }

    // Tell LevelRenderer that a post effect needs the scene depth. Otherwise even a
    // single always-on-top gizmo clears it to zero before renderLevel returns.
    @ModifyArg(method = "renderLevel", index = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"))
    private boolean vibe$preserveSceneDepth(boolean postEffects) {
        return postEffects || VibeFabric.MODULES.players.module.active() && VibeFabric.MODULES.players.modes.selected("Skeletal") || dev.vibe.fabric.render.DepthFog.active() || VibeFabric.VISUAL_FEEDBACK.hasHitMaterials();
    }

    // render3dHud may clear the main depth attachment for the first-person hand.
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void vibe$worldFog(CallbackInfo ci) {
        var renderer = (GameRenderer)(Object)this;
        dev.vibe.fabric.render.SkeletalRenderer.render(renderer.mainRenderTarget(), renderer.gameRenderState().levelRenderState.cameraRenderState);
        VibeFabric.VISUAL_FEEDBACK.hitMaterials(renderer.mainRenderTarget(), renderer.gameRenderState().levelRenderState.cameraRenderState);
        vibe$depthFog.draw(renderer.mainRenderTarget(), renderer.gameRenderState().levelRenderState.cameraRenderState);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void vibe$worldEffects(CallbackInfo ci) {
        vibe$worldEffects.draw(((GameRenderer)(Object)this).mainRenderTarget());
        dev.vibe.phone.FabricPhoneRenderer.INSTANCE.captureWorld(net.minecraft.client.Minecraft.getInstance());
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void vibe$closeWorldEffects(CallbackInfo ci) { VibeFabric.VISUAL_FEEDBACK.closeHitMaterials(); vibe$depthFog.close(); dev.vibe.fabric.render.HeldGlow.close(); vibe$worldEffects.close(); }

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

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void vibe$noHurt(CameraRenderState camera, PoseStack pose, CallbackInfo callback) {
        if (VibeFabric.MODULES.noHurtCam.active()) callback.cancel();
    }
}
