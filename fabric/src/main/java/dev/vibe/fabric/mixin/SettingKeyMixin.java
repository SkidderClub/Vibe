package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.SettingKeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Setting keys follow the same presses as key mappings, without an entry each in the controls menu. */
@Mixin(KeyMapping.class)
abstract class SettingKeyMixin {
    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void vibe$settingKey(InputConstants.Key key, CallbackInfo info) {
        if (VibeFabric.MODULES != null) VibeFabric.MODULES.movement.jumpLeague.captureAim(key);
        SettingKeys.press(key);
        if (VibeFabric.MODULES != null && VibeFabric.MODULES.midClickFriends.wheelPressed(key)) info.cancel();
    }
}
