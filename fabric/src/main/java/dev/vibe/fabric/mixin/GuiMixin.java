package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.AprilColorQuiz;
import dev.vibe.fabric.screen.VibeHome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
abstract class GuiMixin {
    @Shadow @Final private Minecraft minecraft;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen vibe$title(Screen screen) {
        if (minecraft.isDemo()) return screen;
        if ((screen == null && minecraft.level == null) || (screen != null && screen.getClass() == TitleScreen.class)) {
            return AprilColorQuiz.title();
        }
        if (screen != null && screen.getClass() == net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class) {
            Screen parent = ((MultiplayerParent) screen).vibe$parent();
            if (parent instanceof VibeHome) return new dev.vibe.fabric.screen.VibeMultiplayer(parent);
        }
        return screen;
    }
}
