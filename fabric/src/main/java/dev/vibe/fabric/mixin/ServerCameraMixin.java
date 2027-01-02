package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.hud.ServerTickRate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ServerCameraMixin {
    @Inject(method = "handleSetTime", at = @At("RETURN"))
    private void vibe$serverTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            ServerTickRate.observe(this, packet.gameTime(), System.nanoTime() / 1_000_000L,
                    level.tickRateManager().tickrate());
        }
    }
    @Inject(method = "setTitleText", at = @At("HEAD"))
    private void vibe$phaseTitle(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (packet.text() != null) {
            String plain = packet.text().getString();
            VibeFabric.MODULES.movement.phase.onTitleText(plain);
            VibeFabric.MODULES.client.onTitleMessage(Minecraft.getInstance(), plain);
        }
    }

    @Inject(method = "setSubtitleText", at = @At("HEAD"))
    private void vibe$chatterSubtitle(net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread())
            VibeFabric.MODULES.client.onSubtitleMessage(Minecraft.getInstance(), packet.text().getString());
    }

    @Inject(method = "handleSystemChat", at = @At("HEAD"))
    private void vibe$phaseChat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (!packet.overlay() && packet.content() != null) {
            String plain = packet.content().getString();
            VibeFabric.MODULES.movement.phase.onSystemChat(plain);
            VibeFabric.MODULES.client.onChatMessage(Minecraft.getInstance(), plain);
        }
    }

    @WrapMethod(method = "handleMovePlayer")
    private void vibe$keepCamera(ClientboundPlayerPositionPacket packet, Operation<Void> vanilla) {
        var client = Minecraft.getInstance();
        if (client.isSameThread()) {
            VibeFabric.MODULES.movement.phase.onServerCorrection();
            VibeFabric.MODULES.movement.step.correction();
            VibeFabric.MODULES.world.scaffoldAndBlockIn.onCorrection();
            VibeFabric.MODULES.client.border.correction();
            VibeFabric.MODULES.client.observePositionCorrection(client, packet);
        }
        vibe$keepCamera(() -> vanilla.call(packet));
    }

    @WrapMethod(method = "handleRotatePlayer")
    private void vibe$keepCameraOnRotation(ClientboundPlayerRotationPacket packet, Operation<Void> vanilla) {
        vibe$keepCamera(() -> vanilla.call(packet));
    }

    @Unique
    private void vibe$keepCamera(Runnable vanilla) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (!client.isSameThread() || player == null || !VibeFabric.MODULES.noRotateSet.active()) {
            vanilla.run();
            return;
        }
        float yaw = player.getYRot(), pitch = player.getXRot();
        float oldYaw = player.yRotO, oldPitch = player.xRotO;
        vanilla.run();
        if (client.player == player) {
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.yRotO = oldYaw;
            player.xRotO = oldPitch;
        }
    }
}
