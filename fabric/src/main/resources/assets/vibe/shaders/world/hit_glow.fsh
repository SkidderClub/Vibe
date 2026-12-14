#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 pixel = 2.0 / vec2(textureSize(Sampler0, 0));
    vec4 total = vec4(0.);
    float weights = 0.;
    for (int i = -4; i <= 4; ++i) for (int j = -4; j <= 4; ++j) {
        vec2 p = vec2(i, j);
        float weight = exp(-dot(p, p) * .15);
        total += texture(Sampler0, uv + p * pixel) * weight;
        weights += weight;
    }
    fragColor = total / weights * (1. - texture(Sampler0, uv).a);
}
