package dev.vibe.fabric.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.PhoneModule;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLScancode;

public final class ControlsSmoke {
    private ControlsSmoke() { }

    public static void verify(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.gui.setScreen(new HudEditor(c.gui.screen()));
            c.gui.screen().children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                    .filter(button -> button.getMessage().getString().equals("Elements")).findFirst().orElseThrow()
                    .onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
        });
        context.waitTicks(4);
        context.takeScreenshot("vibe-hud-search");
        context.runOnClient(c -> {
            var search = search(c);
            c.gui.screen().mouseClicked(new MouseButtonEvent(search.getX() + 4, search.getY() + 4,
                    new MouseButtonInfo(1, 0)), false);
            type(c, "wAtErMaRk");
            if (!elementNames(c).equals(List.of("Watermark")))
                throw new AssertionError("HUD search did not filter case-insensitively " + elementNames(c));
            if (c.gui.screen().getFocused() != search(c)) throw new AssertionError("Search lost keyboard focus");
        });
        context.waitTicks(3);
        context.takeScreenshot("vibe-hud-search-filtered");
        context.runOnClient(c -> {
            search(c).setValue("no matching HUD element");
            if (!elementNames(c).isEmpty()) throw new AssertionError("HUD search left unrelated rows visible");
            search(c).setValue("");
            if (elementNames(c).size() < 2) throw new AssertionError("Clearing HUD search did not restore the list");
            c.gui.setScreen(new SlotsScreen(c.gui.screen()));
            type(c, "17");
            var field = (EditBox)c.gui.screen().getFocused();
            if (!field.getValue().equals("17")) throw new AssertionError("Slots did not accept text input");
            c.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_BACKSPACE, InputConstants.KEYCODE_BACKSPACE, 0, false));
            type(c, "6");
            if (!field.getValue().equals("16")) throw new AssertionError("Slots did not edit the age field");
        });
        context.waitTicks(3);
        context.takeScreenshot("vibe-slots-text-input");
        int width = context.computeOnClient(c -> c.getWindow().getWidth());
        int height = context.computeOnClient(c -> c.getWindow().getHeight());
        try {
            context.runOnClient(c -> c.getWindow().setWindowed(width + 640, height + 360));
            context.waitFor(c -> c.getWindow().getWidth() > width, 100);
            context.runOnClient(c -> {
                var age = (EditBox)c.gui.screen().getFocused();
                if (!age.getValue().equals("16")) throw new AssertionError("Slots lost text after resize");
                c.gui.screen().onClose();
                var field = search(c);
                c.gui.screen().mouseClicked(new MouseButtonEvent(field.getX() + 4, field.getY() + 4,
                        new MouseButtonInfo(1, 0)), false);
                type(c, "array");
                if (!elementNames(c).equals(List.of("Array List"))) throw new AssertionError("Resized HUD search failed");
            });
            context.waitTicks(3);
            context.takeScreenshot("vibe-hud-search-resized");
        } finally {
            context.runOnClient(c -> {
                c.gui.screen().onClose();
                c.getWindow().setWindowed(width, height);
            });
        }
        context.waitFor(c -> c.getWindow().getWidth() == width, 100);

        try (var session = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null, 300);
            context.runOnClient(c -> VibeFabric.MODULES.phone.module.enabled().set("On"));
            context.waitTicks(3);
            context.runOnClient(c -> {
                var phone = VibeFabric.MODULES.phone;
                key(c, InputConstants.KEY_NUMPAD6);
                key(c, InputConstants.KEY_NUMPAD2);
                key(c, InputConstants.KEY_NUMPAD8);
                key(c, InputConstants.KEY_NUMPAD4);
                if (phone.homeSelection() != 0) throw new AssertionError("Numpad direction controls failed");
                key(c, InputConstants.KEY_NUMPAD5);
                if (phone.app() != PhoneModule.App.SETTINGS) throw new AssertionError("Numpad select failed");
                key(c, SDLScancode.SDL_SCANCODE_KP_PERIOD);
                if (phone.app() != PhoneModule.App.HOME) throw new AssertionError("Numpad back failed");
                key(c, InputConstants.KEY_NUMPAD5);
                for (int i = 0; i < 8; i++) key(c, InputConstants.KEY_NUMPAD2);
                key(c, InputConstants.KEY_NUMPAD5);
                if (phone.binding() != 0) throw new AssertionError("Phone rebind did not open");
                key(c, InputConstants.KEY_NUMPAD9);
                if (phone.binding() != -1 || phone.keyCode(PhoneModule.Action.HOME) != InputConstants.KEY_NUMPAD9)
                    throw new AssertionError("Phone did not save the numpad rebind");
                key(c, InputConstants.KEY_NUMPAD9);
                if (phone.app() != PhoneModule.App.HOME) throw new AssertionError("Rebound numpad control failed");
                phone.keySetting(PhoneModule.Action.HOME).resetToDefault();
                phone.module.enabled().set("Off");
            });
        }
    }

    private static EditBox search(Minecraft client) {
        return client.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .filter(box -> box.getMessage().getString().equals("Search HUD elements")).findFirst().orElseThrow();
    }

    private static List<String> elementNames(Minecraft client) {
        var names = VibeFabric.HUD.elements.stream().map(element -> element.name).toList();
        return client.gui.screen().children().stream().filter(AbstractButton.class::isInstance)
                .map(button -> ((AbstractButton)button).getMessage().getString()).filter(names::contains).toList();
    }

    private static void type(Minecraft client, String text) {
        long window = client.getWindow().handle();
        if (!SDLKeyboard.SDL_TextInputActive(window)) throw new AssertionError("Native text input was not started");
        client.keyboardHandler.textInput(window, text);
    }

    private static void key(Minecraft client, int scancode) {
        long window = client.getWindow().handle();
        var event = new KeyEvent(scancode, 0, 0, false);
        client.keyboardHandler.keyPress(window, InputConstants.PRESS, event);
        client.keyboardHandler.keyPress(window, InputConstants.RELEASE, event);
    }
}
