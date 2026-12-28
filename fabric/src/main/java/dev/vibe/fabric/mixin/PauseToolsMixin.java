package dev.vibe.fabric.mixin;

import dev.vibe.fabric.screen.WorldTools;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
abstract class PauseToolsMixin extends Screen {
    protected PauseToolsMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void vibe$pauseTools(CallbackInfo ci) {
        if (!((PauseScreen)(Object)this).showsPauseMenu()) return;
        WorldTools.centerPauseButtons(this);
        addRenderableWidget(WorldTools.tools(this, width));
        var reconnect = WorldTools.reconnect(width);
        if (reconnect != null) {
            addRenderableWidget(reconnect);
            addRenderableWidget(WorldTools.randomAccount(width));
        }
        WorldTools.download(this, width, height).forEach(this::addRenderableWidget);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void vibe$pauseMenu(net.minecraft.client.gui.GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!((PauseScreen)(Object)this).showsPauseMenu()) return;
        WorldTools.pause(graphics, this);
        ci.cancel();
    }
}
