#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 p = (fract(texCoord0) - .5) * 4.;
#ifdef WHEEL
    float r = length(p);
    float aa = max(fwidth(p.x), fwidth(p.y));
    float hue = atan(p.y, p.x) / 6.2831853;
    vec3 ring = clamp(abs(fract(hue + vec3(0., .6666667, .3333333)) * 6. - 3.) - 1., 0., 1.);
    float color = (.34 - p.y) / 1.02;
    float white = .5 * (1. - color + p.x / .588897);
    float black = 1. - color - white;
    float edge = min(color, min(white, black));
    if (r > .72) fragColor = vec4(ring, 1. - smoothstep(.092 - aa, .092, abs(r - .835)));
    else fragColor = vec4(vertexColor.rgb * color + white, smoothstep(-aa, 0., edge));
#else
    vec2 delta = max(sqrt(dFdx(p) * dFdx(p) + dFdy(p) * dFdy(p)), vec2(.000001));
    vec2 size = 1. / delta;
    float radius = min(size.x, size.y) * .28;
    vec2 q = (abs(p) - 1.) * size + radius;
    float d = length(max(q, vec2(0.))) + min(0., max(q.x, q.y)) - radius;
    float time = floor(texCoord0.x) / 256.;
    vec2 uv = vec2(p.x * 5., p.y * .7 + floor(texCoord0.y) * .137);
    float wave = sin(uv.x + sin(uv.y + time)) * cos(uv.y - time);
    wave += .55 * sin(2.2 * uv.x + uv.y + time) + .35 * sin(3. * uv.y - uv.x + time);
    fragColor = vec4(vertexColor.rgb * (.76 + .115 * wave + .06 * p.y),
                     vertexColor.a * (1. - smoothstep(-.65, .65, d)));
#endif
}
