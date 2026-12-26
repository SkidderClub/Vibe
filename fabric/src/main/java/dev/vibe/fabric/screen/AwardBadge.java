package dev.vibe.fabric.screen;

import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The advancement's item in a frame for its type: a tile for tasks, a ring for goals and a starred diamond for challenges. */
record AwardBadge(ItemStack icon, AdvancementType type, String header) {
    static AwardBadge of(DisplayInfo display) {
        return new AwardBadge(display.icon().create(), display.type(), display.type().getDisplayName().getString());
    }

    static AwardBadge sample() {
        // Items have no components before a world is loaded.
        return new AwardBadge(Minecraft.getInstance().level == null ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND),
                AdvancementType.TASK, AdvancementType.TASK.getDisplayName().getString());
    }

    int color() {
        return switch (type) {
            case TASK -> 0xffffcf5c;
            case GOAL -> 0xff63d2ff;
            case CHALLENGE -> 0xffd68cff;
        };
    }

    void draw(GuiGraphicsExtractor g, float centerX, float centerY, int size, float opacity, long age) {
        if (opacity <= .02f) return;
        int color = color(), half = size / 2;
        int fill = HudPrimitives.alpha(ClickThemeDesign.alpha(ClickThemeDesign.mix(0xff10131a, color, .2f), 215), opacity);
        int edge = HudPrimitives.alpha(ClickThemeDesign.alpha(color, 225), opacity);
        g.pose().pushMatrix().translate(centerX, centerY).scale(pop(age));
        try {
            // One bright ring runs outwards as the card arrives.
            float wave = Math.clamp((age - 120) / 520f, 0, 1);
            if (wave > 0 && wave < 1) {
                int reach = half + Math.round(wave * 9);
                Glass.roundOutline(g, -reach, -reach, reach * 2, reach * 2, type == AdvancementType.GOAL ? reach : 7 + Math.round(wave * 5), 1,
                        HudPrimitives.alpha(color, opacity * (1 - wave) * .7f));
            }
            if (type == AdvancementType.CHALLENGE) {
                g.pose().pushMatrix().rotate((float)Math.PI / 4);
                int side = Math.round(size * .42f);
                frame(g, side, 4, fill, edge);
                g.pose().popMatrix();
            } else frame(g, half, type == AdvancementType.GOAL ? half : 7, fill, edge);
            item(g, 0, 0, opacity);
            if (type == AdvancementType.CHALLENGE) for (int i = 0; i < 3; i++) {
                float blink = .5f + .5f * (float)Math.sin(age / 260d + i * 2.1);
                float angle = -.7f + i * 2.1f;
                LegacyMenuPaint.particle(g, "Stars", (float)Math.cos(angle) * half, (float)Math.sin(angle) * half,
                        1.4f + blink * 1.4f, 0, 0, HudPrimitives.alpha(0xfffff0ff, opacity * (.25f + .75f * blink)));
            }
        } finally { g.pose().popMatrix(); }
    }

    /** Items cannot fade, so they shrink with the card instead. */
    void item(GuiGraphicsExtractor g, float centerX, float centerY, float opacity) {
        if (icon.isEmpty() || opacity <= .1f) return;
        g.pose().pushMatrix().translate(centerX, centerY).scale(Math.min(1, opacity));
        try { g.fakeItem(icon, -8, -8); }
        finally { g.pose().popMatrix(); }
    }

    private static void frame(GuiGraphicsExtractor g, int half, int radius, int fill, int edge) {
        Glass.round(g, -half, -half, half * 2, half * 2, radius, fill);
        Glass.roundOutline(g, -half, -half, half * 2, half * 2, radius, 1, edge);
    }

    /** Grows slightly past its size and settles. */
    private static float pop(long age) {
        float t = Math.clamp(age / 420f, 0, 1) - 1;
        return 1 + 2.7f * t * t * t + 1.7f * t * t;
    }
}
