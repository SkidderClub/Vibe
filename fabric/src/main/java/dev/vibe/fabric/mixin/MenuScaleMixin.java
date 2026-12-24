package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.screen.MenuScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class MenuScaleMixin {
    @Shadow @Final public Gui gui;

    @ModifyExpressionValue(method = "resizeGui", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;calculateScale(IZ)I"))
    private int vibe$menuScale(int scale) { return gui == null ? scale : MenuScale.of(gui.screen()); }
}
