package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.render.HotbarItemGlow;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiItemRenderState.class)
abstract class HotbarGlowStateMixin implements HotbarItemGlow.Marked {
    @Unique private int vibe$glowTint;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void vibe$markHotbarItem(CallbackInfo ci) { vibe$glowTint = HotbarItemGlow.tint(); }

    @Override public int vibe$hotbarGlow() { return vibe$glowTint; }
}

@Mixin(GuiRenderer.class)
abstract class HotbarItemGlowMixin {
    @WrapOperation(method = "submitBlitFromItemAtlas", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addBlitToCurrentLayer(Lnet/minecraft/client/renderer/state/gui/BlitRenderState;)V"))
    private void vibe$hotbarHalo(GuiRenderState state, BlitRenderState blit, Operation<Void> draw,
                                  GuiItemRenderState item, GuiItemAtlas.SlotView slot) {
        HotbarItemGlow.extract(state, blit, ((HotbarItemGlow.Marked) (Object) item).vibe$hotbarGlow());
        draw.call(state, blit);
    }
}
