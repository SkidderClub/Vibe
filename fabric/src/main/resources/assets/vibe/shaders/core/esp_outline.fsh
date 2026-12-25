#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;
layout(location = 0) out vec4 fragColor;

void main() {
    if (texture(Sampler0, texCoord0).a == 0.0) discard;
    fragColor = vec4(ColorModulator.rgb * vertexColor.rgb, ColorModulator.a);
    ivec3 mark = ivec3(floor(fragColor.rgb * 255.0 + .5));
    bool marked = mark.g == 231 || mark.g == 232 || mark.b == 3 && mark.g > 200 && mark.g < 231;
    if (!marked || mark.r < 128 || mark.b >= 5 || (mark.r & 95) == 0) return;
    if (mark.b < 3 && !gl_FrontFacing) discard;
    // The outline attachment is RGBA8 without a depth buffer. Pack twelve
    // logarithmic reverse-Z bits while keeping the profile row and alpha mask.
    int depth = int(clamp(round(-log2(max(gl_FragCoord.z, exp2(-24.0))) * 170.0), 0.0, 4095.0));
    fragColor.ba = vec2(float(mark.b | ((depth & 31) << 3)), float(128 | (depth >> 5))) / 255.0;
}
