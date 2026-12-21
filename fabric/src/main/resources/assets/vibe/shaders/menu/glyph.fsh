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
    coverage = pow(coverage, .85);
#ifdef OUTLINE
    vec2 px = 1. / vec2(textureSize(Sampler0, 0));
    float rim = max(max(texture(Sampler0, texCoord0 + vec2(px.x, 0.)).a,
                        texture(Sampler0, texCoord0 - vec2(px.x, 0.)).a),
                    max(texture(Sampler0, texCoord0 + vec2(0., px.y)).a,
                        texture(Sampler0, texCoord0 - vec2(0., px.y)).a));
    float alpha = coverage + (1. - coverage) * rim * .86;
    if (alpha < .001) discard;
    fragColor = vec4(mix(vec3(.045, .045, .075), vertexColor.rgb, coverage / alpha), alpha * vertexColor.a);
#else
    coverage *= vertexColor.a;
    if (coverage < 0.001) discard;
    fragColor = vec4(vertexColor.rgb, coverage);
#endif
}
