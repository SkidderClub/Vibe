package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.DialogCopy;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.Dialog;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DialogScreen.class)
abstract class DialogCopyMixin extends Screen {
    @Shadow @Final private Dialog dialog;
    @Unique private AbstractWidget vibe$copy;

    protected DialogCopyMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void vibe$addCopy(CallbackInfo ci) {
        vibe$copy = addRenderableWidget(DialogCopy.button(dialog));
        DialogCopy.place(vibe$copy, width);
    }

    @Inject(method = "repositionElements", at = @At("RETURN"))
    private void vibe$placeCopy(CallbackInfo ci) {
        if (vibe$copy != null) DialogCopy.place(vibe$copy, width);
    }
}
