#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 local;
layout(location = 1) flat in vec4 tint;
layout(location = 2) flat in ivec4 cell;
layout(location = 0) out vec4 fragColor;

float mask(vec2 at) {
    if (any(lessThan(at, vec2(0.))) || any(greaterThanEqual(at, vec2(1.)))) return 0.;
    ivec2 lo = min(cell.xy, cell.zw), hi = max(cell.xy, cell.zw);
    ivec2 texel = clamp(ivec2(floor(mix(vec2(cell.xy), vec2(cell.zw), at))), lo, hi - 1);
    return texelFetch(Sampler0, texel, 0).a;
}

void main() {
    float surface = mask(local);
    if (surface > .98) discard;
    float core = 0., bloom = 0.;
    for (int i = 0; i < 12; i++) {
        float angle = float(i) * .5235987756;
        vec2 step = vec2(cos(angle), sin(angle)) / 16.;
        core = max(core, mask(local + step * 1.1));
        bloom = max(bloom, mask(local + step * 2.) * .62);
        bloom = max(bloom, mask(local + step * 3.) * .30);
        bloom = max(bloom, mask(local + step * 4.) * .11);
    }
    float alpha = (1. - surface) * max(core * .94, bloom) * tint.a;
    vec3 rgb = mix(tint.rgb, vec3(1.), core * .60);
    fragColor = vec4(rgb * alpha, alpha);
}
