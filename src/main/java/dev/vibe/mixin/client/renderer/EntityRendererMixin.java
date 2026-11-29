package dev.vibe.mixin.client.renderer;

import dev.vibe.easter.EasterEggs;
import dev.vibe.module.impl.movement.FreecamModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.visual.AspectRatioModule;
import dev.vibe.module.impl.visual.NoBobModule;
import dev.vibe.module.impl.visual.NoHurtCamModule;
import dev.vibe.ui.effect.SaturationRenderer;
import dev.vibe.ui.render.AuraArenaRenderer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.biome.BiomeGenBase;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: {@code RecorderRenderTransformer}, {@code AspectRatioTransformer},
 * {@code HolidayTransformer} and the renderer half of {@code RavenFeatureTransformer}.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {

    // ---------------------------------------------------------------- RecorderRender

    /** The standalone arena owns the frame, while Minecraft still drives its own GuiScreen. */
    @Inject(method = "renderWorld", at = @At("HEAD"), cancellable = true)
    private void vibe$recorderOwnsFrame(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        if (AuraArenaRenderer.recorderOwnsFrame()) ci.cancel();
    }

    // ---------------------------------------------------------------- AspectRatio

    /*
     * Vanilla projects with org.lwjgl.util.glu.Project.gluPerspective in four places. The
     * hand pass is the only one that may keep a different aspect, so it carries the flag.
     */

    @Redirect(
            method = "setupCameraTransform",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V"))
    private void vibe$aspectCamera(float fov, float aspect, float near, float far) {
        AspectRatioModule.perspective(fov, aspect, near, far, false);
    }

    // OptiFine moves the projection into the longer overload and leaves a forwarding method.
    @Redirect(
            method = {"renderHand(FI)V", "renderHand(FIZZZ)V"},
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V"))
    private void vibe$aspectHand(float fov, float aspect, float near, float far) {
        AspectRatioModule.perspective(fov, aspect, near, far, true);
    }

    @Redirect(
            method = "renderWorldPass",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V", ordinal = 0))
    private void vibe$aspectWorld0(float fov, float aspect, float near, float far) {
        AspectRatioModule.perspective(fov, aspect, near, far, false);
    }

    @Redirect(
            method = "renderWorldPass",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V", ordinal = 1))
    private void vibe$aspectWorld1(float fov, float aspect, float near, float far) {
        AspectRatioModule.perspective(fov, aspect, near, far, false);
    }

    @Redirect(
            method = "renderCloudsCheck",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V", ordinal = 0))
    private void vibe$aspectClouds0(float fov, float aspect, float near, float far) {
        AspectRatioModule.perspective(fov, aspect, near, far, false);
    }

    @Redirect(
            method = "renderCloudsCheck",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V", ordinal = 1))
    private void vibe$aspectClouds1(float fov, float aspect, float near, float far) {
        AspectRatioModule.perspective(fov, aspect, near, far, false);
    }

    // ---------------------------------------------------------------- Holiday

    @Redirect(
            method = "renderRainSnow",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/WorldClient;getRainStrength(F)F"),
            require = 0)
    private float vibe$rainStrength(WorldClient world, float partialTicks) {
        return EasterEggs.rainStrength(world, partialTicks);
    }

    @Redirect(
            method = "renderRainSnow",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;canRain()Z"),
            require = 0)
    private boolean vibe$canRain(BiomeGenBase biome) {
        return EasterEggs.canRain(biome);
    }

    @Redirect(
            method = "renderRainSnow",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;getEnableSnow()Z"),
            require = 0)
    private boolean vibe$snowBiome(BiomeGenBase biome) {
        return EasterEggs.snowBiome(biome);
    }

    @Redirect(
            method = "renderRainSnow",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/biome/BiomeGenBase;getFloatTemperature(Lnet/minecraft/util/BlockPos;)F"),
            require = 0)
    private float vibe$temperature(BiomeGenBase biome, net.minecraft.util.BlockPos pos) {
        return EasterEggs.temperature(biome, pos);
    }

    @Redirect(
            method = "addRainParticles",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/WorldClient;getRainStrength(F)F"),
            require = 0)
    private float vibe$rainStrengthParticles(WorldClient world, float partialTicks) {
        return EasterEggs.rainStrength(world, partialTicks);
    }

    @Redirect(
            method = "renderRainSnow",
            at = @At(value = "INVOKE", target = "LConfig;isRainOff()Z", remap = false),
            require = 0)
    private boolean vibe$rainOff() {
        return EasterEggs.rainOff();
    }

    // ---------------------------------------------------------------- RavenFeature

    @Inject(method = "hurtCameraEffect", at = @At("HEAD"), cancellable = true)
    private void vibe$noHurtCam(float partialTicks, CallbackInfo ci) {
        if (NoHurtCamModule.suppressHook()) ci.cancel();
    }

    @Inject(method = "setupViewBobbing", at = @At("HEAD"), cancellable = true)
    private void vibe$noBob(float partialTicks, CallbackInfo ci) {
        if (NoBobModule.suppressHook()) ci.cancel();
    }

    @Inject(method = "isShaderActive", at = @At("RETURN"), cancellable = true)
    private void vibe$shaderActive(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(SaturationRenderer.shaderActiveHook(cir.getReturnValue()));
    }

    @Inject(method = "getShaderGroup", at = @At("RETURN"), cancellable = true)
    private void vibe$shaderGroup(CallbackInfoReturnable<ShaderGroup> cir) {
        cir.setReturnValue((ShaderGroup) SaturationRenderer.shaderGroupHook(cir.getReturnValue()));
    }

    @Inject(
            method = "updateShaderGroupSize",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;createBindEntityOutlineFbs(II)V",
                    shift = At.Shift.BEFORE))
    private void vibe$shaderResize(int width, int height, CallbackInfo ci) {
        SaturationRenderer.resizeHook(width, height);
    }

    @Inject(
            method = "updateCameraAndRender",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderEntityOutlineFramebuffer()V",
                    shift = At.Shift.AFTER))
    private void vibe$saturationRender(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        SaturationRenderer.render(partialTicks);
    }

    // ---------------------------------------------------------------- Freecam / SmoothF5
    //
    // Was: FreecamTransformer's EntityRenderer half. The transformer inserted early-return guards
    // and in-place field/call replacements; every one of those maps to a HEAD veto or a redirect.

    @Inject(method = "orientCamera", at = @At("HEAD"), cancellable = true)
    private void vibe$freecamOrient(float partialTicks, CallbackInfo ci) {
        if (FreecamModule.orientCameraHook(partialTicks)) ci.cancel();
    }

    @Inject(method = "renderHand(FI)V", at = @At("HEAD"), cancellable = true)
    private void vibe$freecamHand(float partialTicks, int pass, CallbackInfo ci) {
        if (FreecamModule.cameraActiveHook()) ci.cancel();
    }

    @Inject(method = "hurtCameraEffect", at = @At("HEAD"), cancellable = true)
    private void vibe$freecamHurt(float partialTicks, CallbackInfo ci) {
        if (FreecamModule.cameraActiveHook()) ci.cancel();
    }

    @Inject(method = "setupViewBobbing", at = @At("HEAD"), cancellable = true)
    private void vibe$freecamBob(float partialTicks, CallbackInfo ci) {
        if (FreecamModule.cameraActiveHook()) ci.cancel();
    }

    @Inject(method = "renderStreamIndicator", at = @At("HEAD"), cancellable = true)
    private void vibe$freecamStream(float partialTicks, CallbackInfo ci) {
        if (FreecamModule.hideHudHook()) ci.cancel();
    }

    /** The camera owns the field of view while it is detached from the body. */
    @Inject(method = "getFOVModifier", at = @At("RETURN"), cancellable = true)
    private void vibe$freecamFov(float partialTicks, boolean useFOVSetting, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(FreecamModule.fovHook(cir.getReturnValue()));
    }

    /** Mouse look is routed so the detached camera turns without the body following. */
    @Redirect(
            method = "updateCameraAndRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setAngles(FF)V"),
            require = 0)
    private void vibe$mouseLook(EntityPlayerSP self, float yaw, float pitch) {
        FreecamModule.mouseLookHook(self, yaw, pitch);
    }

    /** Both the current and the previous pitch are sampled for the interpolation. */
    @Redirect(
            method = "orientCamera",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationPitch:F",
                    ordinal = 0),
            require = 0)
    private float vibe$cameraPitchRead(net.minecraft.entity.Entity entity) {
        return FreecamModule.pitchHook(entity, entity.rotationPitch);
    }

    @Redirect(
            method = "orientCamera",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;prevRotationPitch:F"),
            require = 0)
    private float vibe$cameraPrevPitch(net.minecraft.entity.Entity entity) {
        return FreecamModule.pitchHook(entity, entity.prevRotationPitch);
    }

    @Redirect(
            method = "renderWorldPass",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/client/settings/GameSettings;thirdPersonView:I"),
            require = 0)
    private int vibe$worldPerspective(GameSettings settings) {
        return FreecamModule.thirdPersonHook(settings.thirdPersonView);
    }

    @Redirect(
            method = "renderHand(FI)V",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/client/settings/GameSettings;thirdPersonView:I"),
            require = 0)
    private int vibe$handPerspective(GameSettings settings) {
        return FreecamModule.thirdPersonHook(settings.thirdPersonView);
    }

    /** The sky dome follows the detached camera, not the body it left behind. */
    @Redirect(
            method = "renderWorldPass",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"),
            require = 0)
    private void vibe$freecamSky(RenderGlobal renderer, float partialTicks, int pass) {
        FreecamModule.renderSkyHook(renderer, partialTicks, pass);
    }

    // ---------------------------------------------------------------- fake rotation

    /** Re-runs vanilla's raycast against the fake rotation so the crosshair matches the packet. */
    @Inject(method = "getMouseOver", at = @At("RETURN"))
    private void vibe$raycast(float partialTicks, CallbackInfo ci) {
        MoveFixModule.raycastHook(partialTicks);
    }
}
