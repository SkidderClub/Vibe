#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(std140) uniform MenuParams { vec4 Parameters; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 step = Parameters.xy;
    vec3 color = texture(Sampler0, texCoord).rgb * .2270270270;
    color += texture(Sampler0, texCoord + step * 1.3846153846).rgb * .3162162162;
    color += texture(Sampler0, texCoord - step * 1.3846153846).rgb * .3162162162;
    color += texture(Sampler0, texCoord + step * 3.2307692308).rgb * .0702702703;
    color += texture(Sampler0, texCoord - step * 3.2307692308).rgb * .0702702703;
    fragColor = vec4(color, 1.);
}
