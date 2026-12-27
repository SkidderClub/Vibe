#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

// One shape for both icons: the shadow leaves the moon, the disc shrinks and the rays grow out of it.
void main() {
    float t = floor(texCoord0.x) / 1024.;
    vec2 p = fract(texCoord0) * 4. - 2.;
    p *= 1.3;
    float turn = (1. - t) * -1.4;
    p = mat2(cos(turn), -sin(turn), sin(turn), cos(turn)) * p;
    float radius = mix(.98, .5, t);
    vec2 shade = mix(vec2(.46, .40), vec2(2.1, 1.9), t);
    float d = max(length(p) - radius, mix(.80, .60, t) - length(p - shade));
    float grow = smoothstep(.35, 1., t);
    if (grow > 0.) {
        const float SECTOR = 6.28318530718 / 8.;
        float angle = mod(atan(p.y, p.x) + SECTOR * .5, SECTOR) - SECTOR * .5;
        vec2 q = length(p) * vec2(cos(angle), sin(angle));
        q.x -= clamp(q.x, .80, .80 + .28 * grow);
        d = min(d, length(q) - .085 * grow);
    }
    float aa = max(.001, fwidth(length(p)) * .75);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * (1. - smoothstep(-aa, aa, d)));
}
