package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastManager.class)
abstract class ToastManagerMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void vibe$replaceToasts(Toast toast, CallbackInfo callback) {
        if (toast instanceof TutorialToast) callback.cancel();
        else if (toast instanceof AdvancementToast award
                && VibeFabric.HUD.advancement(((AdvancementToastAccess)award).vibe$advancement())) {
            // The challenge fanfare normally starts with the toast.
            var sound = toast.getSoundEvent();
            if (sound != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1, 1));
            callback.cancel();
        }
    }
}

@Mixin(AdvancementToast.class)
interface AdvancementToastAccess {
    @Accessor("advancement") AdvancementHolder vibe$advancement();
}
