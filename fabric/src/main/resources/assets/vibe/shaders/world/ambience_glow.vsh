#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Settings; vec4 Quads[768]; };
layout(location = 0) out vec2 texCoord0;
layout(location = 1) out vec4 vertexColor;
const int corners[6] = int[6](0, 1, 2, 0, 2, 3);
const vec2 uvs[4] = vec2[4](vec2(0, 0), vec2(1, 0), vec2(1, 1), vec2(0, 1));

void main() {
    int quad = (gl_VertexIndex / 6) * 6;
    int corner = corners[gl_VertexIndex % 6];
    gl_Position = ViewProjection * Quads[quad + corner];
    texCoord0 = uvs[corner];
    vertexColor = Quads[quad + (corner < 2 ? 4 : 5)];
}
