#version 330
#extension GL_ARB_separate_shader_objects : require
// Copyright (c) 2023. Schizoid. All rights reserved.
// SPDX-License-Identifier: AGPL-3.0-only
// Vibe 26.4 adaptation of the 1.8.9 fog passes. See LICENSES/SCHIZOID.md.
uniform sampler2D Sampler0;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler1;
layout(std140) uniform FogOptions { vec4 Planes; vec4 Blend; };

void main() {
    float depth = texture(Sampler1, uv).r;
    if (depth <= .000001 && Blend.y < .5) discard;
    // Minecraft 26.4 projects the near plane to 1 and the far plane to 0.
    float distanceZ = Planes.x / max(.000001, mix(Planes.x / Planes.y, 1., depth));
    float amount = clamp((distanceZ - Planes.z) / max(.000001, Planes.w - Planes.z), 0., 1.);
    fragColor = vec4(texture(Sampler0, uv).rgb, amount * Blend.x);
}
