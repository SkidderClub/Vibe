package dev.vibe.fabric.screen;

import dev.vibe.core.startup.GhostFrames;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.render.ShaderManager;
import dev.vibe.hud.GhostSettings;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

final class HudGhosts {
    private static final Identifier STILL = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final Identifier SPRITES = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-animation.png");
    private static final GuiPipeline TINT = ShaderManager.fragment("hud/ghost", "hud/ghost");
    private final GhostSettings settings = new GhostSettings(setting -> setting);
    final HudLayout.Element element = new HudLayout.Element("Ghosts", 12, -1, 80, 80, false, Option.legacy(settings.mode));
    final List<Option> options = settings.all.stream().filter(setting -> setting != settings.mode).map(Option::legacy).toList();

    /** The animated ghost as Vibe's logo. */
    static void logo(GuiGraphicsExtractor graphics, int x, int y, int size) {
        int frame = GhostFrames.frame(System.nanoTime() / 1_000_000L, 12), atlas = GhostFrames.CELL * GhostFrames.COLUMNS;
        graphics.blit(GuiPipeline.TEXTURED, SPRITES, x, y, frame % GhostFrames.COLUMNS * GhostFrames.CELL,
                frame / GhostFrames.COLUMNS * GhostFrames.CELL, size, size, GhostFrames.CELL, GhostFrames.CELL, atlas, atlas, 0xffffffff);
    }

    void updateBounds() { element.setSize(settings.size.getInt(), settings.size.getInt()); }

    void draw(GuiGraphicsExtractor graphics) {
        int size = settings.size.getInt();
        boolean animated = settings.mode.is("Animated");
        boolean tinted = settings.override.isEnabled();
        int color = (Math.round(settings.opacity.getFloat() * 255) << 24)
                | (tinted ? settings.color.getArgb() & 0xFFFFFF : 0xFFFFFF);
        int frame = animated ? GhostFrames.frame(System.nanoTime() / 1_000_000L, settings.speed.getDouble()) : 0;
        int cell = animated ? GhostFrames.CELL : 1;
        int atlas = animated ? cell * GhostFrames.COLUMNS : 1;
        boolean flipX = settings.flipX.isEnabled(), flipY = settings.flipY.isEnabled();
        var pose = graphics.pose();
        pose.pushMatrix().translate(flipX ? size : 0, flipY ? size : 0)
                .scale(flipX ? -1 : 1, flipY ? -1 : 1);
        try {
            graphics.blit(tinted ? TINT : GuiPipeline.TEXTURED, animated ? SPRITES : STILL, 0, 0,
                    (frame % GhostFrames.COLUMNS) * cell, (frame / GhostFrames.COLUMNS) * cell,
                    size, size, cell, cell, atlas, atlas, color);
        } finally { pose.popMatrix(); }
    }
}
