#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Impact { mat4 ViewProjection; vec4 Settings; vec4 Triangles[512]; };
layout(location = 0) flat out vec4 vertexColor;
layout(location = 1) flat out float depthTest;

void main() {
    int triangle = (gl_VertexIndex / 3) * 4;
    gl_Position = ViewProjection * Triangles[triangle + gl_VertexIndex % 3];
    vertexColor = Triangles[triangle + 3];
    depthTest = Settings.x;
}
