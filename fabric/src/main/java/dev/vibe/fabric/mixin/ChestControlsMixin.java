package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.ChestControls;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
abstract class ChestControlsMixin extends Screen {
    @Unique private ChestControls vibe$controls;

    protected ChestControlsMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void vibe$addControls(CallbackInfo ci) {
        vibe$controls = ChestControls.create(this);
        if (vibe$controls != null) vibe$controls.widgets().forEach(this::addRenderableWidget);
    }

    // The inventory replaces extractRenderState, but every container draws its contents through this method.
    @Inject(method = "extractContents", at = @At("HEAD"))
    private void vibe$layoutControls(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (vibe$controls != null) vibe$controls.backdrop(graphics);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void vibe$clickControls(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> ci) {
        if (vibe$controls != null && vibe$controls.click(event)) ci.setReturnValue(true);
    }
}
