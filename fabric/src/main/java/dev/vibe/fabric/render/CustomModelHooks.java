package dev.vibe.fabric.render;

/** Carries the custom model of a sword from the item to the place where its layers are drawn. */
public final class CustomModelHooks {
    private CustomModelHooks() { }

    public interface SwordRenderFlag { void vibe$sword(int slot); }

    /** The slot of the item being drawn, or -1 for the vanilla model. */
    public static final ThreadLocal<Integer> SWORD_SCOPE = ThreadLocal.withInitial(() -> -1);
}
