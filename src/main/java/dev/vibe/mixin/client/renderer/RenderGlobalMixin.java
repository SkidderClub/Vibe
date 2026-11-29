package dev.vibe.mixin.client.renderer;

import dev.vibe.ambience.AmbienceRenderer;
import dev.vibe.module.impl.movement.FreecamModule;
import dev.vibe.ui.render.esp.ChamsRenderer;
import net.minecraft.client.renderer.ChunkRenderContainer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: {@code AmbienceSkyTransformer}.
 *
 * <p>Vanilla draws the sun and moon through the shared {@link Tessellator}; the two draws are
 * routed to the ambience renderer by their call sites, which sit next to the constant that
 * selects the celestial texture. Forge's sky handlers are untouched.
 *
 * <p>{@code renderSky} issues four {@code draw()} calls: sky colour, sun, moon, and the star
 * field. The sun is therefore ordinal 1 and the moon ordinal 2 - the only two that directly
 * follow the {@code locationSunPng} / {@code locationMoonPhasesPng} constants.
 */
@Mixin(RenderGlobal.class)
public abstract class RenderGlobalMixin {

    @Redirect(
            method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 1))
    private void vibe$drawSun(Tessellator tessellator, float partialTicks, int pass) {
        AmbienceRenderer.drawSun(tessellator, partialTicks);
    }

    @Redirect(
            method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 2))
    private void vibe$drawMoon(Tessellator tessellator, float partialTicks, int pass) {
        AmbienceRenderer.drawMoon(tessellator, partialTicks);
    }

    /**
     * Was the {@code renderEntities} scope of {@code ChamsTransformer}.
     *
     * <p>The transformer wrapped the method in a real try/finally. {@code endWorld} is idempotent
     * ({@code worldDepth = max(0, depth - 1)}) and {@code beginWorld} restarts the scope, so a frame
     * lost to an exception is repaired by the next one instead of leaking state forever.
     */
    @Inject(method = "renderEntities", at = @At("HEAD"))
    private void vibe$chamsBegin(Entity renderViewEntity, ICamera camera, float partialTicks,
            CallbackInfo ci) {
        ChamsRenderer.beginWorld();
    }

    @Inject(method = "renderEntities", at = @At("RETURN"))
    private void vibe$chamsEnd(Entity renderViewEntity, ICamera camera, float partialTicks,
            CallbackInfo ci) {
        ChamsRenderer.endWorld();
    }

    // ---------------------------------------------------------------- Freecam terrain origin
    //
    // Was: FreecamTransformer's RenderGlobal half. The transformer rewrote every read of the
    // view entity's position, chunk coordinates and third-person mode inside the frustum and
    // chunk pipeline, plus the terrain origin handed to ChunkRenderContainer.

    @Redirect(
            method = "renderEntities",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/client/settings/GameSettings;thirdPersonView:I"),
            require = 0)
    private int vibe$entityPerspective(GameSettings settings) {
        return FreecamModule.thirdPersonHook(settings.thirdPersonView);
    }

    @Redirect(
            method = "getViewVector",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationYaw:F",
                    ordinal = 0),
            require = 0)
    private float vibe$viewYaw(Entity entity) {
        return FreecamModule.yawHook(entity, entity.rotationYaw);
    }

    @Redirect(
            method = "getViewVector",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/Entity;rotationPitch:F",
                    ordinal = 0),
            require = 0)
    private float vibe$viewPitch(Entity entity) {
        return FreecamModule.pitchHook(entity, entity.rotationPitch);
    }

    @Redirect(
            method = "setupTerrain",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ChunkRenderContainer;initialize(DDD)V"),
            require = 0)
    private void vibe$terrainOrigin(ChunkRenderContainer container, double x, double y, double z) {
        FreecamModule.terrainOriginHook(container, x, y, z);
    }

    // ---------------------------------------------------------------- Freecam position reads
    //
    // setupTerrain samples the view entity's current, previous and last-tick position once each,
    // then its chunk coordinates. Each field therefore needs exactly one redirect.

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;posX:D"),
            require = 0)
    private double vibe$terrainPosX(Entity entity) {
        return FreecamModule.terrainXHook(entity, entity.posX);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;lastTickPosX:D"),
            require = 0)
    private double vibe$terrainLastX(Entity entity) {
        return FreecamModule.terrainXHook(entity, entity.lastTickPosX);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;posY:D"),
            require = 0)
    private double vibe$terrainPosY(Entity entity) {
        return FreecamModule.terrainYHook(entity, entity.posY);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;lastTickPosY:D"),
            require = 0)
    private double vibe$terrainLastY(Entity entity) {
        return FreecamModule.terrainYHook(entity, entity.lastTickPosY);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;posZ:D"),
            require = 0)
    private double vibe$terrainPosZ(Entity entity) {
        return FreecamModule.terrainZHook(entity, entity.posZ);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;lastTickPosZ:D"),
            require = 0)
    private double vibe$terrainLastZ(Entity entity) {
        return FreecamModule.terrainZHook(entity, entity.lastTickPosZ);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;chunkCoordX:I"),
            require = 0)
    private int vibe$terrainChunkX(Entity entity) {
        return FreecamModule.terrainChunkXHook(entity, entity.chunkCoordX);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;chunkCoordY:I"),
            require = 0)
    private int vibe$terrainChunkY(Entity entity) {
        return FreecamModule.terrainChunkYHook(entity, entity.chunkCoordY);
    }

    @Redirect(method = "setupTerrain",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/entity/Entity;chunkCoordZ:I"),
            require = 0)
    private int vibe$terrainChunkZ(Entity entity) {
        return FreecamModule.terrainChunkZHook(entity, entity.chunkCoordZ);
    }
}
