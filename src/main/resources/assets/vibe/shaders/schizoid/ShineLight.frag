#version 120

uniform sampler2D Depth;
uniform mat4 InverseProjection;
uniform vec3 LightPosition;
uniform vec3 LightColor;
uniform float Radius;
uniform float Power;
varying vec2 uv;

void main() {
    float depth = texture2D(Depth, uv).r;
    vec4 projected = InverseProjection * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 surface = projected.xyz / projected.w;
    vec3 normal = cross(dFdx(surface), dFdy(surface));
    vec3 toLight = LightPosition - surface;
    float distance = length(toLight);
    if (depth >= 1.0 || distance >= Radius) discard;

    normal /= max(length(normal), 0.00001);
    if (dot(normal, surface) > 0.0) normal = -normal;
    float facing = max(0.0, dot(normal, toLight / max(0.001, distance)));
    float falloff = 1.0 - smoothstep(0.0, Radius, distance);
    float light = min(0.88, Power * falloff * (0.28 + 0.72 * facing) * 0.72);
    gl_FragColor = vec4(LightColor * light, 1.0);
}
