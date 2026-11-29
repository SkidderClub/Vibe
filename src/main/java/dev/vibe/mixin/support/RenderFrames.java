package dev.vibe.mixin.support;

import java.util.ArrayDeque;

/**
 * Per-render-call frame stack shared by the model and layer mixins.
 *
 * <p>A redirect handler is static (it must receive the {@code ModelRenderer}) and therefore
 * cannot read the enclosing method's parameters. The frame is captured on entry and popped on
 * exit, so nested renders - armour layers render a second model apart - still see their own
 * entity. Everything runs on the client render thread.
 */
public final class RenderFrames {

    private static final ArrayDeque<Object[]> FRAMES = new ArrayDeque<Object[]>();

    private RenderFrames() { }

    public static void push(Object model, Object entity) {
        // A throw out of a render method would otherwise leak frames forever.
        if (FRAMES.size() > 64) FRAMES.clear();
        FRAMES.push(new Object[] {model, entity});
    }

    public static void pop() {
        if (!FRAMES.isEmpty()) FRAMES.pop();
    }

    public static Object model() {
        Object[] frame = FRAMES.peek();
        return frame == null ? null : frame[0];
    }

    public static Object entity() {
        Object[] frame = FRAMES.peek();
        return frame == null ? null : frame[1];
    }
}
