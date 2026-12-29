#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Right; vec4 Up; vec4 Halos[480]; };
layout(location = 0) out vec2 position;
layout(location = 1) flat out vec4 paint;
const vec2 corners[6] = vec2[6](vec2(-1,-1), vec2(1,-1), vec2(1,1), vec2(-1,-1), vec2(1,1), vec2(-1,1));

void main() {
    vec4 halo = Halos[gl_VertexIndex / 6 * 2];
    paint = Halos[gl_VertexIndex / 6 * 2 + 1];
    position = corners[gl_VertexIndex % 6];
    vec3 center = halo.xyz * (1. - min(.4, halo.w * .5 / max(length(halo.xyz), .01)));
    gl_Position = ViewProjection * vec4(center + (Right.xyz * position.x + Up.xyz * position.y) * halo.w, 1.);
}
