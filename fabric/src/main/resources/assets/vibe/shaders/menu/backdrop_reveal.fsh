#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3. - 2. * f);
    return mix(mix(hash(i), hash(i + vec2(1., 0.)), f.x), mix(hash(i + vec2(0., 1.)), hash(i + 1.), f.x), f.y);
}

// The new background spreads from the middle with a liquid, glowing edge. In the second row the old one lies on top
// and opens instead. The alpha is what the light mode leaves of the picture.
void main() {
    float t = floor(texCoord0.x) / 1024.;
    vec2 uv = (fract(texCoord0) - .25) * 2.;
    // Derivatives of the packed coordinates are too coarse for the shape.
    vec2 size = max(ScreenSize, vec2(1.));
    vec2 p = (uv - .5) * vec2(size.x / size.y, 1.);
    float wave = noise(p * 3.2 + t * 1.4) * .62 + noise(p * 7.5 - t * 2.) * .28 + noise(p * 17.) * .10;
    float reach = length(vec2(size.x / size.y, 1.)) * .5;
    float front = mix(-.30, reach + .30, t);
    float d = length(p) + (wave - .5) * .42 - front;
    float shown = 1. - smoothstep(-.07, .05, d);
    if (texCoord0.y >= 1.) shown = 1. - shown;
    float edge = exp(-d * d / .0035) * (1. - smoothstep(.75, 1., t));
    vec2 bent = uv + normalize(p + vec2(1e-4)) * edge * .035;
    vec3 color = texture(Sampler0, clamp(bent, 0., 1.)).rgb;
    color = mix(vec3(1.), color, vertexColor.a);
    color += mix(vertexColor.rgb, vec3(1.), .35) * edge * .55;
    fragColor = vec4(color, max(shown, edge * .55));
}
