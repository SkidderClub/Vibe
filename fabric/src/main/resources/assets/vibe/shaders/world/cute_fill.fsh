#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) flat in vec4 vertexColor;
layout(location = 1) flat in float depthTest;
layout(location = 0) out vec4 fragColor;

void main() {
    if (depthTest > .5 && gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    fragColor = vertexColor;
}
