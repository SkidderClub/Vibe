#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    float sweep = mod(floor(texCoord0.x), 2048.) / 1024. * 6.28318530718;
    float radius = floor(texCoord0.y / 512.);
    float halfStroke = mod(floor(texCoord0.y), 512.) / 32.;
    float spread = floor(texCoord0.x / 4096.) * .25;
    vec2 p = (fract(texCoord0) * 4. - 2.) * (radius + halfStroke + spread + 1.);
    if (mod(texCoord0.x, 4096.) >= 2048.) p.x = -p.x;
    float a = mod(atan(p.x, -p.y) + 6.28318530718, 6.28318530718);
    float d = abs(length(p) - radius);
    if (a > sweep) {
        vec2 endPoint = vec2(sin(sweep), -cos(sweep)) * radius;
        d = min(length(p - endPoint), length(p + vec2(0., radius)));
    }
#ifdef SOFT_HALO
    float t = max(0., d - halfStroke) / spread;
    float coverage = exp(-4.5 * t * t) * (1. - smoothstep(.65, 1., t));
#else
    float aa = max(.001, fwidth(d) * .55);
    float coverage = 1. - smoothstep(-aa, aa, d - halfStroke);
#endif
    fragColor = vec4(vertexColor.rgb, vertexColor.a * coverage);
}
