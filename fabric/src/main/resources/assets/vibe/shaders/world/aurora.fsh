#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>

// Curtains hang from the contour lines of a slowly folding noise field that covers the
// whole sky. Marching the view ray through their height stretches them into tall rays
// which lean towards the zenith, the way real polar lights do.
layout(location = 0) in vec3 ray;
layout(location = 0) out vec4 fragColor;
#define Lower ColorModulator
#define Upper vec4(ModelOffset, TextureMat[1].y)
#define Time TextureMat[0].x
#define Brightness TextureMat[0].y
#define Height TextureMat[0].z
#define Direction TextureMat[0].w
#define Steps TextureMat[1].x

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * .1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6. - 15.) + 10.);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + 1.), f.x), f.y);
}

float curtains(vec2 p) {
    vec2 slow = vec2(Time * .05, -Time * .035);
    vec2 bend = vec2(noise(p * .55 + slow), noise(p * .55 + 37. - slow)) - .5;
    vec2 q = p + bend * 1.9;
    // Small folds travel along the big ones.
    q += (vec2(noise(q * 2.3 + slow * 5.), noise(q * 2.3 + 71. - slow * 4.)) - .5) * .34;
    float n = noise(q * vec2(.42, 1.05) + slow * 1.6) - .5;
    float second = noise(q * vec2(.5, 1.3) + 113. - slow * 1.2) - .5;
    float line = exp(-abs(n) * 38.) + .6 * exp(-abs(second) * 46.);
    float veil = .035 * smoothstep(.0, .5, noise(q * .7 + 19.));
    // Fine streaks shimmer inside broader bundles.
    float fine = smoothstep(.18, .86, noise(q * 26. + vec2(Time * .7, -Time * .4)));
    float bundle = smoothstep(.15, .80, noise(q * 7. - Time * .22));
    float rays = .16 + 1.5 * fine * (.25 + bundle) + .30 * bundle;
    float patches = .40 + 1.0 * smoothstep(.22, .72, noise(p * .38 + 5. + slow * .8));
    return (line * rays + veil) * patches;
}

void main() {
    vec3 dir = normalize(ray);
    if (dir.y < .015) discard;
    float s = sin(Direction), c = cos(Direction);
    vec2 flat_ = mat2(c, s, -s, c) * dir.xz;
    int steps = int(Steps);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715))));
    // A curved shell keeps the distance finite near the horizon.
    const float R = 9.;
    vec3 light = vec3(0.);
    for (int i = 0; i < steps; i++) {
        float h = (float(i) + jitter) / float(steps);
        float altitude = 1. + h * .62 * Height;
        float along = R * dir.y;
        float t = sqrt(along * along + 2. * R * altitude + altitude * altitude) - along;
        float glow = curtains(flat_ * t);
        // Sharp hem at the bottom, long fade at the top. The hem is the brightest part.
        float profile = smoothstep(0., .07, h) * exp(-h * 2.7) * (1. - smoothstep(.7, 1., h));
        vec4 tint = mix(Lower, Upper, smoothstep(.10, .55, h));
        light += tint.rgb * tint.a * glow * profile;
    }
    light *= 15. / float(steps) * Brightness;
    light *= smoothstep(.015, .16, dir.y);
    // Soft shoulder, so that bright folds keep their colour instead of clipping to white.
    float peak = max(light.r, max(light.g, light.b));
    light *= (1. - exp(-peak * 1.35)) / max(peak, 1e-4);
    fragColor = vec4(light, 0.);
}
