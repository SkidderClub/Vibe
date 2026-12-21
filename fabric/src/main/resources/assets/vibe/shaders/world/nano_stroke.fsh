#version 330
#extension GL_ARB_separate_shader_objects : require
#include <vibe:nano_glow.glsl>
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Screen; vec4 Style; vec4 Appearance; vec4 Points[512]; };
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) noperspective in vec2 localPosition;
layout(location = 1) flat in vec3 segment;
layout(location = 2) flat in vec4 startColor;
layout(location = 3) flat in vec4 endColor;
layout(location = 0) out vec4 fragColor;
void main() {
    float along = clamp(localPosition.x, 0., segment.x);
    float t = along / max(segment.x, .00001);
    float d = length(localPosition - vec2(along,0.));
    if (d > Screen.z + Screen.w) discard;
    if (Style.y > .5 && mix(segment.y, segment.z, t) < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    vec4 paint = nanoGlow(mix(startColor, endColor, t), d, Screen.z, Screen.w, Style.x, Appearance.x);
    fragColor = vec4(paint.rgb * paint.a, paint.a);
}
