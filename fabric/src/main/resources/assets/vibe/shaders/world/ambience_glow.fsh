#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    float glow = floor(texCoord0.y * .5) / 64.;
    vec2 uv = vec2(texCoord0.x, mod(texCoord0.y, 2.));
#ifdef TRAIL
    float d = abs(uv.x * 2. - 1.);
#else
    float d = length(uv * 2. - 1.);
#endif
    float halo = exp(-d * d * 5.5) * (1. - smoothstep(.65, 1., d)) * glow;
    float core = exp(-d * d * 150.);
    vec3 color = mix(vertexColor.rgb, vec3(1., .98, .91), core * .85);
    fragColor = vec4(color, vertexColor.a * (halo * .30 + core * .85));
}
