#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;

layout(location = 0) out vec2 local;
layout(location = 1) flat out vec4 tint;
layout(location = 2) flat out ivec4 cell;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.);
    local = UV0;
    tint = Color;
    cell = ivec4(UV1, UV2);
}
