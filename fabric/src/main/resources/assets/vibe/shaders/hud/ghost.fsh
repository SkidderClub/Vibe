#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0);
    float hi = max(c.r, max(c.g, c.b));
    float lo = min(c.r, min(c.g, c.b));
    float sat = (hi - lo) / max(hi, .001);
    float light = dot(c.rgb, vec3(.22, .72, .06));
    float mask = (1. - smoothstep(.17, .32, sat)) * smoothstep(.08, .30, light);
    vec3 shade = vertexColor.rgb * (.18 + .82 * light);
    shade = mix(shade, vec3(1.), smoothstep(.88, 1., light) * .12);
    fragColor = vec4(mix(c.rgb, shade, mask), c.a * vertexColor.a);
}
