package dev.vibe.mixin.client.entity;

import dev.vibe.inventory.DropConfirmation;
import dev.vibe.inventory.HotbarSwitches;
import dev.vibe.miniblox.MinibloxProtocol;
import dev.vibe.module.impl.client.QolModule;
import dev.vibe.module.impl.client.ShopSaverModule;
import dev.vibe.module.impl.movement.FreecamModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.movement.PhaseModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import dev.vibe.movement.RewoundHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.network.Packet;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovementInput;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: the player half of {@code PhaseTransformer}, {@code ShopSaverTransformer} and
 * {@code AdjustTransformer}. All three patches are pure pre-mutation vetoes.
 */
@Mixin(EntityPlayerSP.class)
public abstract class EntityPlayerSPMixin {

    /** Vanilla's block push-out is what makes phasing stutter, so it is vetoed before it runs. */
    @Inject(method = "pushOutOfBlocks", at = @At("HEAD"), cancellable = true)
    private void vibe$cancelPush(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (PhaseModule.cancelPush(this)) cir.setReturnValue(false);
    }

    /** A local dismissal is intercepted; a server close packet never reaches this method. */
    @Inject(method = "closeScreen", at = @At("HEAD"), cancellable = true)
    private void vibe$keepShopScreen(CallbackInfo ci) {
        if (ShopSaverModule.hideHook(this)) ci.cancel();
    }

    @Inject(method = "dropOneItem", at = @At("HEAD"), cancellable = true)
    private void vibe$dropConfirmation(boolean all, CallbackInfoReturnable<EntityItem> cir) {
        if (!DropConfirmation.allowDrop(this, all)) cir.setReturnValue(null);
    }

    @Redirect(method = "onLivingUpdate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;displayGuiScreen(Lnet/minecraft/client/gui/GuiScreen;)V"))
    private void vibe$portalScreen(Minecraft client, GuiScreen screen) {
        QolModule.portalScreen(client, screen);
    }

    // ------------------------------------------------------------------ hotbar scope
    //
    // Was: HotbarLogicTransformer's player half. The local player's own tick owns the silent slot
    // from the first statement to the last, exactly as the transformer's try/finally did.

    @Unique
    private int vibe$hotbarPlayerToken = -1;

    @Inject(method = "onUpdate", at = @At("HEAD"))
    private void vibe$hotbarPlayerOpen(CallbackInfo ci) {
        vibe$hotbarPlayerToken = HotbarSwitches.beginPlayerHook(this);
    }

    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void vibe$hotbarPlayerClose(CallbackInfo ci) {
        HotbarSwitches.endActionHook(vibe$hotbarPlayerToken);
    }

    // ------------------------------------------------------------------ walking sequence
    //
    // Was: the EntityPlayerSP half of MoveFixTransformer (packet-rotation scope) and all of
    // RewoundTransformer's walking hooks. The transformer wrapped the method in try/finally; the
    // scope is closed on the single RETURN, which is where vanilla leaves the method in practice.

    @Inject(method = "onUpdateWalkingPlayer", at = @At("HEAD"))
    private void vibe$walkOpen(CallbackInfo ci) {
        RewoundHooks.beforeWalking(this);
        MoveFixModule.beginPacketRotationHook(this);
        MinibloxProtocol.captureHook(this);
    }

    @Inject(method = "onUpdateWalkingPlayer", at = @At("RETURN"))
    private void vibe$walkClose(CallbackInfo ci) {
        MoveFixModule.endPacketRotationHook(this);
        RewoundHooks.afterWalking(this);
    }

    /** Rewound's ground-plane override: the walking packet reports the injected standing height. */
    @Redirect(
            method = "onUpdateWalkingPlayer",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/util/AxisAlignedBB;minY:D"),
            require = 0)
    private double vibe$walkY(AxisAlignedBB box) {
        return RewoundHooks.walkingY(box.minY);
    }

    @Redirect(
            method = "onUpdateWalkingPlayer",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/entity/EntityPlayerSP;onGround:Z"))
    private boolean vibe$walkGround(EntityPlayerSP self) {
        return RewoundHooks.ground(self, self.onGround);
    }

    /**
     * Every outbound walking packet is inspected for the critical-hit ground flag.
     *
     * <p>The transformer duplicated the packet on the stack before the call; a redirect has to
     * re-issue the call instead, since it takes the packet off the stack.
     */
    @Redirect(
            method = "onUpdateWalkingPlayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/NetHandlerPlayClient;addToSendQueue(Lnet/minecraft/network/Packet;)V"))
    private void vibe$trackWalking(NetHandlerPlayClient self, Packet packet) {
        RewoundHooks.trackWalkingPacket(packet, this);
        self.addToSendQueue(packet);
    }

    @Inject(
            method = "onUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/entity/AbstractClientPlayer;onUpdate()V",
                    shift = At.Shift.BEFORE))
    private void vibe$rewoundPreUpdate(CallbackInfo ci) {
        RewoundHooks.preUpdate(this);
    }

    // ------------------------------------------------------------------ living update
    //
    // Was: MoveFixTransformer's SprintVisitor and FreecamTransformer's input hook.

    @Inject(
            method = "onLivingUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/entity/AbstractClientPlayer;onLivingUpdate()V",
                    shift = At.Shift.BEFORE))
    private void vibe$nativeSprint(CallbackInfo ci) {
        ScaffoldModule.nativeSprintHook(this);
    }

    /** Only the first read - vanilla's own sprint test - is rewritten. */
    @Redirect(
            method = "onLivingUpdate",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/util/MovementInput;moveForward:F",
                    ordinal = 0))
    private float vibe$sprintForward(MovementInput input) {
        return MoveFixModule.sprintForwardHook(input.moveForward, this);
    }

    /** After vanilla samples the keyboard, freecam can rewrite what the body will do. */
    @Inject(
            method = "onLivingUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/MovementInput;updatePlayerMoveState()V",
                    shift = At.Shift.AFTER))
    private void vibe$freecamInput(CallbackInfo ci) {
        FreecamModule.movementInputHook(this);
    }
}
