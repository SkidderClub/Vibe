package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/** Paints the menus of Simple Voice Chat in the current menu theme. Their layout and controls stay as they are. */
public final class VoiceMenus {
    private static final String SCREENS = "de.maxhenkel.voicechat.gui.", SETUP = SCREENS + "onboarding.";

    private VoiceMenus() { }

    static boolean active(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(SCREENS) && VibeFabric.HUD.voice.style.menus.isEnabled();
    }

    private static boolean active() { return active(Minecraft.getInstance().gui.screen()); }

    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        if (active()) Glass.panel(graphics, MenuBackdrops.screenTheme(), x, y, width, height);
    }

    /** The setup pages have no window of their own, only text on the world. */
    public static void setupPanel(GuiGraphicsExtractor graphics, Screen screen) {
        if (active(screen) && screen.getClass().getName().startsWith(SETUP))
            panel(graphics, screen.width / 4 - 14, 8, screen.width / 2 + 28, screen.height - 16);
    }

    /** The windows are textures drawn in slices. The panel above stands in for them, their small symbols stay. */
    public static boolean texture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        if (!texture.getNamespace().equals("voicechat") || !texture.getPath().startsWith("textures/gui/") || !active()) return false;
        if (texture.getPath().endsWith("voice_activation_slider.png")) {
            graphics.fill(x, y, x + width, y + height, Glass.alpha(Glass.activeAccent(MenuBackdrops.screenTheme()), 120));
            return true;
        }
        return width > 16;
    }

    public static boolean sprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        String name = sprite.getPath();
        if (!name.startsWith("widget/") || !sprite.getNamespace().equals("minecraft") || !active()) return false;
        var theme = MenuBackdrops.screenTheme();
        boolean hot = name.endsWith("_highlighted");
        if (name.startsWith("widget/button")) {
            Glass.buttonFace(graphics, Minecraft.getInstance().font, theme, x, y, width, height, "", "", 0, hot ? 1 : 0, false, !name.endsWith("_disabled"));
            // Dark symbols were made for Minecraft's grey buttons.
            if (width == height && theme != Glass.Theme.WIIMENU)
                Glass.round(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(1, theme.radius - 1), hot ? 0x70ffffff : 0x50ffffff);
        } else if (name.startsWith("widget/slider_handle"))
            Glass.round(graphics, x + 1, y + 2, width - 2, height - 4, Math.min(3, theme.radius), Glass.alpha(Glass.activeAccent(theme), hot ? 255 : 190));
        else if (name.startsWith("widget/slider") || name.startsWith("widget/text_field")) Glass.field(graphics, theme, x, y, width, height, hot);
        else if (name.equals("widget/scroller"))
            Glass.round(graphics, x + 1, y, width - 2, height, Math.min(2, theme.radius), Glass.alpha(Glass.activeAccent(theme), 170));
        else return name.equals("widget/scroller_background");
        return true;
    }

    /** Rows of the group, volume and device lists have three greys: normal, hovered and selected. */
    public static boolean row(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int color) {
        if (color != 0xff4a4a4a && color != 0xff5a5a5a && color != 0xff282828 || !active()) return false;
        Glass.field(graphics, MenuBackdrops.screenTheme(), left, top, right - left, bottom - top, color != 0xff4a4a4a);
        return true;
    }

    public static int text(int color) {
        return (color & 0xffffff) == 0x404040 && active() ? color & 0xff000000 | Glass.TEXT & 0xffffff : color;
    }

    /** The white buttons of the Wii menus need dark labels. */
    public static boolean inked() { return Wii.inked() && active(); }
    public static int label(int color) { return inked() ? Wii.ink(color) : color; }
}
