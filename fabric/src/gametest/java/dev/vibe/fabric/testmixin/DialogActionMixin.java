package dev.vibe.fabric.testmixin;

import dev.vibe.fabric.module.FakeAuction;
import java.util.Optional;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class DialogActionMixin {
    @Inject(method = "handleCustomClickAction", at = @At("HEAD"))
    private void vibe$fakeAuction(Identifier id, Optional<Tag> payload, CallbackInfo ci) {
        if (id.getNamespace().equals("donutdialogues")) FakeAuction.dialog((MinecraftServer)(Object)this, payload.orElseThrow().asCompound().orElseThrow());
    }
}
