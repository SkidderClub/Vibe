#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(std140) uniform Glow { vec4 BlurStep; vec4 MaskTransform; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float phoneCoverage(vec2 uv) {
    vec2 at = uv * MaskTransform.xy + MaskTransform.zw;
    if (any(lessThan(at, vec2(0))) || any(greaterThan(at, vec2(1)))) return 0.0;
    return texture(Sampler0, vec2(at.x, 1.0 - at.y)).a;
}

float sampleMask(vec2 uv) {
    if (BlurStep.z == 2.0) {
        vec2 delta = vec2(0, BlurStep.w);
        return .5 * (phoneCoverage(uv - delta) + phoneCoverage(uv + delta));
    }
    if (any(lessThan(uv, vec2(0))) || any(greaterThan(uv, vec2(1)))) return 0.0;
    float value = texture(Sampler0, uv).r;
    return BlurStep.z == 0.0 ? step(.00001, value) : value;
}

void main() {
    vec2 uv = texCoord, delta = BlurStep.xy;
    float value = sampleMask(uv) * .181861535;
    value += (sampleMask(uv + delta) + sampleMask(uv - delta)) * .164012036;
    value += (sampleMask(uv + delta * 2.0) + sampleMask(uv - delta * 2.0)) * .120304071;
    value += (sampleMask(uv + delta * 3.0) + sampleMask(uv - delta * 3.0)) * .071771936;
    value += (sampleMask(uv + delta * 4.0) + sampleMask(uv - delta * 4.0)) * .034825610;
    value += (sampleMask(uv + delta * 5.0) + sampleMask(uv - delta * 5.0)) * .013743981;
    value += (sampleMask(uv + delta * 6.0) + sampleMask(uv - delta * 6.0)) * .004411600;
    fragColor = vec4(value, value, value, 1.0);
}
