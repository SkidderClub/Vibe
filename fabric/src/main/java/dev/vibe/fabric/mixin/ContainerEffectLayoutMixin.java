package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ThemedContainers;
import dev.vibe.fabric.screen.CalcPanel;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractRecipeBookScreen.class)
abstract class ContainerEffectLayoutMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    @Shadow @Final private RecipeBookComponent<?> recipeBookComponent;
    @Unique private CalcPanel vibe$calc;
    @Unique private boolean vibe$calcPointer;

    protected ContainerEffectLayoutMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Inject(method = "updateScreenPositions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;updateScreenPositions()V"))
    private void vibe$effectSpace(CallbackInfo ci) {
        if (leftPos != (width - imageWidth) / 2) return;
        if (ThemedContainers.reserveEffectSpace(this)) {
            leftPos = Math.max(4, leftPos - Math.min(60, (width - imageWidth) / 4));
        } else if ((Object)this instanceof InventoryScreen && ThemedContainers.active(this)
                && !recipeBookComponent.isVisible() && width >= imageWidth + 120 && leftPos < 112
                && minecraft.player != null && minecraft.player.getActiveEffects().stream().noneMatch(effect -> effect.showIcon())) {
            // An enlarged inventory still has room for a calculator column at this viewport width.
            leftPos = Math.min(139, width - imageWidth - 12);
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void vibe$createCalc(CallbackInfo ci) {
        if (!((Object)this instanceof InventoryScreen)) return;
        vibe$calc = CalcPanel.forInventory(minecraft);
        vibe$calcPointer = false;
        addWidget(vibe$calc);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void vibe$drawCalc(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (vibe$calc == null) return;
        boolean available = ThemedContainers.active(this) && !recipeBookComponent.isVisible();
        vibe$calc.place(leftPos, topPos, imageHeight, width, !available);
        if (available) {
            graphics.nextStratum();
            vibe$calc.extractRenderState(graphics);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void vibe$clickCalc(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (vibe$calc == null || recipeBookComponent.isVisible() || !ThemedContainers.active(this)) return;
        if (vibe$calc.mouseClicked(event, doubleClick)) {
            vibe$calcPointer = true;
            setFocused(vibe$calc);
            vibe$calc.setFocused(true);
            if (event.isLeftMouse()) setDragging(true);
            cir.setReturnValue(true);
        } else if (getFocused() == vibe$calc) setFocused(null);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void vibe$dragCalc(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (vibe$calcPointer && vibe$calc != null) {
            vibe$calc.mouseDragged(event, dx, dy);
            cir.setReturnValue(true);
        }
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (vibe$calcPointer) {
            vibe$calcPointer = false;
            setDragging(false);
            if (vibe$calc != null) vibe$calc.mouseReleased(event);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return vibe$calc != null && vibe$calc.mouseScrolled(x, y, dx, dy) || super.mouseScrolled(x, y, dx, dy);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void vibe$keyCalc(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (vibe$calc != null && getFocused() == vibe$calc && vibe$calc.keyPressed(event)) {
            if (!vibe$calc.isFocused()) setFocused(null);
            cir.setReturnValue(true);
        }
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
