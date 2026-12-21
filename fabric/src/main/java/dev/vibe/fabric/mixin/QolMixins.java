package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.QualityOfLife;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

final class QolMixins {
    @Mixin(ClientLevel.class)
    abstract static class Markers {
        @ModifyReturnValue(method = "getMarkerParticleTarget", at = @At("RETURN"))
        private Block vibe$barriers(Block original) {
            return original == null && VibeFabric.MODULES.client.qolActive("Visible Barriers") ? Blocks.BARRIER : original;
        }
    }

    @Mixin(LocalPlayer.class)
    abstract static class Portal {
        @ModifyExpressionValue(method = "handlePortalTransitionEffect", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/gui/screens/Screen;isAllowedInPortal()Z"))
        private boolean vibe$keepScreen(boolean allowed) {
            return allowed || VibeFabric.MODULES.client.qolActive("Portal Screens");
        }
    }

    @Mixin(LivingEntityRenderer.class)
    abstract static class Models {
        @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
                at = @At("TAIL"))
        private void vibe$translucent(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
            if (state.isInvisible && VibeFabric.MODULES.client.qolActive("AntiInvisibility"))
                state.isInvisibleToPlayer = false;
        }

        @ModifyConstant(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
                constant = @Constant(intValue = 0x26ffffff))
        private int vibe$invisibleTint(int original) {
            var settings = VibeFabric.MODULES.client;
            return settings.qolActive("AntiInvisibility") ? settings.qolInvisibleAlpha.number() << 24 | 0xffffff : original;
        }
    }

    @Mixin(ClientPacketListener.class)
    abstract static class Safety {
        @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
        private void vibe$checkPosition(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
            if (!QualityOfLife.valid(packet.change()) && VibeFabric.MODULES.client.qolActive("AntiCrash")) ci.cancel();
        }

        @Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
        private void vibe$checkParticles(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
            if (!QualityOfLife.valid(packet) && VibeFabric.MODULES.client.qolActive("AntiCrash")) ci.cancel();
        }
    }

    @Mixin(MultiPlayerGameMode.class)
    abstract static class Drop {
        @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
        private void vibe$confirmDrop(LocalPlayer player, boolean all, CallbackInfo ci) {
            if (!VibeFabric.MODULES.client.dropConfirmation.allow(player, null, all)) ci.cancel();
        }
    }
}
