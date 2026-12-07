package dev.vibe.mixin.client.renderer.tileentity;

import dev.vibe.ui.render.esp.ObjectShaderEsp;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.renderer.tileentity.TileEntityChestRenderer;
import net.minecraft.tileentity.TileEntityChest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TileEntityChestRenderer.class)
public abstract class TileEntityChestRendererMixin {
    @Redirect(method = "renderTileEntityAt(Lnet/minecraft/tileentity/TileEntityChest;DDDFI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelChest;renderAll()V"))
    private void vibe$chestShader(ModelChest model, TileEntityChest chest, double x, double y, double z,
                                 float partialTicks, int destroyStage) {
        ObjectShaderEsp.captureChest(chest, model, destroyStage);
        model.renderAll();
    }
}
