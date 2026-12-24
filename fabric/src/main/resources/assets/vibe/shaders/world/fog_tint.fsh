#version 330
#extension GL_ARB_separate_shader_objects : require
// Copyright (c) 2023. Schizoid. All rights reserved.
// SPDX-License-Identifier: AGPL-3.0-only
// Vibe 26.4 adaptation of the 1.8.9 fog passes. See LICENSES/SCHIZOID.md.
uniform sampler2D Sampler0;
layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

#include <vibe:hsv.glsl>
#include <vibe:3dsimplexnoise.glsl>
#include <vibe:rgbpukenoise.glsl>
#include <vibe:fog_layer.glsl>
layout(std140) uniform FogOptions { vec4 First; vec4 Second; vec4 SVYawPitch; vec4 Clock; vec4 Planes; };

void main() {
    vec3 scene = texture(Sampler0, uv).rgb;
    vec3 tint = First.rgb;
    if (Second.a > .5 && First.a > 0.) {
        float time = Clock.x / 8.;
        float d = rgbPuke(uv, SVYawPitch.z, SVYawPitch.w, time);
        tint = Second.a < 1.5 ? hsv2rgb(vec3(mod(d * .5 - time, 1.), SVYawPitch.xy))
            : mix(First.rgb, Second.rgb, .5 - .5 * cos((d * .5 - time) * 6.2831853));
    }
    // Weighting by fog keeps the colors of nearby objects from smearing into the blurred distance.
    bool covered;
    float weight = fogAmount(fogDepth(uv, Clock.y, covered), Planes, Clock.z);
    fragColor = vec4(mix(scene, tint, First.a) * weight, weight);
}
