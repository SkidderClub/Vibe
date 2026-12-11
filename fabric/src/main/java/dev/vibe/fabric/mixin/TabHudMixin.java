package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
abstract class TabHudMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow public abstract void setVisible(boolean visible);
    @org.spongepowered.asm.mixin.gen.Invoker("extractContents")
    protected abstract void vibe$extractContents(GuiGraphicsExtractor graphics, int width, Scoreboard scoreboard, Objective objective);
    @Unique private boolean vibe$lastKey, vibe$locked;
    @Unique private float vibe$progress;
    @Unique private long vibe$lastFrame;
    @Unique private Scoreboard vibe$scoreboard;

    @ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
    private Component vibe$protectPlayerName(Component name) {
        return VibeFabric.MODULES.nameProtect.protect(minecraft, name);
    }

    @Inject(method = "reset", at = @At("RETURN"))
    private void vibe$resetMotion(CallbackInfo ci) {
        vibe$scoreboard = null;
        vibe$locked = vibe$lastKey = false;
        vibe$progress = 0;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vibe$customTab(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        var element = VibeFabric.HUD.tab;
        if (VibeFabric.HUD.islandTab() && minecraft.player != null && !(minecraft.gui.screen() instanceof dev.vibe.fabric.screen.HudEditor)) {
            setVisible(false);
            ci.cancel();
            return;
        }
        if (!HudOverlays.active(element)) return;
        var scoreboard = minecraft.level.getScoreboard();
        if (vibe$scoreboard != scoreboard) {
            vibe$scoreboard = scoreboard;
            vibe$locked = vibe$lastKey = false;
            vibe$progress = 0;
        }
        boolean down = minecraft.gui.screen() == null && minecraft.options.keyPlayerList.isDown();
        if (HudOverlays.toggleTab() && down && !vibe$lastKey) vibe$locked = !vibe$locked;
        if (!HudOverlays.toggleTab()) vibe$locked = false;
        vibe$lastKey = down;
        boolean opened = HudOverlays.toggleTab() ? vibe$locked : down;
        long now = System.nanoTime();
        float seconds = Math.min(.05f, (now - vibe$lastFrame) / 1e9f);
        vibe$lastFrame = now;
        float target = opened ? 1f : 0f;
        vibe$progress = HudOverlays.animateTab()
                ? vibe$progress + (target - vibe$progress) * (float)(1 - Math.exp(-seconds * 23)) : target;
        ci.cancel();
        setVisible(vibe$progress > .025f);
        if (vibe$progress <= .025f) return;
        graphics.nextStratum();
        HudOverlays.pushPosition(graphics, element, (graphics.guiWidth() - 168) / 2, 10);
        graphics.pose().translate(0, -7 * (1 - vibe$progress));
        try {
            vibe$extractContents(graphics, graphics.guiWidth(), scoreboard, scoreboard.getDisplayObjective(DisplaySlot.LIST));
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @WrapOperation(method = "extractContents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void vibe$tabGlass(GuiGraphicsExtractor graphics, int x, int y, int right, int bottom, int color, Operation<Void> original) {
        if (HudOverlays.active(VibeFabric.HUD.tab)) {
            HudOverlays.tabBackground(graphics, x, y, right - x, bottom - y, color != 0x80000000 && bottom - y <= 9);
        } else original.call(graphics, x, y, right, bottom, color);
    }
}
