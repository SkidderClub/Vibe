#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(std140) uniform Glow { vec4 Tint; vec4 RadiusAndMode; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float shape(vec2 uv) { return step(.00001, texture(Sampler0, uv).r); }

void main() {
    float base = shape(texCoord), near = 0., far = 0.;
    vec2 sampleStep = RadiusAndMode.xy;
    for (int i = 0; i < 8; i++) {
        float a = .7853981634 * float(i);
        vec2 d = vec2(cos(a), sin(a)) * sampleStep;
        near += shape(texCoord + d * .45);
        far += shape(texCoord + d);
    }
    float fill = 0.;
    if (RadiusAndMode.z != 1.) fill += (1. - base) * (near * .085 + far * .033);
    if (RadiusAndMode.z != 0.) fill += base * (.09 + (8. - near) * .046 + (8. - far) * .017);
    float alpha = min(.85, fill * Tint.a);
    if (alpha <= .0001) discard;
    fragColor = vec4(Tint.rgb * alpha, alpha);
}
