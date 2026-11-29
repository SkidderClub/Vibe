package dev.vibe.mixin.client.multiplayer;

import dev.vibe.inventory.DropConfirmation;
import dev.vibe.inventory.HotbarSwitches;
import dev.vibe.module.impl.combat.AutoBuffModule;
import dev.vibe.module.impl.combat.CriticalsModule;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.module.impl.combat.PickenSwitchModule;
import dev.vibe.module.impl.meme.HypixelModule;
import dev.vibe.module.impl.world.FastBreakModule;
import dev.vibe.statistics.BlockBreakHooks;
import java.util.ArrayDeque;
import net.minecraft.block.Block;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Was: the window-click half of {@code AdjustTransformer}, the use-item half of
 * {@code RavenFeatureTransformer}, and all of {@code BlockBreakingTransformer}.
 *
 * <p>Accelerated progress and break accounting stay inside vanilla's tool-action sequence: the
 * delay read, the hardness step and the progress accumulate are replaced in place, so vanilla
 * keeps ownership of the dig state machine. The break token is per-controller because
 * {@code PlayerControllerMP} is a client singleton.
 */
@Mixin(PlayerControllerMP.class)
public abstract class PlayerControllerMPMixin {

    @Shadow
    private int blockHitDelay;

    @Shadow
    private float curBlockDamageMP;

    @Unique
    private Object vibe$breakToken;

    @Inject(method = "windowClick", at = @At("HEAD"), cancellable = true)
    private void vibe$dropConfirmation(int windowId, int slotId, int mouseButton, int mode,
            EntityPlayer player, CallbackInfoReturnable<ItemStack> cir) {
        if (!DropConfirmation.allowClick(windowId, slotId, mouseButton, mode, player)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "sendUseItem", at = @At("HEAD"), cancellable = true)
    private void vibe$auraUse(EntityPlayer player, World world, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (KillAuraModule.hypixelUseHook()) cir.setReturnValue(false);
    }

    // ------------------------------------------------------------------ block breaking

    /** The first {@code blockHitDelay} read feeds vanilla's "still cooling down" test. */
    @Redirect(
            method = "onPlayerDamageBlock",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, ordinal = 0,
                    target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;blockHitDelay:I"))
    private int vibe$breakDelay(PlayerControllerMP self, BlockPos pos, EnumFacing facing) {
        return FastBreakModule.delayHook(((PlayerControllerMPMixin) (Object) self).blockHitDelay, self, pos);
    }

    @Redirect(
            method = "onPlayerDamageBlock",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/block/Block;getPlayerRelativeBlockHardness(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;)F"))
    private float vibe$breakStep(Block block, EntityPlayer player, World world, BlockPos target,
            BlockPos pos, EnumFacing facing) {
        return FastBreakModule.stepHook(block.getPlayerRelativeBlockHardness(player, world, target), this, pos);
    }

    /** Only the accumulate site inside the dig loop advances progress; the resets stay vanilla. */
    @Redirect(
            method = "onPlayerDamageBlock",
            at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 0,
                    target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;curBlockDamageMP:F"))
    private void vibe$breakProgress(PlayerControllerMP self, float next, BlockPos pos, EnumFacing facing) {
        ((PlayerControllerMPMixin) (Object) self).curBlockDamageMP = FastBreakModule.progressHook(next, self, pos);
    }

    @Inject(method = "onPlayerDestroyBlock", at = @At("HEAD"))
    private void vibe$beginBreak(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$breakToken = BlockBreakHooks.begin(pos);
    }

    /** Vanilla reports whether the block actually broke; accounting reads that result. */
    @Inject(method = "onPlayerDestroyBlock", at = @At("RETURN"), cancellable = true)
    private void vibe$finishBreak(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(BlockBreakHooks.finish(cir.getReturnValue(), vibe$breakToken));
    }

    /**
     * Was the ToolSyncVisitor half of {@code MoveFixTransformer}: the slot that reaches the server
     * is the leased silent slot, while the renderer keeps showing the visible one.
     */
    @Redirect(
            method = "syncCurrentPlayItem",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.GETFIELD,
                    target = "Lnet/minecraft/entity/player/InventoryPlayer;currentItem:I"))
    private int vibe$serverSlot(net.minecraft.entity.player.InventoryPlayer inventory) {
        return HotbarSwitches.serverSlotHook(inventory.currentItem);
    }

    // ------------------------------------------------------------------ tool action scopes
    // Was: ToolActionTransformer. Every vanilla tool entry point opens a HotbarSwitches scope and
    // closes it on the way out, so the silent slot the modules borrow is released even when the
    // caller returns early. The transformer used a real try/finally; a throw out of these methods
    // would strand the scope, but none of them can actually throw (they only touch controller
    // state and enqueue a packet), so the HEAD/RETURN pair is equivalent in practice.
    //
    // The token is kept on a per-controller stack instead of a single field: onPlayerRightClick
    // can re-enter sendUseItem on some servers, and a flat field would unwind the depth twice.

    @Unique
    private final ArrayDeque<Integer> vibe$toolTokens = new ArrayDeque<Integer>();

    @Unique
    private void vibe$toolOpen() {
        vibe$toolTokens.push(HotbarSwitches.beginActionHook());
    }

    @Unique
    private void vibe$toolClose() {
        if (!vibe$toolTokens.isEmpty()) HotbarSwitches.endActionHook(vibe$toolTokens.pop());
    }

    /** The silent-slot stack is what vanilla must actually use, so the argument is replaced. */
    @ModifyVariable(method = "sendUseItem", at = @At("HEAD"), argsOnly = true, index = 3)
    private ItemStack vibe$useStack(ItemStack stack) {
        return HotbarSwitches.actionStack(stack);
    }

    @ModifyVariable(method = "onPlayerRightClick", at = @At("HEAD"), argsOnly = true, index = 3)
    private ItemStack vibe$placeStack(ItemStack stack) {
        return HotbarSwitches.actionStack(stack);
    }

    @Inject(method = "sendUseItem", at = @At("HEAD"))
    private void vibe$useOpen(EntityPlayer player, World world, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolOpen();
    }

    @Inject(method = "sendUseItem", at = @At("RETURN"))
    private void vibe$useClose(EntityPlayer player, World world, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolClose();
    }

    /** AutoBuff needs to know a use packet left the client before it can free the buff slot. */
    @Inject(
            method = "sendUseItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/NetHandlerPlayClient;addToSendQueue(Lnet/minecraft/network/Packet;)V",
                    shift = At.Shift.AFTER))
    private void vibe$useSent(EntityPlayer player, World world, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        AutoBuffModule.headUseSentHook();
    }

    @Inject(method = "onPlayerRightClick", at = @At("HEAD"))
    private void vibe$placeOpen(net.minecraft.client.entity.EntityPlayerSP player,
            net.minecraft.client.multiplayer.WorldClient world, ItemStack stack, BlockPos pos, EnumFacing facing,
            net.minecraft.util.Vec3 hitVec, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolOpen();
    }

    @Inject(method = "onPlayerRightClick", at = @At("RETURN"))
    private void vibe$placeClose(net.minecraft.client.entity.EntityPlayerSP player,
            net.minecraft.client.multiplayer.WorldClient world, ItemStack stack, BlockPos pos, EnumFacing facing,
            net.minecraft.util.Vec3 hitVec, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolClose();
    }

    @Inject(
            method = "onPlayerRightClick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/network/NetHandlerPlayClient;addToSendQueue(Lnet/minecraft/network/Packet;)V",
                    shift = At.Shift.AFTER))
    private void vibe$placeSent(net.minecraft.client.entity.EntityPlayerSP player,
            net.minecraft.client.multiplayer.WorldClient world, ItemStack stack, BlockPos pos, EnumFacing facing,
            net.minecraft.util.Vec3 hitVec, CallbackInfoReturnable<Boolean> cir) {
        AutoBuffModule.headUseSentHook();
    }

    @Inject(method = "clickBlock", at = @At("HEAD"))
    private void vibe$digOpen(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolOpen();
    }

    @Inject(method = "clickBlock", at = @At("RETURN"))
    private void vibe$digClose(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolClose();
    }

    @Inject(method = "onPlayerDamageBlock", at = @At("HEAD"))
    private void vibe$damageOpen(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolOpen();
    }

    @Inject(method = "onPlayerDamageBlock", at = @At("RETURN"))
    private void vibe$damageClose(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolClose();
    }

    @Inject(method = "onPlayerDestroyBlock", at = @At("HEAD"))
    private void vibe$destroyOpen(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolOpen();
    }

    @Inject(method = "onPlayerDestroyBlock", at = @At("RETURN"))
    private void vibe$destroyClose(BlockPos pos, EnumFacing facing, CallbackInfoReturnable<Boolean> cir) {
        vibe$toolClose();
    }

    // ------------------------------------------------------------------ attack sequence
    //
    // attackEntity is the only tool entry point with a void return, i.e. the only one that queues
    // a C09/C02 pair. The transformer used that shape to tell attacks apart from uses.

    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void vibe$attackOpen(EntityPlayer player, Entity target, CallbackInfo ci) {
        vibe$toolOpen();
    }

    /** Last possible instruction before vanilla syncs the slot and sends the attack packets. */
    @Inject(
            method = "attackEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;syncCurrentPlayItem()V"))
    private void vibe$attackPrepare(EntityPlayer player, Entity target, CallbackInfo ci) {
        CriticalsModule.attackHook(target);
        HypixelModule.beginAttackHook(target);
        PickenSwitchModule.beginAttackHook(target);
    }

    @Inject(method = "attackEntity", at = @At("RETURN"))
    private void vibe$attackClose(EntityPlayer player, Entity target, CallbackInfo ci) {
        KillAuraModule.multiAttackHook(player, target);
        PickenSwitchModule.endAttackHook(-1);
        HypixelModule.endAttackHook(-1);
        vibe$toolClose();
    }
}
