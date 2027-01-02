package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.List;
import java.util.stream.Stream;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.minecraft.client.Minecraft;

/** Only loaded with Sodium. Its terrain pipelines are the slowest to compile and every world needs them. */
final class SodiumPipelines {
    private SodiumPipelines() { }

    /** The same parameters as ShaderChunkRenderer.begin, whose cache then returns these pipelines. */
    static List<RenderPipeline> terrain() {
        var client = Minecraft.getInstance();
        boolean fog = client.options.improvedFog().get(), sphericalFog = SodiumClientMod.options().performance.useSphericalRenderFog;
        // Improved transparency draws the terrain in stages that Sodium sets up itself.
        if (client.options.improvedTransparency().get()) return List.of();
        return Stream.of(DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT, DefaultTerrainRenderPasses.TRANSLUCENT)
                .map(pass -> SodiumTerrainPipelines.compileProgram(new ShaderCompilationParameters(
                        pass, null, fog, false, false, sphericalFog, ChunkMeshFormats.COMPACT))).toList();
    }
}
