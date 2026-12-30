package dev.vibe.fabric.screen;

import dev.vibe.fabric.module.Modules.Option;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A HUD element of an extension. The HUD editor moves, scales and saves it like Vibe's own. */
public abstract class HudAddon {
    public final HudLayout.Element element;

    protected HudAddon(String name, int x, int y, int width, int height, boolean shown) {
        element = new HudLayout.Element(name, x, y, width, height, shown);
    }

    public List<Option> options() { return List.of(); }

    /** False leaves the element out, except in the editor. */
    public boolean hasContent(Minecraft client) { return true; }

    /** Draw above in-game screens so their backgrounds cannot cover this element. */
    public boolean drawsOverScreens() { return false; }

    /** Called before drawing. Change the size with {@code element.setSize}. */
    public void measure(Minecraft client, boolean preview) { }

    /** Draws from 0, 0 to the size of the element. */
    public abstract void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview);
}
