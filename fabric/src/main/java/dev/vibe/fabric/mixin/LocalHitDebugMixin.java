package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

final class LocalHitDebugMixin {
    @Mixin(LivingEntity.class)
    interface HealthAccessor {
        @Accessor("DATA_HEALTH_ID")
        static EntityDataAccessor<Float> vibe$healthAccessor() { throw new AssertionError(); }
    }

    @Mixin(ClientPacketListener.class)
    abstract static class Packets {
        @Inject(method = "handleSetEntityData", at = @At("RETURN"))
        private void vibe$debugHealth(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
            int healthId = HealthAccessor.vibe$healthAccessor().id();
            for (var entry : packet.packedItems()) {
                if (entry.id() == healthId && entry.value() instanceof Float hp) {
                    VibeFabric.MODULES.combat.leftClicker.hitDebug.reportedHealth(Minecraft.getInstance(), packet.id(), hp);
                    return;
                }
            }
        }

        @Inject(method = "handleDamageEvent", at = @At("RETURN"))
        private void vibe$debugDamage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
            VibeFabric.MODULES.combat.leftClicker.hitDebug.remoteDamage(Minecraft.getInstance(), packet.entityId(),
                    packet.sourceCauseId(), packet.sourceDirectId());
        }

        @Inject(method = "handleAnimate", at = @At("RETURN"))
        private void vibe$debugCritical(ClientboundAnimatePacket packet, CallbackInfo ci) {
            if (packet.getAction() == ClientboundAnimatePacket.CRITICAL_HIT) {
                VibeFabric.MODULES.combat.leftClicker.hitDebug.remoteCritical(Minecraft.getInstance(), packet.getId());
            }
        }
    }

    @Mixin(ServerGamePacketListenerImpl.class)
    abstract static class Attack {
        @WrapOperation(method = "handleAttack", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/server/level/ServerPlayer;attack(Lnet/minecraft/world/entity/Entity;)V"))
        private void vibe$debugServerAttack(ServerPlayer player, Entity target, Operation<Void> vanilla) {
            VibeFabric.MODULES.combat.leftClicker.hitDebug.serverAttack(player, target, () -> vanilla.call(player, target));
        }
    }

    @Mixin(ServerPlayer.class)
    abstract static class Critical {
        @Inject(method = "crit", at = @At("HEAD"))
        private void vibe$debugCritical(Entity target, CallbackInfo ci) {
            VibeFabric.MODULES.combat.leftClicker.hitDebug.critical((ServerPlayer)(Object)this, target);
        }
    }
}
