package dev.vibe.mixin.client;

import dev.vibe.core.startup.GhostStartup;
import dev.vibe.core.startup.GhostWindowIcon;
import dev.vibe.inventory.HotbarSwitches;
import dev.vibe.module.impl.combat.AutoBuffModule;
import dev.vibe.module.impl.combat.AutoClickerModule;
import dev.vibe.module.impl.combat.KillAuraModule;
import dev.vibe.module.impl.meme.GirlfriendModule;
import dev.vibe.module.impl.meme.HypixelModule;
import dev.vibe.module.impl.movement.AntiAFKModule;
import dev.vibe.module.impl.movement.FlyModule;
import dev.vibe.module.impl.movement.FreecamModule;
import dev.vibe.module.impl.movement.MoveFixModule;
import dev.vibe.module.impl.world.BedAuraModule;
import dev.vibe.module.impl.world.NoEscMenuModule;
import dev.vibe.module.impl.world.ScaffoldModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.achievement.GuiAchievement;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.settings.GameSettings;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Was: {@code NoEscMenuTransformer}, {@code WorldLoadTransformer}, the Minecraft half of
 * {@code BrandingTransformer}, the right-click half of {@code RavenFeatureTransformer} and the
 * click half of {@code MemeAnimationTransformer}.
 *
 * <p>{@code runTick} and {@code clickMouse} are still wrapped by MoveFix's ASM chain
 * ({@code HotbarLogicTransformer} / {@code SilentMurderClickTransformer} / the input hooks), so
 * nothing here may close those scopes a second time.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {

    // ---------------------------------------------------------------- NoEscMenu

    @Inject(method = "displayInGameMenu", at = @At("HEAD"), cancellable = true)
    private void vibe$blockEscapeMenu(CallbackInfo ci) {
        if (NoEscMenuModule.blocksMenuHook()) ci.cancel();
    }

    /** Vanilla's own Escape handler calls this directly; the call is routed so it can be vetoed. */
    @Redirect(
            method = "runTick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;displayInGameMenu()V"))
    private void vibe$manualMenu(Minecraft self) {
        NoEscMenuModule.openManualHook(self);
    }

    // ------------------------------------------------------------------ silent slot
    //
    // Was: SilentMurderClickTransformer's clickMouse wrapper, the runTick half of
    // HotbarLogicTransformer, and the two HEAD vetoes that used to sit inside that wrapper. The
    // scope opens first and is unwound before any veto returns, so a suppressed click never leaves
    // the borrowed slot behind.

    @Unique
    private int vibe$silentClickToken = -1;

    @Inject(method = "clickMouse", at = @At("HEAD"), cancellable = true)
    private void vibe$clickHead(CallbackInfo ci) {
        vibe$silentClickToken = HypixelModule.beginClickHook();
        if (vibe$divertClick() || GirlfriendModule.hitHook()) {
            HypixelModule.endClickHook(vibe$silentClickToken);
            ci.cancel();
        }
    }

    @Inject(method = "clickMouse", at = @At("RETURN"))
    private void vibe$silentClickClose(CallbackInfo ci) {
        HypixelModule.endClickHook(vibe$silentClickToken);
    }

    /** The whole input burst for a tick is over once runTick returns. */
    @Inject(method = "runTick", at = @At("RETURN"))
    private void vibe$hotbarInputClose(CallbackInfo ci) {
        AutoBuffModule.finishInputHook();
        HotbarSwitches.finishInputHook();
    }

    // ---------------------------------------------------------------- input pipeline
    //
    // Was: the runTick half of MoveFixTransformer's InputVisitor and FreecamTransformer's click
    // guards. Vanilla reads the click state, dispatches attack/use, then samples the held item for
    // the equip animation; the scopes below bracket exactly that span.

    @Shadow
    private int leftClickCounter;

    @Inject(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/entity/EntityPlayerSP;isUsingItem()Z",
                    ordinal = 0))
    private void vibe$inputPrepare(CallbackInfo ci) {
        HotbarSwitches.beginInputHook();
        KillAuraModule.prepareInputHook();
        BedAuraModule.prepareInputHook();
        dev.vibe.module.impl.world.BedDefenderModule.prepareInputHook();
        AntiAFKModule.prepareClickHook();
    }

    @Inject(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/EntityRenderer;updateRenderer()V",
                    ordinal = 0))
    private void vibe$inputFinish(CallbackInfo ci) {
        ScaffoldModule.finishInputHook();
        BedAuraModule.finishInputHook();
        AutoBuffModule.finishInputHook();
        HotbarSwitches.finishInputHook();
    }

    /** The click cooldown is what aura and auto-clicker negotiate over. */
    @Redirect(
            method = "runTick",
            at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, target = "Lnet/minecraft/client/Minecraft;leftClickCounter:I"))
    private void vibe$runTickCounter(Minecraft self, int value) {
        this.leftClickCounter = KillAuraModule.guiClickCounterHook(value, this.leftClickCounter);
    }

    @Redirect(
            method = "runTick",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/gui/GuiScreen;allowUserInput:Z"))
    private boolean vibe$allowInput(GuiScreen screen) {
        return KillAuraModule.allowInputHook(screen.allowUserInput);
    }

    @Redirect(
            method = "clickMouse",
            at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, target = "Lnet/minecraft/client/Minecraft;leftClickCounter:I"))
    private void vibe$missSet(Minecraft self, int value) {
        this.leftClickCounter = AutoClickerModule.missCooldownHook(value);
    }

    @Redirect(
            method = "clickMouse",
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/Minecraft;leftClickCounter:I"))
    private int vibe$missGet(Minecraft self) {
        return AutoClickerModule.missCooldownHook(this.leftClickCounter);
    }

    /** Freecam or fly takes the click away from the body before vanilla acts on it. */
    @Unique
    private boolean vibe$divertClick() {
        return AntiAFKModule.bodyClickBlockingHook(FlyModule.blockClickHook(FreecamModule.cameraActiveHook()));
    }

    /**
     * A held dig loops in vanilla; a diverted camera click only releases the previous dig, so the
     * flag is cleared instead of the call being skipped.
     */
    @ModifyVariable(method = "sendClickBlockToController", at = @At("HEAD"), argsOnly = true, index = 1)
    private boolean vibe$freecamDig(boolean held) {
        return vibe$divertClick() ? false : held;
    }

    // ---------------------------------------------------------------- freecam HUD

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "FIELD",
                    opcode = Opcodes.PUTFIELD,
                    target = "Lnet/minecraft/client/settings/GameSettings;thirdPersonView:I"),
            require = 0)
    private void vibe$perspective(GameSettings settings, int value) {
        settings.thirdPersonView = FreecamModule.perspectiveChangeHook(value);
    }

    /** The F3 profiler pie chart renders outside GuiIngame's overlay events. */
    @Inject(method = "displayDebugInfo", at = @At("HEAD"), cancellable = true)
    private void vibe$freecamDebug(long debugTime, CallbackInfo ci) {
        if (FreecamModule.hideHudHook()) ci.cancel();
    }

    @Redirect(
            method = "runGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/achievement/GuiAchievement;updateAchievementWindow()V"),
            require = 0)
    private void vibe$achievementHud(GuiAchievement overlay) {
        FreecamModule.achievementHudHook(overlay);
    }

    @Inject(method = "rightClickMouse", at = @At("HEAD"), cancellable = true)
    private void vibe$auraRightClick(CallbackInfo ci) {
        if (FlyModule.blockClickHook(FreecamModule.cameraActiveHook()) || KillAuraModule.hypixelRightClickHook()
                || MoveFixModule.cancelStaleBlockClick()) ci.cancel();
        else dev.vibe.module.impl.world.InventoryManagerModule.beforeUseInput();
    }

    // ---------------------------------------------------------------- WorldLoad

    /* Java 8 may stop all threads for a full collection here, even with plenty of free heap. */
    @Redirect(
            method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V"),
            require = 0)
    private void vibe$skipGc1() { }

    @Redirect(
            method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V"),
            require = 0)
    private void vibe$skipGc2() { }

    @Redirect(
            method = "launchIntegratedServer",
            at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V"),
            require = 0)
    private void vibe$skipGc3() { }

    // ---------------------------------------------------------------- Branding

    @Inject(method = "startGame", at = @At("HEAD"))
    private void vibe$ghostStartupBegin(CallbackInfo ci) {
        GhostStartup.begin();
    }

    @Inject(method = "startGame", at = @At("RETURN"))
    private void vibe$ghostStartupEnd(CallbackInfo ci) {
        GhostStartup.finish();
    }

    @Inject(method = "setWindowIcon", at = @At("HEAD"), cancellable = true)
    private void vibe$ghostIcon(CallbackInfo ci) {
        if (GhostWindowIcon.apply()) ci.cancel();
    }

    @Inject(method = "drawSplashScreen", at = @At("HEAD"), cancellable = true)
    private void vibe$ghostSplash(TextureManager textureManager, CallbackInfo ci) {
        if (GhostStartup.drawVanilla()) ci.cancel();
    }
}
