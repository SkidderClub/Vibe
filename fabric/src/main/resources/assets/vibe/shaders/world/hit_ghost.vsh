#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact {
    mat4 Projection;
    mat4 View;
    vec4 Ink;
    vec4 Options;
    vec4 Flags;
    vec4 Vertices[576];
};
layout(location = 0) out vec2 uv;
layout(location = 1) out vec3 normal;
layout(location = 2) out vec3 viewPosition;
const int quad[6] = int[6](0, 1, 2, 2, 3, 0);
void main() {
    int i = 2 * (gl_VertexIndex / 6 * 4 + quad[gl_VertexIndex % 6]);
    vec4 a = Vertices[i], b = Vertices[i+1];
    uv = vec2(a.w, b.w);
    normal = mat3(View) * b.xyz;
    viewPosition = (View * vec4(a.xyz, 1.)).xyz;
    gl_Position = Projection * vec4(viewPosition, 1.);
}
