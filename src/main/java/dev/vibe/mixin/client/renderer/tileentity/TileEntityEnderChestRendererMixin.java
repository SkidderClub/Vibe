package dev.vibe.mixin.client.renderer.tileentity;

import dev.vibe.ui.render.esp.ObjectShaderEsp;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.renderer.tileentity.TileEntityEnderChestRenderer;
import net.minecraft.tileentity.TileEntityEnderChest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TileEntityEnderChestRenderer.class)
public abstract class TileEntityEnderChestRendererMixin {
    @Redirect(method = "renderTileEntityAt(Lnet/minecraft/tileentity/TileEntityEnderChest;DDDFI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelChest;renderAll()V"))
    private void vibe$enderChestShader(ModelChest model, TileEntityEnderChest chest, double x, double y, double z,
                                      float partialTicks, int destroyStage) {
        ObjectShaderEsp.captureChest(chest, model, destroyStage);
        model.renderAll();
    }
}
