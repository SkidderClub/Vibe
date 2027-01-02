package dev.vibe.fabric.render;

import com.mojang.blaze3d.pipeline.PipelineBuilder;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import dev.vibe.fabric.VibeFabric;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;

/**
 * Minecraft compiles its own pipelines on worker threads while resources load. Any other pipeline compiles in the
 * frame that first draws with it, so a world used to open with dozens of stalls. This adds ours to the same load.
 */
public final class PipelineWarmup {
    private static final int LEARNED_LIMIT = 256;
    private static final Map<Supplier<RenderPipeline>, RenderPassLayout> OWN = new ConcurrentHashMap<>();
    /** Pipelines that still compiled while drawing. A resource reload drops them, so the next one prepares them too. */
    private static final Set<PipelineCache.Key> LEARNED = new LinkedHashSet<>();
    private static final List<String> HOLDERS = List.of(
            "render.ImpactRenderer", "render.NanoGlow", "render.ParticleGlow", "render.LegacyFireflies", "render.CuteVisuals$Paint",
            "render.HeldGlow", "render.HotbarItemGlow", "render.CelestialSky", "render.AuroraSky", "render.DepthFog",
            "render.WorldPostEffects", "screen.MenuCompositor", "screen.LegacyMenuPaint", "screen.HudRadar", "screen.HudHealth",
            "screen.HudGhosts");
    private static Map<PipelineCache.Key, CompiledRenderPipeline> ready = Map.of();

    private PipelineWarmup() { }

    /** A pipeline that draws onto color alone, like every full screen effect. */
    public static RenderPipeline add(RenderPipeline pipeline) {
        OWN.put(() -> pipeline, RenderPassLayouts.COLOR_ONLY);
        return pipeline;
    }

    public static GuiPipeline add(GuiPipeline pipeline) {
        OWN.put(pipeline::pipeline, RenderPassLayouts.COLOR_ONLY);
        return pipeline;
    }

    /** Called on the render thread for each pipeline that was not prepared. */
    public static void missed(PipelineCache.Key key) {
        if (LEARNED.size() < LEARNED_LIMIT && LEARNED.add(key))
            VibeFabric.LOGGER.debug("Compiled {} while drawing ({})", key.pipeline().getLocation(), key.subpass());
    }

    /** Compiles on the loader's workers. A broken pipeline only loses its head start, it never fails the reload. */
    public static CompletableFuture<Void> prepare(PipelineBuilder builder, ShaderSource source, Collection<PipelineCache.Key> vanilla,
                                                  Executor workers, Executor renderThread) {
        var known = Set.copyOf(vanilla);
        var compiled = new LinkedHashMap<PipelineCache.Key, CompiledRenderPipeline>();
        var jobs = wanted().stream().filter(key -> !known.contains(key)).map(key ->
                builder.compilePipeline(key.pipeline(), key.subpass(), source, workers).thenAcceptAsync(pending -> {
                    var pipeline = pending.finishCompile();
                    if (pipeline != null) compiled.put(key, pipeline);
                }, renderThread).exceptionally(error -> {
                    VibeFabric.LOGGER.warn("Could not prepare {}", key.pipeline().getLocation(), error);
                    return null;
                })).toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(jobs).thenRunAsync(() -> {
            // A reload that failed after this point left its pipelines behind.
            ready.values().forEach(CompiledRenderPipeline::close);
            ready = compiled;
        }, renderThread);
    }

    /** Hands the prepared pipelines to the cache that the finished reload starts to use. */
    public static void install(PipelineCache cache) {
        ready.forEach(cache::insert);
        ready = Map.of();
    }

    private static Set<PipelineCache.Key> wanted() {
        for (String holder : HOLDERS) try {
            Class.forName("dev.vibe.fabric." + holder, true, PipelineWarmup.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError error) {
            VibeFabric.LOGGER.warn("Could not prepare the pipelines of {}", holder, error);
        }
        var keys = new LinkedHashSet<PipelineCache.Key>();
        OWN.forEach((pipeline, layout) -> keys.add(new PipelineCache.Key(pipeline.get(), layout.subpass(0))));
        // Our world overlays are gizmos, which Minecraft otherwise only draws in its debug views.
        for (var variant : List.of(DebugPrimitiveRenderPipelineVariant.POINTS, DebugPrimitiveRenderPipelineVariant.QUADS,
                DebugPrimitiveRenderPipelineVariant.TRIANGLE_FAN))
            keys.add(new PipelineCache.Key(RenderPipelines.debugPrimitive(
                    new RenderPipelines.DebugPrimitiveParameters(variant, null)), RenderPassLayouts.COLOR_DEPTH.subpass(0)));
        if (FabricLoader.getInstance().isModLoaded("sodium")) try {
            for (var pipeline : SodiumPipelines.terrain())
                keys.add(new PipelineCache.Key(pipeline, RenderPassLayouts.COLOR_DEPTH.subpass(0)));
        } catch (RuntimeException | LinkageError error) {
            VibeFabric.LOGGER.debug("This Sodium build prepares its terrain while drawing", error);
        }
        keys.addAll(LEARNED);
        return keys;
    }
}
