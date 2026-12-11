package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.vibe.fabric.module.HotbarSwitches;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
public interface HotbarControllerMixin {
    @Invoker("ensureHasSentCarriedItem")
    void vibe$syncSelectedSlot();

    @Mixin(MultiPlayerGameMode.class)
    abstract class Selection {
        @ModifyExpressionValue(method = "ensureHasSentCarriedItem", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedSlot()I"))
        private int vibe$selectedSlot(int vanilla) {
            return HotbarSwitches.synchronizedSlot((MultiPlayerGameMode)(Object)this, vanilla);
        }
    }
}
