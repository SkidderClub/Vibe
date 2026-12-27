package dev.vibe.fabric.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.ClickGui;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.lwjgl.sdl.SDLMouse;

/** Reads physical keys into the vanilla input sample while an eligible screen is open. */
public final class GuiMove {
    public final Option screens = Option.multi("GUIs", List.of("ClickGUI", "Inventory", "Chests", "Other Vanilla GUIs"),
            List.of("ClickGUI", "Inventory"));
    public final Option jump = Option.toggle("Allow Jumping", true);
    public final Option sprint = Option.toggle("Allow Sprinting", true);
    public final Option allowKillaura = Option.toggle("Allow Killaura", false);
    public final Option allowCombatInChat = Option.toggle("Killaura and MoveFix in Chat", false);
    public final Option allowAutoWalk = Option.toggle("Allow AutoWalk", false);
    public final Module module = Modules.toggle("GUI Move", "Movement",
            "Move in selected GUIs; pauses while typing or binding keys", false,
            screens, jump, sprint, allowKillaura, allowCombatInChat, allowAutoWalk);

    public boolean input(KeyMapping key, boolean vanilla) {
        var client = Minecraft.getInstance();
        if (!module.active() || client.player == null || !client.isWindowActive() || !allows(client.gui.screen())) return vanilla;
        var options = client.options;
        if (key == options.keyShift) return vanilla;
        if (key == options.keyJump && !jump.on() || key == options.keySprint && !sprint.on()) return false;
        return isPhysicallyDown(key);
    }

    /** Whether movement keys reach the player: no screen, or one this module moves in. */
    public boolean permitsMovement(Screen screen) {
        return screen == null || module.active() && allows(screen);
    }

    public boolean permitsRotation(Screen screen) {
        return !(screen instanceof ChatScreen) || module.active() && allowCombatInChat.on();
    }

    public boolean ownsJump(Minecraft client, net.minecraft.client.input.KeyEvent event) {
        var screen = client.gui.screen();
        return module.active() && jump.on() && client.player != null && client.isWindowActive()
                && client.options.keyJump.matches(event) && allows(screen) && !screen.isInputCaptured();
    }

    public boolean permitsAura(Screen screen) {
        return screen == null || module.active()
                && (screen instanceof ChatScreen ? allowCombatInChat.on() : allowKillaura.on() && allows(screen));
    }

    private boolean allows(Screen screen) {
        if (screen == null || screen instanceof ChatScreen || screen instanceof AbstractSignEditScreen
                || screen instanceof BookEditScreen || screen instanceof AbstractCommandBlockEditScreen) return false;
        if (screen instanceof ClickGui clickGui) return screens.selected("ClickGUI") && !clickGui.blocksMovementInput();
        if (typing(screen)) return false;
        if (screen instanceof InventoryScreen) return screens.selected("Inventory");
        if (screen instanceof ContainerScreen) return screens.selected("Chests");
        return screen.getClass().getName().startsWith("net.minecraft.client.gui.") && screens.selected("Other Vanilla GUIs");
    }

    public static boolean typing(Screen screen) {
        var focus = screen.getFocused();
        while (focus instanceof ContainerEventHandler container) focus = container.getFocused();
        return focus instanceof EditBox;
    }

    public static boolean isPhysicallyDown(KeyMapping mapping) {
        var key = InputConstants.getKey(mapping.saveString());
        if (key.equals(InputConstants.UNKNOWN)) return false;
        if (key.getType() == InputConstants.Type.KEYBOARD) return InputConstants.isKeyDown(key.getValue());
        int button = key.getValue();
        return key.getType() == InputConstants.Type.MOUSE && button > 0 && button < 32
                && (SDLMouse.SDL_GetMouseState(null, null) & (1 << (button - 1))) != 0;
    }
}
