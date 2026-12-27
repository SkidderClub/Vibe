package dev.vibe.fabric.voice.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** V inspects the knife and H opens the HUD editor, so two voice chat keys start elsewhere. Saved keys are kept. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.KeyEvents", remap = false)
abstract class VoiceKeysMixin {
    @WrapOperation(method = "registerKeyBinds", at = @At(value = "NEW",
            target = "(Ljava/lang/String;ILnet/minecraft/client/KeyMapping$Category;)Lnet/minecraft/client/KeyMapping;"))
    private static KeyMapping vibe$freeKeys(String name, int key, KeyMapping.Category category, Operation<KeyMapping> create) {
        return create.call(name, switch (name) {
            case "key.voice_chat" -> InputConstants.KEY_B;
            case "key.hide_icons" -> InputConstants.UNKNOWN.getValue();
            default -> key;
        }, category);
    }
}
