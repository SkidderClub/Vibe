#version 330
#extension GL_ARB_separate_shader_objects : require
// A round lava lamp that fills up while a world loads.
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;

float unite(float a, float b, float k) {
    float h = clamp(.5 + .5 * (b - a) / k, 0., 1.);
    return mix(b, a, h) - k * h * (1. - h);
}
float seeded(float n) { return fract(sin(n * 12.9898 + 78.233) * 43758.5453); }

void main() {
    // The tiles carry the fill and a clock that repeats after 64 seconds, so every motion runs a whole number of times in it.
    float fill = floor(texCoord0.x) / 1024., clock = floor(texCoord0.y) / 2048. * TAU;
    vec2 p = (fract(texCoord0) * 4. - 2.) * vec2(1.6, -1.6);
    float r = length(p), aa = max(.002, fwidth(r) * .8);
    float level = mix(-.86, .92, fill);
    float wax = p.y - level - .045 * sin(p.x * 4. + clock * 19.) - .03 * sin(p.x * 7. - clock * 27.);
    // Wax keeps rising from the pool, or sinks back from the top once it is nearly full.
    for (int i = 0; i < 6; i++) {
        float n = float(i), seed = seeded(n + 2.3);
        float age = fract(clock / TAU * (9. + floor(seed * 7.)) + seeded(n + 8.1));
        float size = (.11 + .09 * seeded(n + 5.7)) * smoothstep(0., .12, age) * (1. - .35 * age);
        float x = (n - 2.5) * .24 + .10 * sin(age * TAU + seed * TAU);
        vec2 center = vec2(x, mix(level - size, 1.05, age));
        vec2 q = (p - center) / vec2(1. - .10 * sin(age * 9.), 1. + .16 * sin(age * 9.));
        wax = unite(wax, length(q) - size, .16);
    }
    float glass = 1. - smoothstep(1. - aa, 1. + aa, r);
    float depth = sqrt(max(0., 1. - r * r));
    vec3 lava = vertexColor.rgb;
    vec3 color = mix(lava * .10 + vec3(.02, .03, .05), lava * .30, depth * .55);
    float edge = max(.004, fwidth(wax));
    float inside = 1. - smoothstep(-edge, edge, wax);
    vec3 hot = mix(lava, vec3(1.), .42);
    vec3 body = mix(hot, lava * .72, clamp(-wax * 1.5, 0., 1.)) * (.72 + .36 * depth);
    color = mix(color + lava * exp(-max(wax, 0.) * 7.) * .38, body, inside);
    // Rim and two soft reflections make it glass.
    color += lava * smoothstep(.80, 1., r) * .55;
    color += vec3(1.) * .34 * smoothstep(.34, 0., length((p - vec2(-.40, .52)) * vec2(1., 1.5)));
    color += vec3(1.) * .12 * smoothstep(.24, 0., length((p - vec2(.42, -.58)) * vec2(1., 1.6)));
    float halo = exp(-max(r - 1., 0.) * 7.) * smoothstep(1.58, 1.1, r) * .42;
    float alpha = max(glass * .97, halo);
    fragColor = vec4(mix(lava, color, glass), alpha * vertexColor.a);
}
