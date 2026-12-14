#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Screen; vec4 Ink; vec4 Joints[18]; };
layout(location = 0) noperspective out float across;
layout(location = 1) flat out float walls;
const vec2 corners[6] = vec2[6](vec2(0,-1),vec2(0,1),vec2(1,1),vec2(1,1),vec2(1,-1),vec2(0,-1));
void main() {
    int i = gl_VertexIndex / 6 * 2;
    vec4 a = ViewProjection * vec4(Joints[i].xyz, 1.);
    vec4 b = ViewProjection * vec4(Joints[i+1].xyz, 1.);
    walls = Joints[i].w;
    vec2 corner = corners[gl_VertexIndex % 6];
    across = corner.y * (.5 * Screen.z + Screen.w + .5);
    if (max(a.w,b.w) <= .01) { gl_Position = vec4(2.,2.,2.,1.); return; }
    if (a.w < .01) a = mix(a,b,(.01-a.w)/(b.w-a.w));
    if (b.w < .01) b = mix(b,a,(.01-b.w)/(a.w-b.w));
    vec2 delta = (b.xy/b.w - a.xy/a.w) * Screen.xy;
    vec2 normal = vec2(-delta.y,delta.x) / max(length(delta), .00001);
    gl_Position = mix(a,b,corner.x);
    gl_Position.xy += normal * across * 2. * gl_Position.w / Screen.xy;
}
