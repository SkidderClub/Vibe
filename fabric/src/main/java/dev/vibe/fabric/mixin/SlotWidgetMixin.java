package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ThemedContainers;
import dev.vibe.fabric.screen.InventoryOverlay;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void vibe$paintSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        var widget = (SlotWidget)(Object)this;
        if (!widget.slot().isActive()) return;
        if (!InventoryOverlay.hasBackgrounds(graphics)) ThemedContainers.slot(graphics, widget.getX(), widget.getY());
        InventoryOverlay.slot(graphics, widget);
    }
}

@Mixin(AbstractContainerScreen.class)
abstract class InventoryPlanSlotsMixin {
    @Shadow @Final private List<SlotGroup> slotGroups;

    @WrapMethod(method = "extractSlots")
    private void vibe$inventoryPlan(GuiGraphicsExtractor graphics, Operation<Void> vanilla) {
        InventoryOverlay.extractSlots(graphics, (AbstractContainerScreen<?>)(Object)this, slotGroups,
                () -> vanilla.call(graphics));
    }

    @Inject(method = "extractCarriedItem", at = @At("HEAD"))
    private void vibe$carriedHighlight(GuiGraphicsExtractor graphics, CallbackInfo callback) {
        InventoryOverlay.carried(graphics);
    }
}
