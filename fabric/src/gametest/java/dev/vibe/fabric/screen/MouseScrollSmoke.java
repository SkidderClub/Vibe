package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.SDLEventHandler;
import dev.vibe.fabric.VibeFabric;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;

/** Exercise deferred SDL wheel events and GUI scrolling, including events sharing a native buffer. */
public final class MouseScrollSmoke {
    private MouseScrollSmoke() { }

    public static void verify(ClientGameTestContext context) {
        var probe = context.computeOnClient(client -> new ScrollProbe());
        context.runOnClient(client -> {
            client.gui.setScreen(probe);
            client.options.mouseWheelSensitivity().set(1.0);
            client.options.discreteMouseScroll().set(false);
            client.execute(() -> {
                try (var event = SDL_Event.calloc()) {
                    dispatchWheel(client, event, 1, 10, 12);
                    dispatchWheel(client, event, -2, 30, 40);
                    // This is the same storage the native event loop reuses for subsequent events.
                    event.wheel().y(0);
                }
            });
        });
        context.waitTicks(4);
        context.runOnClient(client -> {
            if (!probe.amounts.equals(java.util.List.of(1.0, -2.0)))
                throw new AssertionError("SDL scroll events were lost or altered: " + probe.amounts);
            if (!probe.positions.equals(java.util.List.of(10.0, 30.0)))
                throw new AssertionError("Wheel cursor positions were lost: " + probe.positions);
            client.gui.setScreen(new VibeHome());
        });

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            for (boolean custom : new boolean[]{false, true}) {
                context.runOnClient(client -> {
                    var config = new java.util.Properties();
                    config.setProperty("hud.custom_chat.shown", custom ? "On" : "Off");
                    VibeFabric.HUD.load(config);
                    var chat = client.gui.hud.getChat();
                    chat.clearMessages(false);
                    for (int i = 0; i < 80; i++)
                        chat.addClientSystemMessage(Component.literal("Scroll test message " + i));
                    client.gui.setScreen(new ChatScreen("", true));
                    chat.resetChatScroll();
                    wheel(client, 1, 12, 12);
                });
                context.waitTicks(3);
                context.runOnClient(client -> {
                    if (chatPosition(client) <= 0) throw new AssertionError("Chat did not scroll up, custom=" + custom);
                    wheel(client, -1, 12, 12);
                });
                context.waitTicks(3);
                context.runOnClient(client -> {
                    if (chatPosition(client) != 0) throw new AssertionError("Chat did not return to bottom, custom=" + custom);
                    client.gui.screen().onClose();
                });
            }
            context.runOnClient(client -> {
                VibeFabric.MODULES.theme.set("N an o");
                client.gui.setScreen(new ClickGui(null));
            });
            context.waitTicks(3);
            context.runOnClient(client -> {
                var header = button(client, "Visual");
                button(client, VibeFabric.MODULES.visuals.aspectRatio.name());
                wheel(client, -1, header.getX() + 4, header.getY() + 4);
            });
            context.waitTicks(3);
            context.runOnClient(client -> {
                String first = VibeFabric.MODULES.visuals.aspectRatio.name();
                if (findButton(client, first) != null) throw new AssertionError("N an o panel did not scroll");
                var header = button(client, "Visual");
                wheel(client, 1, header.getX() + 4, header.getY() + 4);
            });
            context.waitTicks(3);
            context.runOnClient(client -> button(client, VibeFabric.MODULES.visuals.aspectRatio.name()));
            context.takeScreenshot("nano-wheel");
            context.runOnClient(client -> client.gui.screen().onClose());
        }
    }

    private static int chatPosition(Minecraft client) {
        try {
            var field = ChatComponent.class.getDeclaredField("chatScrollbarPos");
            field.setAccessible(true);
            return field.getInt(client.gui.hud.getChat());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static AbstractWidget findButton(Minecraft client, String label) {
        return client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance)
                .map(AbstractWidget.class::cast).filter(w -> w.getMessage().getString().equals(label))
                .findFirst().orElse(null);
    }

    private static AbstractWidget button(Minecraft client, String label) {
        var widget = findButton(client, label);
        if (widget == null) throw new AssertionError("Missing widget " + label);
        return widget;
    }

    private static void wheel(Minecraft client, float vertical, double x, double y) {
        client.execute(() -> {
            try (var event = SDL_Event.calloc()) {
                dispatchWheel(client, event, vertical, (float)x, (float)y);
                event.wheel().y(0);
            }
        });
    }

    private static void dispatchWheel(Minecraft client, SDL_Event event, float vertical, float x, float y) {
        var window = client.getWindow();
        event.wheel().type(SDLEvents.SDL_EVENT_MOUSE_WHEEL)
                .windowID(SDLVideo.SDL_GetWindowID(window.handle()))
                .x(0).y(vertical)
                .mouse_x(x * window.getScreenWidth() / window.getGuiScaledWidth())
                .mouse_y(y * window.getScreenHeight() / window.getGuiScaledHeight())
                .direction(SDLMouse.SDL_MOUSEWHEEL_NORMAL);
        if (SDLEvents.SDL_GetWindowFromEvent(event) != window.handle()) throw new AssertionError("Invalid wheel window");
        // Fabric game tests suppress physical input. Invoke the wheel event handler
        // with a synthetic native event so the production mixin still runs.
        try {
            var handler = SDLEventHandler.class.getDeclaredMethod("handleMouseWheelEvent", SDL_Event.class);
            handler.setAccessible(true);
            handler.invoke(new SDLEventHandler(client, window), event);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static final class ScrollProbe extends Screen {
        final java.util.List<Double> amounts = new java.util.ArrayList<>();
        final java.util.List<Double> positions = new java.util.ArrayList<>();

        ScrollProbe() { super(Component.literal("Scroll probe")); }

        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            amounts.add(vertical);
            positions.add((double)Math.round(x));
            return true;
        }
    }
}
