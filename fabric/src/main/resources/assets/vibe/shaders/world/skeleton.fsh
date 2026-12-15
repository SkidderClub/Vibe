#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Screen; vec4 Ink; vec4 Joints[18]; };
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) noperspective in vec2 localPosition;
layout(location = 1) flat in vec3 stroke;
layout(location = 2) flat in float walls;
layout(location = 0) out vec4 fragColor;
void main() {
    if (walls < .5 && gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    float dx = localPosition.x - clamp(localPosition.x, 0., stroke.x);
    float d = length(vec2(dx, localPosition.y)) - stroke.y;
    fragColor = stroke.z > .5 ? vec4(0., 0., 0., .72 * Ink.a) : Ink;
    fragColor.a *= 1. - smoothstep(-.5, .5, d);
}
