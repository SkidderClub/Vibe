package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.HotbarSwitches;
import dev.vibe.fabric.screen.HudHealth;
import dev.vibe.fabric.screen.HudHotbar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.gui.contextualbar.JumpableVehicleBar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HotbarHealthMixin {
    @Shadow private int toolHighlightTimer;

    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void vibe$slotHighlight(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (HudHotbar.active()) return;
        VibeFabric.MODULES.client.dropConfirmation.drawHotbar(graphics, graphics.guiWidth() / 2 - 90,
                graphics.guiHeight() - 21, 20, 20);
        var highlight = HotbarSwitches.highlight(net.minecraft.client.Minecraft.getInstance());
        if (highlight == null) return;
        int x = graphics.guiWidth() / 2 - 90 + highlight.slot() * 20, y = graphics.guiHeight() - 21;
        graphics.outline(x, y, 20, 20, highlight.color());
    }
    @WrapMethod(method = "extractItemHotbar")
    private void vibe$customHotbar(GuiGraphicsExtractor graphics, Operation<Void> original) {
        if (HudHotbar.active() && Minecraft.getInstance().getCameraEntity() instanceof Player player)
            HudHotbar.render(graphics, player, toolHighlightTimer);
        else original.call(graphics);
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void vibe$hideVanillaSelectedName(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (HudHotbar.active()) ci.cancel();
    }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
    private boolean vibe$showVanillaExperienceLevel(GuiGraphicsExtractor graphics, Font font, int level) { return !HudHotbar.active(); }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private boolean vibe$showVanillaBarBackground(ContextualBar bar, GuiGraphicsExtractor graphics) { return vibe$showBar(bar); }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private boolean vibe$showVanillaBar(ContextualBar bar, GuiGraphicsExtractor graphics) { return vibe$showBar(bar); }

    @org.spongepowered.asm.mixin.Unique
    private static boolean vibe$showBar(ContextualBar bar) {
        return !HudHotbar.active() || !(bar instanceof ExperienceBar || bar instanceof JumpableVehicleBar);
    }

    @WrapMethod(method = "extractPlayerHealth")
    private void vibe$customHealth(GuiGraphicsExtractor graphics, Operation<Void> original) {
        original.call(graphics);
        if (HudHealth.active() && Minecraft.getInstance().getCameraEntity() instanceof Player player)
            HudHealth.render(graphics, player);
    }

    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void vibe$hideVanillaHearts(GuiGraphicsExtractor graphics, Player player, int x, int y, int rowHeight,
                                     int regeneration, float maxHealth, int lastHealth, int health, int absorption,
                                     boolean blink, CallbackInfo ci) {
        if (HudHealth.active()) ci.cancel();
    }

    @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
    private void vibe$hideVanillaFood(GuiGraphicsExtractor graphics, Player player, int y, int x, CallbackInfo ci) {
        if (HudHealth.active()) ci.cancel();
    }

    @Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
    private static void vibe$hideVanillaArmor(GuiGraphicsExtractor graphics, Player player, int x, int y, int rows, int spacing, CallbackInfo ci) {
        if (HudHealth.active()) ci.cancel();
    }
}
