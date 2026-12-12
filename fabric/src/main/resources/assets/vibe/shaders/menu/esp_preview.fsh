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

void main() {
    vec4 base = model(texCoord0);
    ivec4 code = ivec4(vertexColor * 255.0 + .5);
    int flags = code.r & 15, mode = (code.r >> 4) & 3;
    int palette = min(4, code.b >> 4);
    float strength = float(code.b & 15) / 10.0;
    float time = float(code.a * 256 + code.g) / 60.0;
    vec2 pixel = 1.0 / vec2(textureSize(Sampler0, 0));
    float inside = step(.45, base.a);
    float distancePx = 99.0;
    for (int ring = 0; ring < 18 && inside == 0.0 && distancePx == 99.0; ++ring) {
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
