package dev.vibe.fabric.mixin;

import dev.vibe.fabric.easter.FabricEasterEggs;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class EasterSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void vibe$christmasSkin(CallbackInfoReturnable<PlayerSkin> ci) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        PlayerSkin current = ci.getReturnValue();
        PlayerSkin replaced = FabricEasterEggs.INSTANCE.overrideSkin(self, current);
        if (replaced == current) {
            var provider = dev.vibe.fabric.VibeFabric.EXTENSIONS.getService(dev.vibe.fabric.extension.PlayerSkinProvider.class);
            if (provider != null) {
                PlayerSkin ext = provider.skin(self, current);
                if (ext != null) replaced = ext;
            }
        }
        if (replaced != current) ci.setReturnValue(replaced);
    }
}
