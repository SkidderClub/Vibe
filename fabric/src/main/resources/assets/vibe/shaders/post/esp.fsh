#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
uniform sampler2D SceneSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 SceneSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const vec2 DIRECTIONS[8] = vec2[8](
    vec2(1,0), vec2(0,1), vec2(-1,0), vec2(0,-1),
    vec2(.707,.707), vec2(-.707,.707), vec2(-.707,-.707), vec2(.707,-.707));
const vec3 PALETTE[5] = vec3[5](
    vec3(.24,.91,.98), vec3(1,.75,.22), vec3(1,.28,.32),
    vec3(.68,.39,1), vec3(.91,.97,1));

bool encoded(vec4 color) {
    ivec3 data = ivec3(color.rgb * 255.0 + .5);
    return color.a > .45 && data.g == 231 && data.r >= 65 && data.r < 128 && (data.r & 15) > 0;
}

vec3 hue(float phase) {
    return .57 + .43 * cos(6.283185 * (phase + vec3(0,.66,.33)));
}

float noise(vec2 p) {
    vec2 a = floor(p), f = smoothstep(vec2(0), vec2(1), fract(p));
    vec4 corners = fract(sin(vec4(dot(a, vec2(41.7,289.1)), dot(a+vec2(1,0), vec2(41.7,289.1)),
            dot(a+vec2(0,1), vec2(41.7,289.1)), dot(a+vec2(1,1), vec2(41.7,289.1)))) * 43758.5453);
    return mix(mix(corners.x,corners.y,f.x), mix(corners.z,corners.w,f.x), f.y);
}

void main() {
    vec2 px = 1.0 / InSize;
    vec4 center = texture(InSampler, texCoord);
    vec4 mark = center;
    float distancePx = 99.0;
    float edge = 0.0;
    vec3 vanilla = vec3(0);
    float vanillaEdge = 0.0;
    for (int i = 0; i < 8; ++i) {
        vec4 tap = texture(InSampler, texCoord + DIRECTIONS[i] * px * 1.5);
        if (encoded(tap)) {
            if (!encoded(mark)) mark = tap;
            distancePx = 1.5;
        } else if (tap.a > .4) {
            vanilla = tap.rgb;
            if (center.a < .4) vanillaEdge = 1.0;
        }
        edge = max(edge, abs(center.a - tap.a));
    }
    if (!encoded(mark) && center.a < .4) {
        for (int ring = 1; ring <= 3 && !encoded(mark); ++ring) {
            for (int i = 0; i < 8; ++i) {
                vec4 tap = texture(InSampler, texCoord + DIRECTIONS[i] * px * (3.0 * float(ring)));
                if (encoded(tap)) {
                    mark = tap;
                    distancePx = 3.0 * float(ring);
                    break;
                }
            }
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
    float rim = (1.0 - smoothstep(1.7, 3.0, distancePx)) * (1.0 - inside);
    float halo = (1.0 - smoothstep(0.0, 10.0, distancePx)) * (1.0 - inside);
    vec3 color = PALETTE[palette];
    if (mode == 1) color = mix(color, PALETTE[(palette + 2) % 5], .5 + .5*sin(time * 2.0));
    if (mode == 2) color = hue(time * .15);
    if (mode == 3) color = mix(vec3(.27,.96,.78), vec3(.70,.40,.98),
            .5 + .5*sin(texCoord.x * 6.283 + texCoord.y * 2.1 + time));
    float opacity = rim * .86;
    if ((flags & 2) != 0) opacity = max(opacity, halo * halo * .85);
    if ((flags & 4) != 0) {
        float waves = pow(max(0.0, sin(distancePx * 1.6 - time * 10.0)), 2.0);
        opacity = max(opacity, halo * waves * .75);
    }
    if ((flags & 1) != 0) {
        float flame = noise(texCoord * vec2(110.0, 60.0) - vec2(0.0, time * 4.0));
        float hot = smoothstep(.30, .68, flame + halo * .42);
        color = mix(color, mix(vec3(.96,.24,.055), vec3(1.0,.95,.55), hot), .65);
        opacity = max(opacity, halo * hot * .86);
    }
    if ((flags & 8) != 0) {
        vec2 shift = vec2(sin(texCoord.y * 120.0 + time), cos(texCoord.x * 110.0 - time)) * 3.0 * px;
        vec3 refracted = texture(SceneSampler, texCoord + shift).rgb;
        float facet = pow(.5 + .5 * sin((texCoord.x+texCoord.y*.7)*210.0 + time * .8), 13.0);
        color = mix(color, refracted, inside * .68);
        color = mix(color, vec3(.92,.98,1.0), facet * .36 + rim * .30);
        opacity = max(opacity, inside * (.26 + facet*.26) + halo*.24);
    }
    fragColor = vec4(color, clamp(opacity * strength, 0.0, 1.0));
}
