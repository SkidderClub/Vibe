package dev.vibe.fabric.screen;

import dev.vibe.fabric.mixin.EditBoxAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Native text editing with caret placement measured in the workspace font. */
public class ClickInput extends EditBox {
    private final String hint;
    private final LegacyMenuFont face;
    private final int ink, quiet, accent;

    public ClickInput(Minecraft client, String label, String hint, LegacyMenuFont face, int ink, int quiet, int accent) {
        super(client.font, Component.literal(label));
        this.hint = hint;
        this.face = face;
        this.ink = ink;
        this.quiet = quiet;
        this.accent = accent;
        setBordered(false);
    }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        String value = getValue();
        int cursor = getCursorPosition();
        float caret = face.width(value.substring(0, cursor));
        float left = getX() - offset(caret);
        int middle = getY() + getHeight() / 2, half = Math.max(2, (getHeight() - 3) / 2);
        graphics.enableScissor(getX(), getY(), getX() + getWidth(), getY() + getHeight());
        try {
            int anchor = ((EditBoxAccess)(Object)this).vibe$highlight();
            if (isFocused() && anchor != cursor) {
                float edge = left + face.width(value.substring(0, anchor));
                graphics.fill((int)Math.min(edge, left + caret), middle - half,
                        (int)Math.ceil(Math.max(edge, left + caret)), middle + half, 0xff404e7b);
            }
            face.aligned(graphics, value.isEmpty() ? hint : value, left, middle, value.isEmpty() ? quiet : ink);
            if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
                int x = Math.round(left + caret);
                graphics.fill(x, middle - half, x + 1, middle + half, accent);
            }
        } finally { graphics.disableScissor(); }
    }

    private float offset(float caret) { return Math.max(0, caret - getWidth() + 2); }

    private int indexAt(double x) {
        String value = getValue();
        double target = x - getX() + offset(face.width(value.substring(0, getCursorPosition())));
        int low = 0, high = value.codePointCount(0, value.length());
        while (low < high) {
            int middle = (low + high) / 2;
            int start = value.offsetByCodePoints(0, middle);
            int end = value.offsetByCodePoints(start, 1);
            float split = (face.width(value.substring(0, start)) + face.width(value.substring(0, end))) / 2;
            if (target < split) high = middle;
            else low = middle + 1;
        }
        return value.offsetByCodePoints(0, low);
    }

    @Override public void onClick(MouseButtonEvent event, boolean twice) {
        int index = indexAt(event.x());
        moveCursorTo(index, event.hasShiftDown());
        if (twice) {
            String value = getValue();
            int start = index, end = index;
            while (start > 0 && !Character.isWhitespace(value.charAt(start - 1))) start--;
            while (end < value.length() && !Character.isWhitespace(value.charAt(end))) end++;
            moveCursorTo(start, false);
            moveCursorTo(end, true);
        }
    }

    @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        moveCursorTo(indexAt(event.x()), true);
    }
}
