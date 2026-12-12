package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.render.ShaderEsp;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HumanoidArmorLayer.class)
abstract class EspArmorMixin {
    @ModifyExpressionValue(method="renderArmorPiece", at=@At(value="FIELD",
            target="Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;outlineColor:I"))
    private int vibe$armorMask(int color) {
        return ShaderEsp.armorMask(color);
    }
}
