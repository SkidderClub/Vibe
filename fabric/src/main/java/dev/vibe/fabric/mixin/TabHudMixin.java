package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import dev.vibe.fabric.screen.HudTab;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
abstract class TabHudMixin {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "getPlayerInfos", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;getListedOnlinePlayers()Ljava/util/Collection;"))
    private java.util.Collection<net.minecraft.client.multiplayer.PlayerInfo> vibe$filterTab(
            java.util.Collection<net.minecraft.client.multiplayer.PlayerInfo> players) {
        return dev.vibe.fabric.module.QualityOfLife.tab(players);
    }

    @Shadow @Final private Minecraft minecraft;
    @Shadow public abstract void setVisible(boolean visible);
    @Unique private boolean vibe$lastKey, vibe$locked;
    @Unique private float vibe$progress;
    @Unique private long vibe$lastFrame;
    @Unique private Object vibe$world;

    @ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
    private Component vibe$protectPlayerName(Component name) {
        return VibeFabric.MODULES.nameProtect.protect(minecraft, name);
    }

    @Inject(method = "reset", at = @At("RETURN"))
    private void vibe$resetMotion(CallbackInfo ci) {
        vibe$world = null;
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
        if (vibe$world != minecraft.level) {
            vibe$world = minecraft.level;
            vibe$locked = vibe$lastKey = false;
            vibe$progress = 0;
        }
        boolean down = minecraft.gui.screen() == null && minecraft.options.keyPlayerList.isDown();
        boolean toggle = HudTab.keyToggle();
        if (toggle && down && !vibe$lastKey) vibe$locked = !vibe$locked;
        if (!toggle) vibe$locked = false;
        vibe$lastKey = down;
        boolean opened = minecraft.gui.screen() == null && (toggle ? vibe$locked : down);
        long now = System.nanoTime();
        float seconds = Math.min(.05f, (now - vibe$lastFrame) / 1e9f);
        vibe$lastFrame = now;
        float target = opened ? 1f : 0f;
        vibe$progress += (target - vibe$progress) * (float)(1 - Math.exp(-seconds * 23));
        ci.cancel();
        setVisible(vibe$progress > .025f);
        if (vibe$progress <= .025f) return;
        graphics.nextStratum();
        HudTab.render(graphics, minecraft, vibe$progress);
    }
}
