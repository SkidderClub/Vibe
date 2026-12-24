package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.platform.Window;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.screen.ContainerScale;
import dev.vibe.fabric.screen.MenuScale;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScaleDimensionsMixin implements ContainerScale.Dimensions {
    @Shadow @Final protected int imageWidth;
    @Shadow @Final protected int imageHeight;

    @Override public int vibe$imageWidth() { return imageWidth; }
    @Override public int vibe$imageHeight() { return imageHeight; }

    @WrapOperation(method = "getHoveredSlot", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;getScaledXPos(Lcom/mojang/blaze3d/platform/Window;)D"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;getScaledYPos(Lcom/mojang/blaze3d/platform/Window;)D")
    })
    private double vibe$logicalSlotHit(MouseHandler mouse, Window window, Operation<Double> vanilla) {
        return vanilla.call(mouse, window) / ContainerScale.current((Screen)(Object)this);
    }
}

@Mixin(Screen.class)
abstract class ContainerScaleScreenMixin implements ContainerScale.Viewport {
    @Unique private float vibe$zoom = 1;

    @Override public float vibe$zoom() { return vibe$zoom; }

    @WrapMethod(method = {"init(II)V", "resize(II)V"})
    private void vibe$layout(int width, int height, Operation<Void> vanilla) {
        vibe$zoom = ContainerScale.effective((Screen)(Object)this, width, height);
        vanilla.call((int)Math.ceil(width / vibe$zoom), (int)Math.ceil(height / vibe$zoom));
    }

    @WrapOperation(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void vibe$scaledPanelBackground(Screen screen, GuiGraphicsExtractor graphics, Operation<Void> vanilla) {
        ContainerScale.extract(graphics, vibe$zoom, () -> vanilla.call(screen, graphics));
    }

    @WrapOperation(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V"))
    private void vibe$scaledTooltips(GuiGraphicsExtractor graphics, Operation<Void> vanilla) {
        ContainerScale.extract(graphics, vibe$zoom, () -> vanilla.call(graphics));
    }

    @WrapOperation(method = "extractBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractDeferredSubtitles()V"))
    private void vibe$unscaledDeferredHud(Hud hud, Operation<Void> vanilla, GuiGraphicsExtractor graphics) {
        // Fabric draws its last HUD layers at the subtitle boundary, even during container extraction.
        MenuScale.extractHud(graphics, () -> vanilla.call(hud));
    }

    @WrapOperation(method = "extractTransparentBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fillGradient(IIIIII)V"))
    private void vibe$fullViewportDimmer(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                         int topColor, int bottomColor, Operation<Void> vanilla) {
        if (((ContainerScale.Graphics)graphics).vibe$zoom() == 1) {
            vanilla.call(graphics, x, y, width, height, topColor, bottomColor);
        } else ContainerScale.unscaled(graphics,
                () -> vanilla.call(graphics, x, y, graphics.guiWidth(), graphics.guiHeight(), topColor, bottomColor));
    }
}

@Mixin(GuiGraphicsExtractor.class)
abstract class ContainerScaleGraphicsMixin implements ContainerScale.Graphics {
    @Unique private float vibe$zoom = 1;

    @Override public void vibe$zoom(float scale) { vibe$zoom = scale; }
    @Override public float vibe$zoom() { return vibe$zoom; }

    @ModifyReturnValue(method = {"mouseX", "mouseY"}, at = @At("RETURN"))
    private int vibe$logicalMouse(int value) { return (int)Math.floor(value / vibe$zoom); }

    @ModifyReturnValue(method = {"guiWidth", "guiHeight"}, at = @At("RETURN"))
    private int vibe$logicalDimension(int value) { return (int)Math.ceil(value / vibe$zoom); }

    @WrapMethod(method = "containsPointInScissor")
    private boolean vibe$physicalScissorHit(int x, int y, Operation<Boolean> vanilla) {
        return vanilla.call(vibe$pixel(x), vibe$pixel(y));
    }

    // The picture-in-picture extractors take absolute rectangles instead of using the 2D pose.
    @WrapMethod(method = "entity")
    private void vibe$scaleInventoryModel(EntityRenderState entity, float size, Vector3fc translation,
                                           Quaternionfc rotation, Quaternionfc camera, int x0, int y0,
                                           int x1, int y1, Operation<Void> vanilla) {
        vanilla.call(entity, size * vibe$zoom, translation, rotation, camera,
                vibe$pixel(x0), vibe$pixel(y0), vibe$pixel(x1), vibe$pixel(y1));
    }

    @WrapMethod(method = "book")
    private void vibe$scaleBook(BookModel model, Identifier texture, float size, float open, float flip,
                                 int x0, int y0, int x1, int y1, Operation<Void> vanilla) {
        vanilla.call(model, texture, size * vibe$zoom, open, flip,
                vibe$pixel(x0), vibe$pixel(y0), vibe$pixel(x1), vibe$pixel(y1));
    }

    @Unique private int vibe$pixel(int value) { return Math.round(value * vibe$zoom); }
}

@Mixin(MouseHandler.class)
abstract class ContainerScaleMouseMixin {
    @WrapOperation(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean vibe$click(Screen screen, MouseButtonEvent event, boolean twice, Operation<Boolean> vanilla) {
        return vanilla.call(screen, ContainerScale.mouse(event, ContainerScale.current(screen)), twice);
    }

    @WrapOperation(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean vibe$release(Screen screen, MouseButtonEvent event, Operation<Boolean> vanilla) {
        return vanilla.call(screen, ContainerScale.mouse(event, ContainerScale.current(screen)));
    }

    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
    private boolean vibe$scroll(Screen screen, double x, double y, double dx, double dy, Operation<Boolean> vanilla) {
        float scale = ContainerScale.current(screen);
        return vanilla.call(screen, x / scale, y / scale, dx, dy);
    }

    @WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseMoved(DD)V"))
    private void vibe$move(Screen screen, double x, double y, Operation<Void> vanilla) {
        float scale = ContainerScale.current(screen);
        vanilla.call(screen, x / scale, y / scale);
    }

    @WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
    private boolean vibe$drag(Screen screen, MouseButtonEvent event, double dx, double dy, Operation<Boolean> vanilla) {
        float scale = ContainerScale.current(screen);
        return vanilla.call(screen, ContainerScale.mouse(event, scale), dx / scale, dy / scale);
    }
}

@Mixin(GuiRenderer.class)
abstract class ContainerItemAtlasMixin {
    @ModifyExpressionValue(method = "getGuiScaleInvalidatingItemAtlasIfChanged", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/WindowRenderState;guiScale:I"))
    private int vibe$scaledItemResolution(int guiScale) {
        var screen = Minecraft.getInstance().gui.screen();
        if (!(screen instanceof AbstractContainerScreen<?>)) return guiScale;
        return (int)Math.ceil(guiScale * ContainerScale.current(screen));
    }
}
