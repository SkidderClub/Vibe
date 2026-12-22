#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
uniform sampler2D Sampler0;
layout(location = 0) in vec2 local;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec3 shape;
layout(location = 0) out vec4 fragColor;

void main() {
    float stroke = shape.y, corner = shape.z;
    vec2 dx = dFdx(local), dy = dFdy(local);
    vec2 halfQuad = 1. / max(sqrt(dx * dx + dy * dy), vec2(.000001));
    // The quad has one pixel of padding. Measuring from its border keeps large boxes exact.
    vec2 halfBox = max(halfQuad - stroke * .5 - 1., vec2(.1));
    vec2 edge = 1. + stroke * .5 - (1. - abs(local)) * halfQuad;
    float radius = min(shape.x, min(halfBox.x, halfBox.y));
    vec2 q = edge + radius;
    float d = length(max(q, vec2(0.))) + min(max(q.x, q.y), 0.) - radius;
    if (stroke > 0.) d = abs(d) - stroke * .5;
    if (corner > 0.) d = max(d, -min(edge.x, edge.y) - 2. * min(halfBox.x, halfBox.y) * corner);
    vec4 ink = vertexColor;
#ifdef COLOR_STOPS
    ivec3 bytes = ivec3(vertexColor.rgb * 255. + .5);
    int params = (bytes.r << 16) | (bytes.g << 8) | bytes.b;
    bool global = (params & 8388608) != 0;
    float angle = radians(float((params >> 14) & 511));
    float phase = float(params & 16383) / 8192.;
    vec2 axis = vec2(cos(angle), sin(angle));
    vec2 dimensions = global ? ScreenSize : halfBox * 2.;
    vec2 pos = global ? vec2(gl_FragCoord.x, ScreenSize.y - gl_FragCoord.y) - .5 * ScreenSize : local * halfQuad;
    float t = .5 + dot(pos, axis) / max(.001, dot(abs(axis), dimensions));
    t = 1. - abs(mod(t + phase, 2.) - 1.);
    ink = texture(Sampler0, vec2((t * 255. + .5) / 256., .5));
    ink.a *= vertexColor.a;
#endif
    fragColor = vec4(ink.rgb, ink.a * clamp(.5 - d, 0., 1.));
}
