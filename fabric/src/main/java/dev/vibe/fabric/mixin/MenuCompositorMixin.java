package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.vibe.fabric.screen.MenuCompositor;
import dev.vibe.fabric.screen.MenuBackdrops;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class MenuCompositorMixin {
    @Shadow @Final private List<?> draws;

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;II)V"))
    private void vibe$splitMenu(GuiRenderer renderer, Supplier<String> label, RenderTarget main, GpuBufferSlice transforms,
                                int first, int end, Operation<Void> draw) {
        MenuCompositor.captureHud(main);
        int picture = -1;
        for (int i = first; i < end; i++) {
            var id = ((GuiDrawAccess)draws.get(i)).vibe$pipeline().getLocation();
            if (id.equals(MenuCompositor.THUMBNAIL_MARK)) picture = i;
            if (picture < 0 || !id.equals(MenuCompositor.THUMBNAIL_END_MARK)) continue;
            // Copied first, while the frame has the world without the HUD that is in use.
            var layer = MenuCompositor.thumbnailLayer(main);
            if (first < picture) draw.call(renderer, label, main, transforms, first, picture);
            if (picture + 1 < i) draw.call(renderer, label, layer, transforms, picture + 1, i);
            MenuCompositor.captureThumbnail();
            first = i + 1;
            if (first == end) return;
            break;
        }
        if (MenuCompositor.pending()) {
            int window = -1, content = -1;
            for (int i = first; i < end; i++) {
                var id = ((GuiDrawAccess)draws.get(i)).vibe$pipeline().getLocation();
                if (id.equals(MenuCompositor.WINDOW_MARK)) window = i;
                if (id.equals(MenuCompositor.CONTENT_MARK)) { content = i; break; }
            }
            if (window >= 0 && content > window) {
                if (first < window) draw.call(renderer, label, main, transforms, first, window);
                MenuCompositor.captureBackdrop(main);
                draw.call(renderer, label, main, transforms, window + 1, content);
                var layer = MenuCompositor.beginControls();
                if (content + 1 < end) draw.call(renderer, label, layer, transforms, content + 1, end);
                MenuCompositor.composite(main);
                return;
            }
        }
        draw.call(renderer, label, main, transforms, first, end);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void vibe$endMenuFrame(CallbackInfo ci) { MenuCompositor.finishFrame(); }

    @Inject(method = "close", at = @At("HEAD"))
    private void vibe$disposeMenuTargets(CallbackInfo ci) {
        MenuCompositor.close();
        MenuCompositor.releaseHudBackdrop();
        MenuBackdrops.close();
    }
}
