#version 330
#extension GL_ARB_separate_shader_objects : require
// Copyright (c) 2023. Schizoid. All rights reserved.
// SPDX-License-Identifier: AGPL-3.0-only
// Vibe 26.4 adaptation of the 1.8.9 fog passes. See LICENSES/SCHIZOID.md.
uniform sampler2D Sampler0;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

#include <vibe:fog_layer.glsl>
layout(std140) uniform FogOptions { vec4 Planes; vec4 Blend; };

void main() {
    bool covered;
    float amount = fogAmount(fogDepth(uv, Blend.z, covered), Planes, Blend.y);
    vec4 fog = texture(Sampler0, uv);
    if (!covered || amount <= 0. || fog.a <= .002) discard;
    fragColor = vec4(fog.rgb / fog.a, amount * Blend.x * smoothstep(.002, .02, fog.a));
}
