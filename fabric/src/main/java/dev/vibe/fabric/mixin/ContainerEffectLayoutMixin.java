package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ThemedContainers;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractRecipeBookScreen.class)
abstract class ContainerEffectLayoutMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    protected ContainerEffectLayoutMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Inject(method = "updateScreenPositions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;updateScreenPositions()V"))
    private void vibe$effectSpace(CallbackInfo ci) {
        if (leftPos != (width - imageWidth) / 2 || !ThemedContainers.reserveEffectSpace(this)) return;
        leftPos = Math.max(4, leftPos - Math.min(60, (width - imageWidth) / 4));
    }
}

@Mixin(InventoryScreen.class)
abstract class InventoryEffectRefreshMixin {
    @Unique private boolean vibe$reserveSpace;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void vibe$refreshEffectSpace(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        InventoryScreen screen = (InventoryScreen)(Object)this;
        boolean reserve = ThemedContainers.reserveEffectSpace(screen);
        if (reserve == vibe$reserveSpace) return;
        vibe$reserveSpace = reserve;
        screen.updateScreenPositions();
    }
}
