package dev.vibe.mixin.client.multiplayer;

import dev.vibe.module.impl.client.QolModule;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: {@code WorldClientEntityTransformer}.
 *
 * <p>{@code Entity.hashCode()} is its network id, so the id has to be final before the entity joins
 * {@code entityList}; otherwise {@code removeEntity} looks in the old bucket and misses it. Vanilla
 * assigns the id right after the insert, so assigning it at HEAD is the same edit without moving
 * instructions around.
 */
@Mixin(WorldClient.class)
public abstract class WorldClientMixin {

    @Inject(method = "addEntityToWorld", at = @At("HEAD"))
    private void vibe$assignIdBeforeTracking(int entityId, Entity entity, CallbackInfo ci) {
        if (entity != null) entity.setEntityId(entityId);
    }

    /** Local 7 holds "the held item is a barrier"; the barrier-particle toggle ORs into it. */
    @ModifyVariable(method = "doVoidFogParticles", at = @At("STORE"), index = 7)
    private boolean vibe$barrierParticles(boolean vanilla) {
        return QolModule.barrierParticles(vanilla);
    }
}
