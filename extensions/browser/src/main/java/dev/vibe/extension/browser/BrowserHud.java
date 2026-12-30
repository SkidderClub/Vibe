package dev.vibe.extension.browser;

import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.Glass;
import dev.vibe.fabric.screen.HudAddon;
import dev.vibe.fabric.screen.HudPrimitives;
import dev.vibe.fabric.screen.LegacyMenuFont;
import dev.vibe.language.LanguageManager;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shows the video of the open page, or the page itself, while you play. */
final class BrowserHud extends HudAddon {
    private static final int FRAME = 4;
    private final BrowserExtension browser;
    private final Option content = Option.choice("Browser Content", "Video", "Video", "Whole Page");
    private final Option width = Option.number("Browser Width", 240, 100, 640, 5);
    private final Option frame = Option.toggle("Browser Frame", true);
    private float ratio = 9 / 16f;

    BrowserHud(BrowserExtension browser) {
        super("Browser", 9, 110, 248, 143, true);
        this.browser = browser;
    }

    boolean videoOnly() { return content.value().equals("Video"); }
    int contentWidth() { return width.number(); }

    @Override public List<Option> options() { return List.of(content, width, frame); }

    @Override public boolean drawsOverScreens() { return true; }

    @Override public boolean hasContent(Minecraft client) {
        if (client.gui.screen() instanceof BrowserScreen || !browser.firefox().running()) return false;
        var picture = browser.firefox().picture;
        // The last picture may still be the whole page of the browser screen.
        return picture.width() > 0 && (!videoOnly() || picture.video() && browser.firefox().state().video());
    }

    @Override public void measure(Minecraft client, boolean preview) {
        var picture = browser.firefox().picture;
        if (hasContent(client)) ratio = Math.clamp((float)picture.height() / picture.width(), .2f, 2f);
        int margin = margin();
        element.setSize(width.number() + 2 * margin, Math.max(1, Math.round(width.number() * ratio)) + 2 * margin);
    }

    private int margin() { return frame.on() && !element.theme().equals("Windows XP") ? FRAME : 0; }

    @Override public void draw(GuiGraphicsExtractor graphics, Minecraft client, boolean preview) {
        int margin = margin(), w = element.baseWidth(), h = element.baseHeight();
        if (margin > 0) HudPrimitives.surface(graphics, element, 0, 0, w, h);
        if (hasContent(client) && browser.firefox().picture.draw(graphics, margin, margin, w - 2 * margin, h - 2 * margin)) return;
        if (!preview) return;
        graphics.fill(margin, margin, w - margin, h - margin, 0xff10131a);
        LegacyMenuFont.SMALL.centered(graphics, LegacyMenuFont.SMALL.fit(LanguageManager.translate("Play a video in the Browser module"), w - 12),
                0, 0, w, h, Glass.MUTED);
    }
}
