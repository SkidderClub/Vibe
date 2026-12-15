package dev.vibe.fabric.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Bridges native container coordinates and the screen coordinates used by the mouse and renderer. */
public final class ContainerScale {
    private ContainerScale() { }

    public interface Viewport {
        float vibe$zoom();
    }

    public interface Dimensions {
        int vibe$imageWidth();
        int vibe$imageHeight();
    }

    public interface Graphics {
        void vibe$zoom(float scale);
    }

    public static float effective(Screen screen, int width, int height) {
        if (!(screen instanceof Dimensions panel)) return 1;
        float scale = ThemedContainers.requestedScale(screen);
        if (scale == 1) return 1;
        return Math.max(1, Math.min(scale, Math.min(width / (panel.vibe$imageWidth() + 16f),
                height / (panel.vibe$imageHeight() + 16f))));
    }

    public static float current(Screen screen) { return ((Viewport)screen).vibe$zoom(); }

    public static MouseButtonEvent mouse(MouseButtonEvent event, float scale) {
        return scale == 1 ? event : new MouseButtonEvent(event.x() / scale, event.y() / scale, event.buttonInfo());
    }

    public static void extract(GuiGraphicsExtractor graphics, float scale, Runnable render) {
        if (scale == 1) {
            render.run();
            return;
        }
        var viewport = (Graphics)graphics;
        viewport.vibe$zoom(scale);
        graphics.pose().pushMatrix().scale(scale);
        try {
            render.run();
        } finally {
            graphics.pose().popMatrix();
            viewport.vibe$zoom(1);
        }
    }
}
