#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 icon = texture(Sampler0, texCoord0);
    int vision = int(vertexColor.a * 255.0 + .5) & 7;
    float exposure = vertexColor.r * 4.0 - 2.0;
    float contrast = vertexColor.g * 1.75 + .25;
    float temperature = (vertexColor.b * 2.0 - 1.0) * .12;
    vec3 c = (icon.rgb * exp2(exposure) - .5) * contrast + .5 + vec3(temperature, 0, -temperature);
    if (vision == 1) c = vec3(dot(c, vec3(.625,.375,0)), dot(c, vec3(.7,.3,0)), dot(c, vec3(0,.3,.7)));
    else if (vision == 2) c = vec3(dot(c, vec3(.567,.433,0)), dot(c, vec3(.558,.442,0)), dot(c, vec3(0,.242,.758)));
    else if (vision == 3) c = vec3(dot(c, vec3(.95,.05,0)), dot(c, vec3(0,.433,.567)), dot(c, vec3(0,.475,.525)));
    else if (vision == 4) c = vec3(dot(c, vec3(.2126,.7152,.0722)));
    fragColor = vec4(clamp(c, 0, 1), icon.a);
}
