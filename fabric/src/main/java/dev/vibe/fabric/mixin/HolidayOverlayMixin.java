package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.easter.FabricEasterEggs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Hud.class)
abstract class HolidayOverlayMixin {
    @WrapOperation(method = "extractCameraOverlays", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractTextureOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;F)V"))
    private void vibe$drawOnePumpkin(Hud hud, GuiGraphicsExtractor graphics, Identifier texture,
                                     float opacity, Operation<Void> draw) {
        if (texture.getPath().equals("textures/misc/pumpkinblur.png")
                && FabricEasterEggs.INSTANCE.shouldRenderPumpkin(Minecraft.getInstance())) return;
        draw.call(hud, graphics, texture, opacity);
    }
}
