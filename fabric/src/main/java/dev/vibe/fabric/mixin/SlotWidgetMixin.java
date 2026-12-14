package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ThemedContainers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void vibe$paintSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        var widget = (SlotWidget)(Object)this;
        if (!widget.slot().isActive()) return;
        ThemedContainers.slot(graphics, widget.getX(), widget.getY());
        dev.vibe.fabric.screen.InventoryOverlay.slot(graphics, widget);
    }
}
