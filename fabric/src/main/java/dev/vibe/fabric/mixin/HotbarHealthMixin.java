package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.HotbarSwitches;
import dev.vibe.fabric.screen.HudOverlays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HotbarHealthMixin {
    @Inject(method = "extractItemHotbar", at = @At("RETURN"))
    private void vibe$slotHighlight(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        var highlight = HotbarSwitches.highlight(net.minecraft.client.Minecraft.getInstance());
        if (highlight == null) return;
        int x = graphics.guiWidth() / 2 - 90 + highlight.slot() * 20, y = graphics.guiHeight() - 21;
        graphics.outline(x, y, 20, 20, highlight.color());
    }
    @WrapMethod(method = "extractItemHotbar")
    private void vibe$moveHotbar(GuiGraphicsExtractor graphics, Operation<Void> original) {
        var element = VibeFabric.HUD.hotbar;
        if (!HudOverlays.active(element)) {
            original.call(graphics);
            return;
        }
        HudOverlays.pushPosition(graphics, element, graphics.guiWidth() / 2 - 91, graphics.guiHeight() - 22);
        try { original.call(graphics); } finally { graphics.pose().popMatrix(); }
    }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void vibe$hotbarStyle(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite,
                                  int x, int y, int width, int height, Operation<Void> original) {
        var element = VibeFabric.HUD.hotbar;
        if (HudOverlays.active(element) && !element.theme().equals("Minecraft") && sprite.getPath().startsWith("hud/hotbar")
                && !sprite.getPath().contains("attack_indicator")) {
            HudOverlays.hotbarLayer(graphics, x, y, width, height, sprite.getPath().endsWith("selection"));
        } else original.call(graphics, pipeline, sprite, x, y, width, height);
    }

    @WrapMethod(method = "extractPlayerHealth")
    private void vibe$moveHealth(GuiGraphicsExtractor graphics, Operation<Void> original) {
        var element = VibeFabric.HUD.health;
        if (!HudOverlays.active(element)) {
            original.call(graphics);
            return;
        }
        HudOverlays.pushPosition(graphics, element, graphics.guiWidth() / 2 - 91, graphics.guiHeight() - 49);
        try { original.call(graphics); } finally { graphics.pose().popMatrix(); }
    }

    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void vibe$fortniteHealth(GuiGraphicsExtractor graphics, Player player, int x, int y, int rowHeight,
                                     int regeneration, float maxHealth, int lastHealth, int health, int absorption,
                                     boolean blink, CallbackInfo ci) {
        var element = VibeFabric.HUD.health;
        if (!HudOverlays.active(element)) return;
        if (element.theme().equals("Fancy")) {
            int rows = Math.max(1, (int)Math.ceil((maxHealth + absorption) / 20));
            HudOverlays.fancyHealth(graphics, x, y, 81, rows);
        }
        if (element.theme().equals("Fortnite")) {
            HudOverlays.fortniteHealth(graphics, x, y, player.getHealth(), maxHealth, player.getAbsorptionAmount(),
                    player.getFoodData().getFoodLevel());
            ci.cancel();
        }
    }

    @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
    private void vibe$hideFortniteFood(GuiGraphicsExtractor graphics, Player player, int y, int x, CallbackInfo ci) {
        var element = VibeFabric.HUD.health;
        if (!HudOverlays.active(element)) return;
        if (element.theme().equals("Fortnite")) ci.cancel();
        if (element.theme().equals("Fancy")) HudOverlays.fancyHealth(graphics, x - 81, y, 81, 1);
    }

    @WrapOperation(method = {"extractHeart", "extractFood"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void vibe$recolor(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite,
                              int x, int y, int width, int height, Operation<Void> original) {
        var element = VibeFabric.HUD.health;
        if (HudOverlays.active(element) && element.theme().equals("Recolor")) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height, HudOverlays.healthTint(sprite));
        } else original.call(graphics, pipeline, sprite, x, y, width, height);
    }
}
