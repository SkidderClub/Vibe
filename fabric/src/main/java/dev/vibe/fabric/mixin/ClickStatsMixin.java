package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.input.ClickStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class ClickStatsMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void vibe$recordGameClick(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (action != InputConstants.PRESS || client.player == null || client.gui.screen() != null
                || window == 0 || window != client.getWindow().handle()) return;
        if (client.options.keyAttack.matches(InputConstants.Type.MOUSE.getOrCreate(button.button()))) {
            VibeFabric.MODULES.combat.leftClicker.hitDebug.manualPress(client, "mouse");
        }
        if (button.isLeftMouse()) ClickStats.recordLeft();
        else if (button.isRightMouse()) ClickStats.recordRight();
    }
}
