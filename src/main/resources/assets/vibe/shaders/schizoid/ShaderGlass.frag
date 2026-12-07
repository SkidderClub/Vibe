#version 120

uniform sampler2D Mask;
uniform sampler2D Scene;
uniform vec2 Size;
uniform float Refraction;
uniform float Frost;
uniform float TintStrength;
uniform float RimWidth;
uniform float RimStrength;
varying vec2 UV;
#include "ShaderEspOcclusion.glsl"

void main() {
    vec4 mask = texture2D(Mask, UV);
    if (mask.a < 0.002) discard;

    vec2 stepSize = RimWidth / Size;
    float left = texture2D(Mask, UV - vec2(stepSize.x, 0.0)).a;
    float right = texture2D(Mask, UV + vec2(stepSize.x, 0.0)).a;
    float bottom = texture2D(Mask, UV - vec2(0.0, stepSize.y)).a;
    float top = texture2D(Mask, UV + vec2(0.0, stepSize.y)).a;
    float rim = clamp(1.0 - min(min(left, right), min(bottom, top)) / mask.a, 0.0, 1.0);
    vec2 slope = clamp(vec2(right - left, top - bottom) / mask.a, -1.0, 1.0);
    vec2 curve = vec2(sin(UV.y * 31.0), cos(UV.x * 27.0));
    vec2 position = UV + (0.32 * curve + slope) * Refraction / Size;
    vec3 refracted = texture2D(Scene, position).rgb;
    if (Frost > 0.0) {
        vec2 blur = (1.0 + 5.0 * Frost) / Size;
        vec3 soft = texture2D(Scene, position + blur).rgb + texture2D(Scene, position - blur).rgb
                  + texture2D(Scene, position + vec2(blur.x, -blur.y)).rgb
                  + texture2D(Scene, position + vec2(-blur.x, blur.y)).rgb;
        refracted = mix(refracted, soft * 0.25, Frost);
    }

    vec3 tint = mask.rgb / mask.a;
    float opacity = mask.a;
    if (behindWall(UV, UV)) {
        tint = OccludedColor.rgb;
        opacity *= OccludedColor.a;
    }
    vec3 glass = mix(refracted, tint, TintStrength);
    vec3 highlight = mix(tint, vec3(1.0), 0.32);
    gl_FragColor = vec4(mix(glass, highlight, rim * RimStrength), opacity * (0.84 + 0.16 * rim));
}
