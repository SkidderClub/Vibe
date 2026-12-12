#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>
#include <minecraft:dynamictransforms.glsl>

layout(location = 0) out vec2 uv;
const vec2 corners[6] = vec2[6](vec2(0,0), vec2(1,0), vec2(1,1), vec2(1,1), vec2(0,1), vec2(0,0));

void main() {
    uv = corners[gl_VertexIndex];
    vec2 p = uv * 2. - 1.;
    gl_Position = ProjMat * ModelViewMat * vec4(p.x, 0., p.y, 1.);
}
