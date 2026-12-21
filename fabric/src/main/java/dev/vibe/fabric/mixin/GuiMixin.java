package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import dev.vibe.fabric.easter.FabricEasterEggs;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.screen.AprilColorQuiz;
import dev.vibe.fabric.screen.VibeHome;
import dev.vibe.launcher.LauncherBridge;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
abstract class GuiMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private Screen screen;
    @Shadow public abstract Overlay overlay();

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen vibe$title(Screen next) {
        if (minecraft.isDemo()) return next;
        if ((next == null && minecraft.level == null) || (next != null && next.getClass() == TitleScreen.class)) {
            return AprilColorQuiz.title();
        }
        if (next != null && next.getClass() == net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class) {
            Screen parent = ((MultiplayerParent) next).vibe$parent();
            if (parent == null || parent.getClass() == TitleScreen.class) parent = new VibeHome();
            return new dev.vibe.fabric.screen.VibeMultiplayer(parent);
        }
        if (next != this.screen && next instanceof ContainerScreen container && container.getMenu() instanceof ChestMenu) {
            FabricEasterEggs.INSTANCE.chestOpened(minecraft);
        }
        return VibeFabric.MODULES == null ? next
                : VibeFabric.MODULES.world.inventory.onScreenOpening(minecraft, next, this.screen);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;applyCursor(Lcom/mojang/blaze3d/platform/Window;)V"))
    private void vibe$easterOverlays(GuiGraphicsExtractor graphics, Window window, Operation<Void> original) {
        FabricEasterEggs.INSTANCE.renderTop(minecraft, graphics);
        original.call(graphics, window);
        // A fresh Minecraft profile can show Accessibility Onboarding before Vibe's first screen.
        if (screen != null && overlay() == null) {
            LauncherBridge.markGameVisible(FabricLoader.getInstance().getGameDir().toFile());
        }
    }
}
