package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.vibe.fabric.DirectConnectMemory;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DirectJoinServerScreen.class)
abstract class DirectConnectMixin {
    @Shadow private EditBox ipEdit;

    @WrapOperation(method = "init", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/EditBox;setValue(Ljava/lang/String;)V"))
    private void vibe$restoreAddress(EditBox field, String saved, Operation<Void> set) {
        String address = DirectConnectMemory.address();
        set.call(field, address.isEmpty() ? saved : address);
    }

    /** Runs after every change of the field. */
    @Inject(method = "updateSelectButtonStatus", at = @At("HEAD"))
    private void vibe$rememberAddress(CallbackInfo ci) { DirectConnectMemory.remember(ipEdit.getValue()); }
}
