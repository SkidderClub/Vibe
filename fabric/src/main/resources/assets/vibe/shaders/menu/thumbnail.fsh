#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(std140) uniform MenuParams { vec4 Parameters; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Averages everything under one pixel, so small text and edges stay calm at a tenth of the size.
void main() {
    vec2 pixel = vec2(dFdx(texCoord.x), dFdy(texCoord.y));
    vec3 color = vec3(0.0);
    for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
        vec2 at = texCoord + pixel * ((vec2(x, y) + 0.5) / 8.0 - 0.5);
        color += texture(Sampler0, Parameters.xy + clamp(at, 0.0, 1.0) * Parameters.zw).rgb;
    }
    fragColor = vec4(color / 64.0, 1.0);
}
