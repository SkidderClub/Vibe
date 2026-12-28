package dev.vibe.extension.clickgui;

import dev.vibe.fabric.screen.ClickGui;
import dev.vibe.fabric.screen.ClickThemeDesign;
import dev.vibe.fabric.screen.ClickView;
import dev.vibe.fabric.screen.Glass;

/** A chat about the selected module. */
final class CodexDesign extends ClickThemeDesign {
    CodexDesign() {
        super(Glass.Theme.CODEX, Layout.DROPDOWN, Glass.Theme.CODEX.canvas, Glass.Theme.CODEX.control, 0xff37394f, 0xfff0f1f5, 0xffa4a4ab, Glass.Theme.CODEX.accent);
    }

    @Override public ClickView view(ClickGui gui) { return new CodexClickView(gui); }
}
