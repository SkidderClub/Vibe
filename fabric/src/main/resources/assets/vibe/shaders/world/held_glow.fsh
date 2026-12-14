#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(std140) uniform Glow {
    vec4 Primary;
    vec4 Secondary;
    vec4 StrengthFalloffInnerMode;
    vec4 PhaseWidthSource;
    vec4 MaskTransform;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 at = texCoord * MaskTransform.xy + MaskTransform.zw;
    float coverage = 0.0;
    if (all(greaterThanEqual(at, vec2(0))) && all(lessThanEqual(at, vec2(1)))) {
        if (PhaseWidthSource.z == 2.0) coverage = texture(Sampler0, vec2(at.x, 1.0 - at.y)).a;
        else coverage = step(.00001, texture(Sampler0, at).r);
    }
    vec4 tint = mix(Primary, Secondary, smoothstep(0.0, 1.0, texCoord.y));
    float strength = StrengthFalloffInnerMode.x * tint.a;
    float blurred = texture(Sampler1, texCoord).r;
    float halo = pow(clamp(blurred * 1.8, 0.0, 1.0), StrengthFalloffInnerMode.y);
    halo *= 1.0 - step(.001, coverage);

    float inner = 0.0;
    if (StrengthFalloffInnerMode.z > 0.0 && coverage > .001) {
        inner = coverage;
        int mode = int(StrengthFalloffInnerMode.w);
        if (mode == 1) inner *= .15 + .85 * smoothstep(.2, .95, blurred);
        else if (mode == 2) inner *= 1.0 - smoothstep(.3, .95, blurred);
        else if (mode == 3) inner *= .25 + .75 * (.5 + .5 * sin(PhaseWidthSource.x * 6.2831853));
        else if (mode == 4) {
            float band = abs(fract(texCoord.y + PhaseWidthSource.x) - .5);
            inner *= 1.0 - smoothstep(0.0, PhaseWidthSource.y, band);
        }
    }
    vec3 light = tint.rgb * (halo + inner * StrengthFalloffInnerMode.z) * strength;
    fragColor = vec4(clamp(light, 0.0, 1.0), 1.0);
}
