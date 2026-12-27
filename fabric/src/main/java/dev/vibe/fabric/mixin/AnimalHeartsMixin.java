package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Animal.class)
abstract class AnimalHeartsMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"))
    private void vibe$hearts(byte id, CallbackInfo ci) {
        var animal = (Animal)(Object)this;
        if (id == 18 && animal.level().isClientSide()) VibeFabric.MODULES.autoBreeder.hearts(animal);
    }
}
