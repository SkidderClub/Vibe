package dev.vibe.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Apply the same section-local transform in both terrain renderers. */
@Mixin(ShaderManager.class)
abstract class ChunkShaderMixin {
    @ModifyExpressionValue(method = {"loadInclude", "lambda$listAllIncludes$0"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
    private static String vibe$sodiumGlobals(String source, @Local(argsOnly = true) Identifier path) {
        if (!path.getNamespace().equals("sodium") || !path.getPath().equals("shaders/include/globals.glsl")) return source;
        return source.replace("bool u_UseRGSS;", """
                bool u_UseRGSS;
                float vibe_ChunkInverseDuration;
                int vibe_ChunkMode;
                float vibe_ChunkDistance;
                float vibe_ChunkEnabledMillis;
                """);
    }

    @ModifyExpressionValue(method = "loadShader", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
    private static String vibe$terrainMotion(String source, @Local(argsOnly = true) Identifier path) {
        if (path.getNamespace().equals("sodium") && path.getPath().equals("shaders/blocks/block_layer_opaque.vsh")) {
            return source.replace("// Transform the vertex position into model-view-projection space", """
                    float age = float(u_CurrentTime - chunkFade);
                    if (vibe_ChunkMode != 0 && chunkFade >= 0) {
                        v_fadeFactor = 1.0;
                        if (age >= 0.0 && age <= vibe_ChunkEnabledMillis) {
                            float remaining = 1.0 - clamp(age * vibe_ChunkInverseDuration, 0.0, 1.0);
                            remaining = remaining * remaining * remaining;
                            float offset = remaining * vibe_ChunkDistance;
                            if (vibe_ChunkMode == 1) position.y -= offset;
                            else if (vibe_ChunkMode == 2) position.y += offset;
                            else if (vibe_ChunkMode == 3) position.x += offset;
                            else if (vibe_ChunkMode == 4) {
                                vec3 pivot = vec3(8.0, 0.0, 8.0);
                                position += (pivot - _vert_position) * min(remaining, 0.999);
                            }
                            v_FragDistance = getFragDistance(position);
                        }
                    }
                    """);
        }
        if (!path.getNamespace().equals("minecraft") || !path.getPath().equals("shaders/core/terrain.vsh")) return source;
        return source.replace("gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);", """
                float visibility = ChunkVisibility;
                if (visibility < 0.0) {
                    float encoded = -visibility;
                    int code = int(floor(encoded));
                    int mode = code / 64;
                    float remaining = fract(encoded) * 2.0;
                    float offset = float(code % 64) * remaining;
                    if (mode == 1) pos.y -= offset;
                    else if (mode == 2) pos.y += offset;
                    else if (mode == 3) pos.x += offset;
                    else if (mode == 4) pos += (vec3(8.0, 0.0, 8.0) - vertexData.position) * min(remaining, 0.999);
                    visibility = 1.0;
                }
                gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
                """).replace("mix(1.0, ChunkVisibility,", "mix(1.0, visibility,");
    }
}
