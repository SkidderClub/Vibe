#version 330
#extension GL_ARB_separate_shader_objects : require
#include <vibe:nano_glow.glsl>
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Right; vec4 Up; vec4 Halos[480]; };
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) in vec2 position;
layout(location = 1) flat in vec4 paint;
layout(location = 0) out vec4 fragColor;

void main() {
    if (gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    // The particle itself is the bright core, so only the bloom of the shared glow is drawn.
    vec4 glow = nanoGlow(paint, length(position) * 100., -2., 98., .72, 0.);
    fragColor = vec4(glow.rgb * glow.a, glow.a);
}
