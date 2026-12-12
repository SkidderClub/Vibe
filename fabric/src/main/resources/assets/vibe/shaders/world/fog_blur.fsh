#version 330
#extension GL_ARB_separate_shader_objects : require
// Copyright (c) 2023. Schizoid. All rights reserved.
// SPDX-License-Identifier: AGPL-3.0-only
// Vibe 26.4 adaptation of the 1.8.9 fog passes. See LICENSES/SCHIZOID.md.
uniform sampler2D Sampler0;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

layout(std140) uniform FogOptions { vec4 StepSize; };

void main() {
    float size = StepSize.z;
    if (StepSize.w < .5) {
        vec2 d = StepSize.xy * (size + .5);
        fragColor = .25 * (texture(Sampler0, uv + d) + texture(Sampler0, uv - d)
             + texture(Sampler0, uv + vec2(d.x, -d.y)) + texture(Sampler0, uv + vec2(-d.x, d.y)));
        return;
    }
    vec2 stepUV = StepSize.w < 1.5 ? vec2(StepSize.x, 0.) : vec2(0., StepSize.y);
    // Incremental Gaussian with pairs of adjacent samples combined using linear filtering.
    vec3 gaussian = vec3(1., exp(-.5 / (size * size)), exp(-1. / (size * size)));
    float sum = 1.;
    vec4 result = texture(Sampler0, uv);
    int support = int(ceil(size * 3.));
    for (int i = 1; i <= support; i += 2) {
        gaussian.xy *= gaussian.yz;
        float w1 = gaussian.x;
        gaussian.xy *= gaussian.yz;
        float w2 = gaussian.x, weight = w1 + w2;
        vec2 d = stepUV * (float(i) + w2 / weight);
        result += (texture(Sampler0, uv + d) + texture(Sampler0, uv - d)) * weight;
        sum += weight * 2.;
    }
    fragColor = result / sum;
}
