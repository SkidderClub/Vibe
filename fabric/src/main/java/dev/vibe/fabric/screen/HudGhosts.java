package dev.vibe.fabric.screen;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.vibe.core.startup.GhostFrames;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.hud.GhostSettings;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

final class HudGhosts {
    private static final Identifier STILL = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-static.png");
    private static final Identifier SPRITES = Identifier.fromNamespaceAndPath("vibe", "branding/ghost-animation.png");
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("vibe", "hud/ghost");
    private static final GuiPipeline TINT = GuiPipeline.of(() -> RenderPipeline.builder()
            .withLocation(SHADER).withVertexShader("core/position_tex_color").withFragmentShader(SHADER)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false).build());
    private final GhostSettings settings = new GhostSettings(setting -> setting);
    final HudLayout.Element element = new HudLayout.Element("Ghosts", 12, -1, 80, 80, false, Option.legacy(settings.mode));
    final List<Option> options = settings.all.stream().filter(setting -> setting != settings.mode).map(Option::legacy).toList();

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
