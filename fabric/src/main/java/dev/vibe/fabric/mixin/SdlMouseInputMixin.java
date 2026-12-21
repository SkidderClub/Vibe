package dev.vibe.fabric.mixin;

import com.mojang.blaze3d.platform.SDLEventHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDLEvents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SDLEventHandler.class)
abstract class SdlMouseInputMixin {
    @Shadow @Final private Minecraft minecraft;

    // The SDL poll loop reuses its native event buffer and frees it after polling.
    // Retain primitive values when Minecraft defers execution to a later task.
    @Inject(method = "handleMouseWheelEvent", at = @At("HEAD"), cancellable = true)
    private void vibe$copyWheelEvent(SDL_Event event, CallbackInfo ci) {
        long window = SDLEvents.SDL_GetWindowFromEvent(event);
        var wheel = event.wheel();
        double horizontal = wheel.x(), vertical = wheel.y();
        double mouseX = wheel.mouse_x(), mouseY = wheel.mouse_y();
        minecraft.execute(() -> {
            if (window == 0 || window != minecraft.getWindow().handle()) return;
            if (minecraft.gui.screen() != null && !minecraft.mouseHandler.isMouseGrabbed()) {
                // Use the pointer position recorded with this wheel event, even when no
                // motion event preceded it (e.g. immediately after opening a screen).
                minecraft.mouseHandler.onMove(window, mouseX, mouseY, 0, 0);
            }
            minecraft.mouseHandler.onScroll(window, horizontal, vertical);
        });
        ci.cancel();
    }

    @Inject(method = "handleMouseMotionEvent", at = @At("HEAD"), cancellable = true)
    private void vibe$copyMotionEvent(SDL_Event event, CallbackInfo ci) {
        long window = SDLEvents.SDL_GetWindowFromEvent(event);
        var motion = event.motion();
        double x = motion.x(), y = motion.y();
        double dx = motion.xrel(), dy = motion.yrel();
        minecraft.execute(() -> minecraft.mouseHandler.onMove(window, x, y, dx, dy));
        ci.cancel();
    }
}
