package dev.vibe.fabric.mixin;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastManager.class)
abstract class TutorialToastMixin {
    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void vibe$suppressTutorialToasts(Toast toast, CallbackInfo callback) {
        if (toast instanceof TutorialToast) callback.cancel();
    }
}
