package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.module.Modules.Module;
import dev.vibe.language.LanguageManager;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The card beside a hovered module: its name, key and what it does, in the colours of the open ClickGUI. */
public final class ModuleHint {
    private static final long DELAY = 350_000_000L, FADE = 120_000_000L, WARM = 250_000_000L;

    /** Sizes are pixels of the 216 px reference panel, multiplied by the scale. */
    public record Look(LegacyMenuFont title, LegacyMenuFont body, LegacyMenuFont key, float scale, float radius,
                int surface, int accent, int accentEnd, int text, int muted) { }

    private Module hovered, shown;
    private int left, top, right, bottom;
    private boolean beside;
    private long since, visibleAt;

    /** Called by the hovered row every frame. A card beside its row leaves the rest of the list readable. */
    public void over(Module module, int x, int y, int w, int h, boolean beside) {
        hovered = module;
        left = x;
        top = y;
        right = x + w;
        bottom = y + h;
        this.beside = beside;
    }

    public void draw(GuiGraphicsExtractor g, Look look, boolean quiet) {
        Module module = quiet ? null : hovered;
        hovered = null;
        long now = System.nanoTime();
        if (module != shown) {
            shown = module;
            // Moving along the list swaps the card at once. Only the first one waits.
            since = now - visibleAt < WARM ? now - DELAY - FADE : now;
        }
        if (module == null || now - since < DELAY) return;
        visibleAt = now;
        float fade = Math.clamp((now - since - DELAY) / (float)FADE, 0, 1);
        paint(g, look, module, fade * (2 - fade));
    }

    private void paint(GuiGraphicsExtractor g, Look look, Module module, float fade) {
        float s = look.scale;
        int pad = px(12, s), icon = px(18, s), gap = px(7, s), line = px(20, s), header = px(22, s), limit = px(250, s);
        String name = module.name(), bind = VibeFabric.moduleKeyLabel(module);
        if (bind.equals("Unbound")) bind = "";
        int chip = bind.isEmpty() ? 0 : (int)Math.ceil(look.key.width(bind)) + px(12, s);
        int heading = icon + gap + (int)Math.ceil(look.title.width(name)) + (chip == 0 ? 0 : chip + px(14, s));
        String text = LanguageManager.translate(module.description());
        List<String> lines = text.isBlank() ? List.of() : look.body.wrap(text, Math.max(limit, heading));
        String aliases = module.aliases().isEmpty() ? "" : "Aliases: " + String.join(", ", module.aliases());
        int inner = Math.max(heading, (int)Math.ceil(lines.stream().mapToDouble(look.body::width).max().orElse(0)));
        inner = Math.min(Math.max(inner, (int)Math.ceil(look.key.width(aliases))), g.guiWidth() - 2 * pad);
        int w = inner + 2 * pad;
        int h = 2 * pad + header + (lines.isEmpty() ? 0 : px(5, s) + line * lines.size()) + (aliases.isEmpty() ? 0 : line);
        int space = px(12, s), x, y;
        if (beside) {
            x = right + space;
            if (x + w > g.guiWidth()) x = left - space - w;
            y = (top + bottom - header) / 2 - pad;
        } else {
            x = g.mouseX() + space;
            y = bottom + px(6, s);
            if (y + h > g.guiHeight()) y = top - px(6, s) - h;
        }
        x = Math.clamp(x, 0, Math.max(0, g.guiWidth() - w));
        y = Math.clamp(y, 0, Math.max(0, g.guiHeight() - h));

        g.nextStratum();
        for (int i = 3; i > 0; i--) {
            float spread = i * 3 * s;
            PanelStyle.box(g, x - spread, y - spread + 3 * s, w + 2 * spread, h + 2 * spread, look.radius + spread, fade(0x26000000, fade));
        }
        PanelStyle.box(g, x, y, w, h, look.radius, fade(look.surface, fade));
        float edge = Math.max(.5f, s);
        LegacyMenuPaint.outlineGradient(g, x + edge / 2, y + edge / 2, w - edge, h - edge, Math.max(0, look.radius - edge / 2), edge,
                fade(ClickThemeDesign.alpha(look.accent, 150), fade), fade(ClickThemeDesign.alpha(look.accentEnd, 60), fade));
        float middle = y + pad + header / 2f;
        PanelStyle.categoryIcon(g, module.category(), x + pad + icon / 2f, middle, icon, fade(look.accent, fade));
        int nameLeft = x + pad + icon + gap;
        look.title.aligned(g, look.title.fit(name, x + w - pad - nameLeft - chip), nameLeft, middle, fade(look.text, fade));
        if (chip > 0) {
            int chipH = px(18, s);
            PanelStyle.box(g, x + w - pad - chip, middle - chipH / 2f, chip, chipH, Math.min(look.radius, 5 * s),
                    fade(ClickThemeDesign.alpha(look.accent, 46), fade));
            look.key.centered(g, bind, x + w - pad - chip, middle - chipH / 2f, chip, chipH, fade(look.text, fade));
        }
        float row = y + pad + header + px(5, s) + line / 2f;
        for (String value : lines) {
            look.body.aligned(g, value, x + pad, row, fade(look.muted, fade));
            row += line;
        }
        if (!aliases.isEmpty()) look.key.aligned(g, look.key.fit(aliases, inner), x + pad, row, fade(ClickThemeDesign.alpha(look.muted, 150), fade));
    }

    private static int px(float size, float scale) { return Math.max(1, Math.round(size * scale)); }
    private static int fade(int color, float amount) { return ClickThemeDesign.alpha(color, Math.round((color >>> 24) * amount)); }
}
