package dev.vibe.fabric.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** A ClickGUI workspace that a theme brings itself. */
public interface ClickView {
    void init(Minecraft client);
    void background(GuiGraphicsExtractor g);
    void draw(GuiGraphicsExtractor g);
    boolean scroll(double x, double y, double amount);
    /** A click that hit none of the workspace's widgets. */
    boolean press(MouseButtonEvent event, boolean twice);
    boolean drag(MouseButtonEvent event);
    boolean release(MouseButtonEvent event);
    boolean keyPressed(KeyEvent event);
    /** Whether an open menu takes clicks before the widgets do. */
    default boolean menuOpen() { return false; }
    /** Draws an open menu above the widgets. */
    default void drawMenu(GuiGraphicsExtractor g) { }
}
