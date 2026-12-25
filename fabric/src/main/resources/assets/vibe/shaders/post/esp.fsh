#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
#include <vibe:esp_effects.glsl>

uniform sampler2D InSampler;
uniform sampler2D SceneSampler;
uniform sampler2D SceneDepthSampler;

uniform sampler2D FieldSampler;
uniform sampler2D MaterialSampler;
#define Mask InSampler
#define Scene SceneSampler
#include <vibe:esp_legacy.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

bool encoded(vec4 color) {
    ivec3 data = ivec3(color.rgb * 255.0 + .5);
    return color.a > .45 && ((data.g == 231 && data.r >= 65 && data.r < 128 && (data.r & 15) > 0)
            || ((data.g == 231 || data.g == 232 || (data.b & 7) == 3 && data.g > 200 && data.g < 231) && data.r >= 128 && (data.b & 7) < 5 && (data.r & 95) != 0));
}

void main() {
    vec2 px = 1.0 / vec2(textureSize(InSampler,0));
    vec4 center = texture(InSampler, texCoord);
    vec4 mark = center;
    vec2 sampleUv = texCoord;
    float distancePx = 99.0;
    float edge = 0.0;
    vec3 vanilla = vec3(0);
    float vanillaEdge = 0.0;
    for (int i = 0; i < 8; ++i) {
        vec4 tap = texture(InSampler, texCoord + DIRECTIONS[i] * px * 1.5);
        if (encoded(tap)) {
            if (!encoded(mark)) {
                mark = tap;
                sampleUv = texCoord + DIRECTIONS[i] * px * 1.5;
            }
            distancePx = 1.5;
        } else if (tap.a > .4) {
            vanilla = tap.rgb;
            if (center.a < .4) vanillaEdge = 1.0;
        }
        edge = max(edge, abs(center.a - tap.a));
    }
    vec4 nearest = texture(FieldSampler,texCoord);
    if (!encoded(center) && nearest.a > .5) {
        vec2 delta = floor(nearest.rg*255.0+.5)-128.0;
        vec4 seed = texture(InSampler, texCoord+delta*px);
        if (encoded(seed)) {
            mark = seed;
            sampleUv = texCoord + delta * px;
            distancePx = max(0.0, length(delta)-.5);
        }
    }
    if (!encoded(mark)) {
        fragColor = vec4(center.a > .45 ? center.rgb : vanilla, max(vanillaEdge, center.a * edge));
        return;
    }
    ivec3 code = ivec3(mark.rgb * 255.0 + .5);
    int flags = code.r & 15, mode = (code.r >> 4) & 3;
    int palette = min(4, code.b >> 4);
    float strength = float(code.b & 15) / 10.0;
    float time = GameTime * 1200.0;
    float inside = encoded(center) ? 1.0 : 0.0;
    if (code.r >= 128) {
        int depth = ((int(round(mark.a * 255.0)) & 127) << 5) | (code.b >> 3);
        float sceneDepth = texture(SceneDepthSampler, sampleUv).r;
        if (depth < 4095) {
            float outlineDepth = exp2(-float(depth) / 170.0);
            // Both buffers include parts of the model. A small view-space
            // tolerance prevents its outer skin from occluding its inner skin.
            float separation = 0.05 * (1.0 / outlineDepth - 1.0 / max(sceneDepth, exp2(-24.0)));
            int kind = code.b & 7;
            float tolerance = kind == 3 ? 0.32 : kind == 4 ? 0.08 : 0.38;
            code.r = (code.r & ~32) | (separation > tolerance ? 32 : 0);
        }
        code.b &= 7;
        fragColor = legacyEsp(code,texCoord,time,inside > .5,distancePx);
        // Chests keep their distance fade in the green marker.
        if (code.b == 3) fragColor.a *= clamp(float(code.g - 200) / 31.0, 0.0, 1.0);
        return;
    }
    vec3 refracted = vec3(0.0);
    if ((flags & 8) != 0) refracted = texture(SceneSampler, texCoord + refractionOffset(texCoord, time) * px).rgb;
    fragColor = espEffect(flags, mode, palette, strength, time, texCoord, inside, distancePx, refracted);
}
