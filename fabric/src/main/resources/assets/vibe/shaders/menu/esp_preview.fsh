#version 330
#extension GL_ARB_separate_shader_objects : require
#include <vibe:esp_effects.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
#define MaterialSampler Sampler1
#define Mask Sampler0
#define Scene Sampler0
#include <vibe:esp_legacy.glsl>
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

vec4 model(vec2 uv) { return texture(Sampler0, clamp(uv, vec2(.001), vec2(.999))); }

// GUI models don't have the world's distance texture. Search complete square
// rings near the rim, then space the samples out across the softer halo.
float nanoDistance(vec2 uv, vec2 pixel, float limit) {
    float best = 99.0;
    for (int r = 1; r <= 52; r += max(1, r / 5)) {
        if (float(r) > min(limit, best)) break;
        int stepPx = max(1, r / 3);
        for (int i = -r; i < r; i += stepPx) {
            vec2 d = vec2(r, i);
            if (model(uv + d * pixel).a > .45 || model(uv - d * pixel).a > .45 ||
                    model(uv + vec2(-d.y,d.x) * pixel).a > .45 || model(uv - vec2(-d.y,d.x) * pixel).a > .45)
                best = min(best, length(d));
        }
    }
    return best - .5;
}

void main() {
    vec4 base = model(texCoord0);
    ivec4 code = ivec4(vertexColor * 255.0 + .5);
    float time = float(code.a * 256 + code.g) / 60.0;
    vec2 pixel = 1.0 / vec2(textureSize(Sampler0, 0));
    float inside = step(.45, base.a);
    float distancePx = 99.0;
    bool nano = (code.r & 64) != 0;
    if (nano && inside == 0.0) {
        vec4 controls = param(code.b,86);
        float reach = (code.r & 31) != 0 ? 52.0 : ceil(controls.r * 6.0 + controls.g * 36.0 + 1.0);
        distancePx = nanoDistance(texCoord0, pixel, reach);
    }
    for (int ring = 0; !nano && ring < 18 && inside == 0.0 && distancePx == 99.0; ++ring) {
        float radius = ring == 0 ? 1.5 : float(ring) * 3.0;
        for (int i = 0; i < 8; ++i) {
            if (model(texCoord0 + DIRECTIONS[i] * pixel * radius).a > .45) {
                float lo = max(0.0,radius-3.0), hi = radius;
                for (int j=0;j<3;j++) {
                    float d = (lo+hi)*.5;
                    if (model(texCoord0+DIRECTIONS[i]*pixel*d).a>.45) hi=d; else lo=d;
                }
                distancePx = hi;
                break;
            }
        }
    }
    vec4 overlay = legacyEsp(code.rgb,texCoord0,time,inside>.5,distancePx);
    fragColor = vec4(overlay.rgb * overlay.a + base.rgb * (1.0 - overlay.a),
                     overlay.a + base.a * (1.0 - overlay.a));
}
