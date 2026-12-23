package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.render.EspPreviewMaterial;
import dev.vibe.fabric.render.HotbarItemGlow;
import net.minecraft.client.renderer.state.gui.pip.OversizedItemRenderState;
import dev.vibe.fabric.screen.EspEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PictureInPictureRenderer.class)
abstract class EspPreviewMixin {
    @WrapOperation(method = "blitTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addBlitToCurrentLayer(Lnet/minecraft/client/renderer/state/gui/BlitRenderState;)V"))
    private void vibe$previewShader(GuiRenderState graphics, BlitRenderState blit, Operation<Void> original,
                                    PictureInPictureRenderState state, GuiRenderState drawing) {
        if (state instanceof OversizedItemRenderState oversized) {
            int color = ((HotbarItemGlow.Marked) (Object) oversized.guiItemRenderState()).vibe$hotbarGlow();
            HotbarItemGlow.extract(graphics, blit, color);
        }
        if (state instanceof GuiEntityRenderState entity && Minecraft.getInstance().gui.screen() instanceof EspEditorScreen editor) {
            int mask = editor.previewShader(entity.renderState());
            if (mask != 0) {
                original.call(graphics, new BlitRenderState(EspPreviewMaterial.SHADER_PREVIEW, dev.vibe.fabric.render.EspMaterials.preview(blit.textureSetup()), blit.pose(),
                        blit.x0(), blit.y0(), blit.x1(), blit.y1(), blit.u0(), blit.u1(), blit.v0(), blit.v1(),
                        EspPreviewMaterial.vertexColor(mask), blit.scissorArea(), blit.bounds()));
                return;
            }
        }
        original.call(graphics, blit);
    }
}
