package dev.vibe.fabric.screen;

import dev.vibe.fabric.VibeFabric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Legacy's compact two-column DebugInfo panel. */
public final class DebugInfoHud {
    private static final int PAD_X = 7, PAD_Y = 6, COLUMN_GAP = 14, ROW_HEIGHT = 10, HEADER_HEIGHT = 13;
    private static final String TITLE = "DEBUG INFO";

    private DebugInfoHud() { }

    public static void render(GuiGraphicsExtractor graphics) {
        var settings = VibeFabric.MODULES.debugInfo;
        var entries = settings.entries();
        var client = Minecraft.getInstance();
        if (!settings.module.active() || entries.isEmpty() || client.player == null
                || client.gui.screen() instanceof HudEditor
                || settings.hideInF3.on() && client.getDebugOverlay().showDebugScreen()) return;
        var font = client.font;
        int labelWidth = 0, valueWidth = 0;
        for (var entry : entries) {
            labelWidth = Math.max(labelWidth, font.width(entry.label));
            valueWidth = Math.max(valueWidth, font.width(entry.value));
        }
        int content = labelWidth + COLUMN_GAP + valueWidth;
        if (settings.header.on()) content = Math.max(content, font.width(TITLE) + 10);
        int width = content + 2 * PAD_X;
        int height = entries.size() * ROW_HEIGHT + 2 * PAD_Y + (settings.header.on() ? HEADER_HEIGHT : 0);
        float scale = (float)settings.scale.decimal();
        String corner = settings.position.value();
        float availableX = graphics.guiWidth() - width * scale, availableY = graphics.guiHeight() - height * scale;
        float x = corner.endsWith("Right") ? availableX - settings.offsetX.number() : settings.offsetX.number();
        float y = corner.startsWith("Bottom") ? availableY - settings.offsetY.number() : settings.offsetY.number();
        var pose = graphics.pose();
        pose.pushMatrix().translate(Math.max(2, Math.min(availableX - 2, x)),
                Math.max(2, Math.min(availableY - 2, y))).scale(scale);
        try {
            int accent = settings.accent.argb(), alpha = settings.backgroundAlpha.number();
            if (settings.background.on() && alpha > 0) {
                Glass.round(graphics, -1, -1, width + 2, height + 2, 6, Math.round(alpha * .45f) << 24 | accent & 0xffffff);
                Glass.round(graphics, 0, 0, width, height, 5, alpha << 24 | 0x0b0f17);
            }
            int row = PAD_Y;
            if (settings.header.on()) {
                graphics.fill(PAD_X, row + 1, PAD_X + 2, row + 8, accent);
                graphics.text(font, TITLE, PAD_X + 6, row, 0xfff8fafc, true);
                graphics.fill(PAD_X, row + 10, width - PAD_X, row + 11, Math.max(40, alpha / 3) << 24 | accent & 0xffffff);
                row += HEADER_HEIGHT;
            }
            for (var entry : entries) {
                graphics.text(font, entry.label, PAD_X, row, 0xff9aa8ba, true);
                graphics.text(font, entry.value, width - PAD_X - font.width(entry.value), row, entry.valueColor, true);
                row += ROW_HEIGHT;
            }
        } finally {
            pose.popMatrix();
        }
    }
}
