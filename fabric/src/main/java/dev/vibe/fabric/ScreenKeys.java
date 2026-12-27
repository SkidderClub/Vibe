package dev.vibe.fabric;

import dev.vibe.fabric.module.GuiMove;
import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.VibeHome;
import java.util.Collection;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/**
 * Keeps Vibe's shortcuts out of the chat and every other screen with its own input. A key that is still held when
 * the screen closes repeats as if it had just been pressed, so it has to be released before it counts again.
 */
final class ScreenKeys {
    private final Collection<KeyMapping> keys;
    private final java.util.Set<KeyMapping> held = new java.util.HashSet<>();

    ScreenKeys(Collection<KeyMapping> keys) { this.keys = keys; }

    void tick(Screen screen) {
        boolean blocked = screen != null && !(screen instanceof ClickGui) && !(screen instanceof VibeHome);
        for (KeyMapping key : keys) {
            if (blocked) {
                if (GuiMove.isPhysicallyDown(key)) held.add(key); else held.remove(key);
            } else if (!held.contains(key)) continue;
            else if (!GuiMove.isPhysicallyDown(key)) {
                held.remove(key);
                continue;
            }
            while (key.consumeClick()) { }
        }
    }
}
