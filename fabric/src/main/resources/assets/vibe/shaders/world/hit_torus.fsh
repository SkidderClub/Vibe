#version 330
#extension GL_ARB_separate_shader_objects : require
// Copyright (c) 2023-2024 Schizoid. All rights reserved.
// SPDX-License-Identifier: AGPL-3.0-only
// Vibe 26.4 adaptation of TorusRenderer and Reflection. See LICENSES/SCHIZOID.md.
layout(std140) uniform Impact { mat4 Projection; mat4 View; vec4 Ring; };
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) out vec4 fragColor;
bool hidden() {
    return gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r;
}
layout(location = 0) in vec3 Normal;
layout(location = 1) in vec3 FragPos;
#define RECIPROCAL_PI2 0.15915494

#include <vibe:3dsimplexnoise.glsl>

// Credit to https://en.wikipedia.org/wiki/Cube_mapping
void main() {
    if (Ring.w > .5 && hidden()) discard;
    vec3 normal = normalize(Normal);
    vec3 I = normalize(FragPos + snoise(FragPos) * Ring.z);
    vec3 R = reflect(I, normal + snoise(FragPos) * Ring.z);
    vec3 cubeDirection = normalize(R);

    // -- CUBE MAPPING
    float x = cubeDirection.x;
    float y = cubeDirection.y;
    float z = cubeDirection.z;

    float absX = abs(x);
    float absY = abs(y);
    float absZ = abs(z);

    bool isXPositive = x > 0.0;
    bool isYPositive = y > 0.0;
    bool isZPositive = z > 0.0;

    float maxAxis, uc, vc;

    float u, v;

    // POSITIVE X
    if (isXPositive && absX >= absY && absX >= absZ) {
        // u (0 to 1) goes from +z to -z
        // v (0 to 1) goes from -y to +y
        maxAxis = absX;
        uc = -z;
        vc = y;
    }
    // NEGATIVE X
    if (!isXPositive && absX >= absY && absX >= absZ) {
        // u (0 to 1) goes from -z to +z
        // v (0 to 1) goes from -y to +y
        maxAxis = absX;
        uc = z;
        vc = y;
    }
    // POSITIVE Y
    if (isYPositive && absY >= absX && absY >= absZ) {
        // u (0 to 1) goes from -x to +x
        // v (0 to 1) goes from +z to -z
        maxAxis = absY;
        uc = x;
        vc = -z;
    }
    // NEGATIVE Y
    if (!isYPositive && absY >= absX && absY >= absZ) {
        // u (0 to 1) goes from -x to +x
        // v (0 to 1) goes from -z to +z
        maxAxis = absY;
        uc = x;
        vc = z;
    }
    // POSITIVE Z
    if (isZPositive && absZ >= absX && absZ >= absY) {
        // u (0 to 1) goes from -x to +x
        // v (0 to 1) goes from -y to +y
        maxAxis = absZ;
        uc = x;
        vc = y;
    }
    // NEGATIVE Z
    if (!isZPositive && absZ >= absX && absZ >= absY) {
        // u (0 to 1) goes from +x to -x
        // v (0 to 1) goes from -y to +y
        maxAxis = absZ;
        uc = -x;
        vc = y;
    }

    // Convert range from -1 to 1 to 0 to 1
    vec2 uv = 0.5 * (vec2(uc, vc) / maxAxis + 1.0);

    vec3 reflection = texture(Sampler0, uv).rgb;
    fragColor = vec4(reflection, 1.0);
}
