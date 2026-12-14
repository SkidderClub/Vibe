#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) in vec2 uv;
layout(location = 1) in vec4 color;
layout(location = 2) flat in vec2 flags;
layout(location = 0) out vec4 fragColor;
void main() {
    if (flags.y < .5 && gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r) discard;
    if (flags.x < 0.) {
        vec2 delta = uv * 2. - 1.;
        float strength = max(0., 1. - dot(delta, delta));
        fragColor = vec4(color.rgb, color.a * strength * strength * strength);
    } else {
        vec4 glyph = texture(Sampler0, vec2(uv.x, (uv.y + flags.x) / 5.));
        fragColor = vec4(mix(vec3(.153, .086, .145), color.rgb, glyph.r), glyph.a * color.a);
    }
}
