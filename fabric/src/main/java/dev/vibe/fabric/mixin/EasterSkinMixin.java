package dev.vibe.fabric.mixin;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.easter.FabricEasterEggs;
import dev.vibe.fabric.extension.PlayerCapeProvider;
import dev.vibe.fabric.extension.PlayerSkinProvider;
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
            replaced = VibeFabric.EXTENSIONS.queryService(PlayerSkinProvider.class, provider -> provider.skin(self, current), current);
        }
        if (replaced != null && replaced.cape() != null
                && VibeFabric.EXTENSIONS.queryService(PlayerCapeProvider.class, provider -> provider.replacesVanillaCape(self), false)) {
            replaced = new PlayerSkin(replaced.body(), null, replaced.elytra(), replaced.model(), replaced.secure());
        }
        if (replaced != current) ci.setReturnValue(replaced);
    }
}
