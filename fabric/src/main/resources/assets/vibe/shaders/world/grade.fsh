#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(std140) uniform Grade { vec4 GradeValues; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 fresh = texture(Sampler0, texCoord);
    float luminance = dot(fresh.rgb, vec3(.2126, .7152, .0722));
    vec3 graded = mix(vec3(luminance), fresh.rgb, GradeValues.x);
    graded = clamp((graded - .5) * GradeValues.y + .5, 0., 1.) * GradeValues.z;
    vec3 prior = texture(Sampler1, texCoord).rgb;
    fragColor = vec4(mix(graded, prior, GradeValues.w), fresh.a);
}
