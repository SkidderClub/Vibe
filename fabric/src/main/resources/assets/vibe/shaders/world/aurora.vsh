#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>
#include <minecraft:dynamictransforms.glsl>

layout(location = 0) out vec3 ray;
const vec2 corners[3] = vec2[3](vec2(-1,-1), vec2(3,-1), vec2(-1,3));

void main() {
    vec2 p = corners[gl_VertexIndex];
    gl_Position = vec4(p, .5, 1.);
    vec4 view = inverse(ProjMat) * gl_Position;
    ray = transpose(mat3(ModelViewMat)) * (view.xyz / view.w);
}
