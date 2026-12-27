package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.LocalHitDebug;
import dev.vibe.input.ClickStats;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

final class WorldModulesMixin {
    @Mixin(Minecraft.class)
    abstract static class Client {
        @Shadow private int rightClickDelay;

        private static final String VIBE_TITLE = "Vibe v" + net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer("vibe").orElseThrow().getMetadata().getVersion().getFriendlyString()
                + " | Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().id();

        @Inject(method = "createTitle", at = @At("HEAD"), cancellable = true)
        private void vibe$title(CallbackInfoReturnable<String> ci) { ci.setReturnValue(VIBE_TITLE); }

        @Inject(method = "renderFrame", at = @At("HEAD"), cancellable = true)
        private void vibe$screenshotFrame(boolean doTick, CallbackInfo ci) {
            if (doTick && VibeFabric.MODULES.combat.network.holdingScreenshotFrame((Minecraft)(Object)this)) ci.cancel();
        }

        @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "startAttack")
        private boolean vibe$toolAttack(Operation<Boolean> original) {
            return VibeFabric.MODULES.world.autoToolAndWater.withTool(() -> original.call());
        }

        /** A vanilla player can't click or change slots while the inventory is open. */
        @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
        private void vibe$blockSwapInputs(CallbackInfo ci) {
            if (!VibeFabric.MODULES.movement.elytraSwap.blocksInput()) return;
            var options = ((Minecraft)(Object)this).options;
            for (var key : options.keyHotbarSlots) while (key.consumeClick()) { }
            for (var key : new net.minecraft.client.KeyMapping[]{options.keyAttack, options.keyUse, options.keyDrop,
                    options.keySwapOffhand, options.keyInventory, options.keyPickItem}) while (key.consumeClick()) { }
            ci.cancel();
        }

        @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/Minecraft;startAttack()Z"))
        private boolean vibe$debugManualAttack(Minecraft client, Operation<Boolean> original) {
            if (VibeFabric.MODULES.areaMiner.markCorner(client)) return false;
            return VibeFabric.MODULES.combat.leftClicker.hitDebug.withInput(
                    client, LocalHitDebug.Input.MANUAL, () -> original.call(client));
        }

        @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "continueAttack")
        private void vibe$toolMining(boolean held, Operation<Void> original) {
            if (!held && VibeFabric.MODULES.ownsMining((Minecraft)(Object)this)) return;
            VibeFabric.MODULES.world.autoToolAndWater.withTool(() -> original.call(held));
        }

        @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
        private void vibe$manualAttack(CallbackInfoReturnable<Boolean> ci) {
            var client = (Minecraft)(Object)this;
            if (VibeFabric.MODULES.combat.shieldBreaker.busy()
                    && client.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                    && VibeFabric.MODULES.combat.shieldBreaker.handles(hit.getEntity())) {
                ci.setReturnValue(false);
                return;
            }
            if (VibeFabric.MODULES.girlfriend.hit((Minecraft)(Object)this)) ci.setReturnValue(false);
            else VibeFabric.MODULES.autoFish.manualAction();
        }

        @Inject(method = "startUseItem", at = @At("HEAD"))
        private void vibe$manualUse(CallbackInfo ci) { VibeFabric.MODULES.autoFish.manualAction(); }

        @Inject(method = "getTickTargetMillis", at = @At("RETURN"), cancellable = true)
        private void vibe$localTimer(float fallback, CallbackInfoReturnable<Float> callback) {
            Minecraft client = (Minecraft)(Object)this;
            var world = VibeFabric.MODULES.world;
            double speed = world.effectiveTimerSpeed();
            if (speed != 1.0 && client.player != null && client.level != null && client.player.level() == client.level)
                callback.setReturnValue((float)(callback.getReturnValueF() / speed));
        }

        @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;handleKeybinds()V"))
        private void vibe$fastPlace(CallbackInfo ci) {
            var client = (Minecraft)(Object)this;
            VibeFabric.MODULES.combat.shieldBreaker.tick(client);
            VibeFabric.MODULES.world.autoToolAndWater.tickAutoTool(client);
            int cooldown = VibeFabric.MODULES.world.placeCooldown((Minecraft)(Object)this, rightClickDelay);
            if (cooldown < rightClickDelay) {
                rightClickDelay = cooldown;
                ClickStats.recordRight();
            }
        }

        @Inject(method = "tick", at = @At("HEAD"))
        private void vibe$clearInactiveClicker(CallbackInfo ci) {
            var client = (Minecraft)(Object)this;
            var clicker = VibeFabric.MODULES.combat.leftClicker;
            clicker.updateHitDebug(client);
            clicker.observeSession(client);
            if (client.gui.screen() != null || client.player == null) {
                VibeFabric.MODULES.combat.shieldBreaker.tick(client);
                VibeFabric.MODULES.world.autoToolAndWater.tickAutoTool(client);
            }
            if (client.gui.screen() != null || client.player == null || !clicker.module.active())
                clicker.resetInput();
            if (client.gui.screen() != null || client.player == null)
                VibeFabric.MODULES.world.interactAura.tick(client, true);
            if (client.gui.screen() != null || client.player == null) {
                VibeFabric.MODULES.world.inputActions(client);
                VibeFabric.MODULES.combat.killAura.tick(client);
            }
        }

        @Inject(method = "tick", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/Minecraft;handleKeybinds()V", shift = At.Shift.AFTER))
        private void vibe$assistAttackInput(CallbackInfo ci) {
            var client = (Minecraft)(Object)this;
            VibeFabric.MODULES.combat.leftClicker.tick(client);
            VibeFabric.MODULES.world.inputActions(client);
            VibeFabric.MODULES.combat.killAura.tick(client);
            VibeFabric.MODULES.combat.surround.input(client);
            VibeFabric.MODULES.combat.crystalAura.input(client);
            VibeFabric.MODULES.combat.anchorAura.input(client);
            VibeFabric.MODULES.combat.surroundBreaker.input(client);
            VibeFabric.MODULES.builder.input(client);
            VibeFabric.MODULES.autoFarm.input(client);
            VibeFabric.MODULES.autoBreeder.input(client);
            VibeFabric.MODULES.animalHarvester.input(client);
            VibeFabric.MODULES.areaMiner.input(client);
            VibeFabric.MODULES.autoSeller.input(client);
            VibeFabric.MODULES.world.inventory.chestAura.input(client);
            VibeFabric.MODULES.world.interactAura.tick(client, rightClickDelay > 0);
        }

        @ModifyArg(method = "handleKeybinds", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
        private boolean vibe$assistMining(boolean manual) {
            if (VibeFabric.MODULES.areaMiner.blocksAttack((Minecraft)(Object)this)) return false;
            return VibeFabric.MODULES.combat.leftClicker.continueMining((Minecraft)(Object)this, manual);
        }

        @WrapOperation(method = "pauseIfInactive", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;pauseGame(Z)V"))
        private void vibe$automaticPause(Minecraft client, boolean pauseOnly, Operation<Void> pause) {
            if (!VibeFabric.MODULES.world.blockPause(client, false)) pause.call(client, pauseOnly);
        }
    }

    @Mixin(KeyboardHandler.class)
    abstract static class Keyboard {
        // GUI Move samples the physical key. Letting Space also reach the focused slot
        // switches vanilla to keyboard selection, hides the cursor and can pick up items.
        @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
        private void vibe$guiJump(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
            var client = Minecraft.getInstance();
            if (window == client.getWindow().handle() && VibeFabric.MODULES.guiMove.ownsJump(client, event)) ci.cancel();
        }

        @Inject(method = "keyPress", at = @At("HEAD"))
        private void vibe$debugAttackPress(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
            var client = Minecraft.getInstance();
            if (action == InputConstants.PRESS && window == client.getWindow().handle())
                VibeFabric.MODULES.client.chatterHotkey(client, dev.vibe.fabric.LegacyKeys.code(event.key()));
            if (action == InputConstants.PRESS && window == client.getWindow().handle()
                    && client.options.keyAttack.matches(event)) {
                VibeFabric.MODULES.combat.leftClicker.hitDebug.manualPress(client, "keyboard");
            }
        }

        @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
        private void vibe$phone(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
            var client = Minecraft.getInstance();
            if (client.player != null && client.gui.screen() == null && event.key() >= 0 && action != 0
                    && VibeFabric.MODULES.phone.handleKey(event.key(), action == 2)) ci.cancel();
        }

        @WrapOperation(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;pauseGame(Z)V"))
        private void vibe$manualPause(Minecraft client, boolean pauseOnly, Operation<Void> pause) {
            if (!VibeFabric.MODULES.world.blockPause(client, true)) pause.call(client, pauseOnly);
        }
    }

    @Mixin(LivingEntity.class)
    abstract static class JumpDelay {
        @Shadow private int noJumpDelay;

        @Inject(method = "aiStep", at = @At("HEAD"))
        private void vibe$noJumpDelay(CallbackInfo ci) {
            Minecraft client = Minecraft.getInstance();
            if ((Object)this == client.player && client.gui.screen() == null && VibeFabric.MODULES.noJumpDelay.active()) noJumpDelay = 0;
        }
    }
}
