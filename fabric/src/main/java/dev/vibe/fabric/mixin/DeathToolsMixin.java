package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.WorldTools;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DeathScreen.class)
abstract class DeathToolsMixin extends Screen {
    protected DeathToolsMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void vibe$explore(CallbackInfo ci) { addRenderableWidget(WorldTools.explore(this, width)); }
}
