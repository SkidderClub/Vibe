#version 120

uniform sampler2D Mask;
uniform sampler2D MaskDepth;
uniform sampler2D SceneDepth;
uniform sampler2D Field;
uniform vec2 Size;
uniform vec2 FieldSize;
uniform int ClipScene;
uniform int Waves;
uniform float Reach;
uniform float Softness;
uniform float Strength;
uniform float Spacing;
uniform float Width;
uniform float Travel;
varying vec2 UV;

void main() {
    vec4 nearest = texture2D(Field, UV);
    if (nearest.a < 0.5 || texture2D(MaskDepth, UV).r < 1.0) discard;
    vec2 offset = floor(nearest.rg * 255.0 + 0.5) - 128.0;
    vec2 seed = (floor(UV * FieldSize) + 0.5 + offset) / FieldSize;
    vec2 delta = (UV - seed) * Size;
    float distance = max(0.0, length(delta) - 0.5);
    if (distance > Reach) discard;
    if (ClipScene != 0 && texture2D(MaskDepth, seed).r > texture2D(SceneDepth, UV).r + 0.000001) discard;
    vec4 color = texture2D(Mask, seed);
    if (color.a < 0.002) discard;
    vec3 tint = color.rgb / color.a;

    float alpha;
    float fade = 1.0 - smoothstep(Reach * 0.38, Reach, distance);
    if (Waves == 1) {
        float band = abs(mod(distance - Travel + Spacing * 0.5, Spacing) - Spacing * 0.5);
        float crest = 1.0 - smoothstep(max(0.0, Width * 0.5 - 0.55), Width * 0.5 + 0.65, band);
        float halo = 0.16 * exp(-band * band / max(0.5, Width * Width));
        alpha = (crest + halo) * fade * smoothstep(0.15, 2.8, distance);
        tint = mix(tint, vec3(1.0), crest * 0.16);
    } else {
        float falloff = exp(-mix(2.5, 6.0, Softness) * distance / Reach);
        alpha = Strength * falloff * fade;
        tint = mix(tint, vec3(1.0), 0.14 * falloff);
    }
    gl_FragColor = vec4(tint, color.a * clamp(alpha, 0.0, 1.0));
}
