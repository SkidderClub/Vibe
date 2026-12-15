#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Screen; vec4 Ink; vec4 Joints[18]; };
layout(location = 0) noperspective out vec2 localPosition;
layout(location = 1) flat out vec3 stroke;
layout(location = 2) flat out float walls;
const vec2 corners[6] = vec2[6](vec2(0,-1),vec2(0,1),vec2(1,1),vec2(1,1),vec2(1,-1),vec2(0,-1));
void main() {
    int segment = gl_VertexIndex / 6;
    int i = (segment % 9) * 2;
    bool border = Screen.w > .5 && segment < 9;
    vec4 a = ViewProjection * vec4(Joints[i].xyz, 1.);
    vec4 b = ViewProjection * vec4(Joints[i+1].xyz, 1.);
    walls = Joints[i].w;
    vec2 corner = corners[gl_VertexIndex % 6];
    if (max(a.w,b.w) <= .01) { gl_Position = vec4(2.,2.,2.,1.); return; }
    if (a.w < .01) a = mix(a,b,(.01-a.w)/(b.w-a.w));
    if (b.w < .01) b = mix(b,a,(.01-b.w)/(a.w-b.w));
    vec2 delta = (b.xy/b.w - a.xy/a.w) * Screen.xy * .5;
    float lineLength = length(delta);
    vec2 tangent = lineLength > .00001 ? delta / lineLength : vec2(1., 0.);
    vec2 normal = vec2(-tangent.y, tangent.x);
    float radius = .5 * Screen.z + (border ? 1. : 0.);
    float padded = radius + .5;
    float cap = mix(-padded, padded, corner.x);
    localPosition = vec2(corner.x * lineLength + cap, corner.y * padded);
    stroke = vec3(lineLength, radius, border ? 1. : 0.);
    gl_Position = mix(a,b,corner.x);
    gl_Position.xy += (normal * localPosition.y + tangent * cap) * 2. * gl_Position.w / Screen.xy;
}
