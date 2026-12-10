package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.HudOverlays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class ScoreboardHudMixin {
    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void vibe$scoreboard(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        var hud = VibeFabric.HUD;
        if (!HudOverlays.active(hud.scoreboard())) return;
        hud.drawScoreboard(graphics, Minecraft.getInstance(), objective);
        ci.cancel();
    }
}
