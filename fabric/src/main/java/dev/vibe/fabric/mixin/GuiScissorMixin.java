package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiRenderer.class)
abstract class GuiScissorMixin {
    @Unique private RenderTarget vibe$guiTarget;

    @WrapMethod(method = "executeDrawRange")
    private void vibe$trackGuiTarget(Supplier<String> label, RenderTarget target, GpuBufferSlice transforms,
                                     int first, int end, Operation<Void> draw) {
        RenderTarget previous = vibe$guiTarget;
        vibe$guiTarget = target;
        try {
            draw.call(label, target, transforms, first, end);
        } finally {
            vibe$guiTarget = previous;
        }
    }

    @Inject(method = "tryEnableScissor", at = @At("HEAD"), cancellable = true)
    private void vibe$fitGuiScissor(ScreenRectangle box, RenderPass pass, CallbackInfoReturnable<Boolean> result) {
        RenderTarget target = vibe$guiTarget;
        if (target == null) return;

        var window = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState;
        if (window.width <= 0 || window.height <= 0 || target.width <= 0 || target.height <= 0) {
            result.setReturnValue(false);
            return;
        }
        // GUI projection follows the window. Scissor coordinates must follow the attachment,
        // which can still have the old dimensions during a resize or menu transition.
        double xScale = (double)window.guiScale * target.width / window.width;
        double yScale = (double)window.guiScale * target.height / window.height;
        double left = Math.clamp(box.left() * xScale, 0, target.width);
        double top = Math.clamp(box.top() * yScale, 0, target.height);
        double right = Math.clamp(box.right() * xScale, 0, target.width);
        double bottom = Math.clamp(box.bottom() * yScale, 0, target.height);
        if (left >= right || top >= bottom) {
            result.setReturnValue(false);
            return;
        }
        int x = (int)Math.floor(left);
        int y = (int)Math.floor(top);
        int endX = (int)Math.ceil(right);
        int endY = (int)Math.ceil(bottom);
        pass.enableScissor(x, target.height - endY, endX - x, endY - y);
        result.setReturnValue(true);
    }
}
