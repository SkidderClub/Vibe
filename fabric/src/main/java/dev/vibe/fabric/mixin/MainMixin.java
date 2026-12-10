package dev.vibe.fabric.mixin;

import dev.vibe.account.FabricAccounts;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Main.class)
abstract class MainMixin {
    @ModifyArg(method = "main", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;<init>(Lnet/minecraft/client/main/GameConfig;)V"), index = 0)
    private static GameConfig vibe$startupProfile(GameConfig config) {
        return FabricAccounts.selectStartupProfile(config);
    }
}
