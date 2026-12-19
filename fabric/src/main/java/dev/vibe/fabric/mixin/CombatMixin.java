package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

final class CombatMixin {
    @Mixin(Player.class)
    abstract static class Reach {
        @Inject(method = "entityInteractionRange", at = @At("RETURN"), cancellable = true)
        private void vibe$entityReach(CallbackInfoReturnable<Double> cir) {
            if ((Object) this == Minecraft.getInstance().player) {
                double updated = VibeFabric.MODULES.combat.reachAndVelocity.entityReach(cir.getReturnValueD());
                if (updated != cir.getReturnValueD()) cir.setReturnValue(updated);
            }
        }

        @Inject(method = "blockInteractionRange", at = @At("RETURN"), cancellable = true)
        private void vibe$blockReach(CallbackInfoReturnable<Double> cir) {
            if ((Object) this == Minecraft.getInstance().player) {
                double updated = VibeFabric.MODULES.combat.reachAndVelocity.blockReach(cir.getReturnValueD());
                if (updated != cir.getReturnValueD()) cir.setReturnValue(updated);
            }
        }
    }

    @Mixin(MultiPlayerGameMode.class)
    abstract static class Attack {
        @Inject(method = "attack", at = @At("HEAD"))
        private void vibe$beforeAttack(Player player, Entity target, CallbackInfo ci) {
            var client = Minecraft.getInstance();
            if (player == client.player) VibeFabric.MODULES.combat.beforeAttack(client, target);
        }

        @Inject(method = "attack", at = @At("TAIL"))
        private void vibe$afterAttack(Player player, Entity target, CallbackInfo ci) {
            var client = Minecraft.getInstance();
            if (player == client.player) VibeFabric.MODULES.combat.onAttack(client, target);
        }
    }

    @Mixin(ClientPacketListener.class)
    abstract static class Velocity {
        @WrapMethod(method = "handleSetEntityMotion")
        private void vibe$filterVelocity(ClientboundSetEntityMotionPacket packet, Operation<Void> vanilla) {
            var client = Minecraft.getInstance();
            if (!client.isSameThread()) {
                vanilla.call(packet);
                return;
            }
            VibeFabric.MODULES.client.flagMonitor.motion(client, packet.id(), packet.movement());
            ClientboundSetEntityMotionPacket filtered = VibeFabric.MODULES.combat.reachAndVelocity.filterVelocity(client, packet);
            if (filtered != null) vanilla.call(filtered);
        }

        @WrapMethod(method = "handleExplosion")
        private void vibe$filterExplosion(ClientboundExplodePacket packet, Operation<Void> vanilla) {
            var client = Minecraft.getInstance();
            if (client.isSameThread() && VibeFabric.MODULES.combat.reachAndVelocity.cancelExplosion()) return;
            vanilla.call(packet);
        }
    }
}
