#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform MenuParams { vec4 Parameters; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 content = texture(Sampler0, texCoord) * Parameters.x + texture(Sampler1, texCoord) * Parameters.y;
    if (content.a <= .0001) discard;
    fragColor = content;
}
