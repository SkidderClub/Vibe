#version 330
#extension GL_ARB_separate_shader_objects : require
// Copyright (c) 2023-2024 Schizoid. All rights reserved.
// SPDX-License-Identifier: AGPL-3.0-only
// Vibe 26.4 adaptation of TorusRenderer and Reflection. See LICENSES/SCHIZOID.md.
layout(std140) uniform Impact { mat4 Projection; mat4 View; vec4 Ring; };
layout(location = 0) out vec3 Normal;
layout(location = 1) out vec3 FragPos;
const ivec2 corners[6] = ivec2[6](ivec2(0,0), ivec2(1,0), ivec2(1,1), ivec2(1,1), ivec2(0,1), ivec2(0,0));
void main() {
    int face = gl_VertexIndex / 6;
    ivec2 grid = ivec2(face / 30, face % 30) + corners[gl_VertexIndex % 6];
    vec2 angle = vec2(grid) * 6.28318530718 / vec2(10., 30.);
    float age = Ring.x, t = 1. - age;
    float outerRadius = (.6 + 2. * (1. - t*t*t)) * Ring.y;
    float tubeRadius = (.4 - .4 * age*age*age) * Ring.y;
    vec2 radial = vec2(cos(angle.y), sin(angle.y));
    vec3 n = vec3(cos(angle.x) * radial, sin(angle.x));
    vec3 point = vec3(outerRadius * radial, 0.) + tubeRadius * n;
    Normal = mat3(View) * n;
    FragPos = (View * vec4(point, 1.)).xyz;
    gl_Position = Projection * vec4(FragPos, 1.);
}
