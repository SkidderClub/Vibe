#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    // The menu font is an alpha mask. Transparent padding must leave the glass untouched.
    vec4 mask = texture(Sampler0, texCoord0);
    float coverage = min(min(mask.r, mask.g), min(mask.b, mask.a));
    // Keep transparent padding intact and give partially covered antialiased strokes enough contrast.
    coverage = pow(coverage, .85) * vertexColor.a;
    if (coverage < 0.001) discard;
    fragColor = vec4(vertexColor.rgb, coverage);
}
