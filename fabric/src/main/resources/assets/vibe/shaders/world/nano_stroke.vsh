#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact { mat4 ViewProjection; vec4 Screen; vec4 Style; vec4 Appearance; vec4 Points[512]; };
layout(location = 0) noperspective out vec2 localPosition;
layout(location = 1) flat out vec3 segment;
layout(location = 2) flat out vec4 startColor;
layout(location = 3) flat out vec4 endColor;
const vec2 corners[6] = vec2[6](vec2(0,-1),vec2(0,1),vec2(1,1),vec2(1,1),vec2(1,-1),vec2(0,-1));

void main() {
    int i = gl_VertexIndex / 6;
    int j;
    if (Style.z > 1.5) {
        i *= 2;
        j = i + 1;
    } else {
        j = Style.z > .5 ? i : (i + 1) % int(Style.w);
    }
    vec4 a = ViewProjection * Points[i*2], b = ViewProjection * Points[j*2];
    startColor = Points[i*2+1];
    endColor = Points[j*2+1];
    // Clip before dividing by w, including trails passing through the camera.
    if (max(a.w,b.w) <= .01) { gl_Position = vec4(2.,2.,2.,1.); return; }
    if (a.w < .01) a = mix(a,b,(.01-a.w)/(b.w-a.w));
    if (b.w < .01) b = mix(b,a,(.01-b.w)/(a.w-b.w));
    vec2 delta = (b.xy / b.w - a.xy / a.w) * Screen.xy * .5;
    float len = length(delta);
    segment = vec3(len, a.z / a.w, b.z / b.w);
    vec2 tangent = len > .00001 ? delta / len : vec2(1.,0.);
    vec2 corner = corners[gl_VertexIndex % 6];
    float pad = Screen.z + Screen.w + 1.;
    vec2 offset = vec2(mix(-pad, pad, corner.x), pad * corner.y);
    localPosition = offset + vec2(corner.x * len, 0.);
    gl_Position = mix(a,b,corner.x);
    gl_Position.xy += (tangent * offset.x + vec2(-tangent.y,tangent.x) * offset.y) * 2. * gl_Position.w / Screen.xy;
}
