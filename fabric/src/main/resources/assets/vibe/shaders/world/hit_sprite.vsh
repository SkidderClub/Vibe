#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 Projection; mat4 View; vec4 Sprites[384]; };
layout(location = 0) out vec2 uv;
layout(location = 1) out vec4 color;
layout(location = 2) flat out vec2 flags;
const vec2 corners[6] = vec2[6](vec2(-1,1), vec2(1,1), vec2(1,-1), vec2(1,-1), vec2(-1,-1), vec2(-1,1));
void main() {
    int i = 3 * (gl_VertexIndex / 6);
    vec4 origin = Sprites[i], style = Sprites[i + 1];
    color = Sprites[i + 2];
    flags = style.zw;
    vec2 p = corners[gl_VertexIndex % 6];
    uv = .5 + p * vec2(.5, -.5);
    vec4 eye = View * vec4(origin.xyz, 1.);
    float c = cos(style.x), s = sin(style.x);
    vec2 offset = p * vec2(origin.w, style.y);
    eye.xy += mat2(c, s, -s, c) * offset;
    gl_Position = Projection * eye;
}
