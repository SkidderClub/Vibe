#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Settings; vec4 Quads[768]; };
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    if (gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    vec2 p = texCoord0 * 2. - 1.;
    float d = Settings.y > .5 ? abs(p.x) : length(p);
    float halo = exp(-d * d * 5.5) * (1. - smoothstep(.65, 1., d)) * Settings.x;
    float core = exp(-d * d * 150.);
    vec3 color = mix(vertexColor.rgb, vec3(1., .98, .91), core * .85);
    fragColor = vec4(color, vertexColor.a * (halo * .30 + core * .85));
}
