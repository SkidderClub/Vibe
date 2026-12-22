#version 330
#extension GL_ARB_separate_shader_objects : require
#ifdef SILHOUETTE
#include <vibe:silhouette.glsl>
#endif

// Vibe Legacy shaders/schizoid/LiquidGlass.frag, with the pane's parameters supplied by the GUI quad.
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 tile;
layout(location = 0) out vec4 fragColor;

vec3 sceneAt(vec2 point, vec2 Texel, float Blur, float Scale) {
    if (Blur < .001) return texture(Sampler0, point).rgb;
    vec2 stepSize = Texel * Blur * Scale;
    // Normalized tent kernel; keep the center clear at the default low blur.
    vec3 color = texture(Sampler0, point).rgb * 4.0;
    color += (texture(Sampler0, point + vec2(stepSize.x, 0.0)).rgb
            + texture(Sampler0, point - vec2(stepSize.x, 0.0)).rgb
            + texture(Sampler0, point + vec2(0.0, stepSize.y)).rgb
            + texture(Sampler0, point - vec2(0.0, stepSize.y)).rgb) * 2.0;
    color += texture(Sampler0, point + stepSize).rgb
            + texture(Sampler0, point - stepSize).rgb
            + texture(Sampler0, point + vec2(stepSize.x, -stepSize.y)).rgb
            + texture(Sampler0, point + vec2(-stepSize.x, stepSize.y)).rgb;
    return color / 16.0;
}

void main() {
    // Pixel-space distance keeps circles round on widescreen and at GUI scale 2+.
    vec2 Texel = 1.0 / vec2(textureSize(Sampler0, 0));
    vec2 Size = .5 / max(fwidth(texCoord0), vec2(.00001));
    vec2 p = (texCoord0 * 2.0 - 1.0) * Size;
    float flip = sign(dFdy(texCoord0.y));
    float Scale = floor(tile.y / 41.0) / 8.0;
    float Radius = min(mod(tile.x, 32.0) * Scale, min(Size.x, Size.y) * .5);
    float Blur = floor(tile.x / 32.0) * .25;
    float Refraction = mod(tile.y, 41.0) * .25;
#ifdef SILHOUETTE
    vec2 q, side;
    float distance = silhouette(p, Size, Radius, q, side);
#else
    vec2 q = abs(p) - (Size * .5 - vec2(Radius)), side = sign(p);
    float distance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - Radius;
#endif
    vec2 corner = max(q, 0.0);
    side.y *= flip;
    float coverage = 1.0 - smoothstep(-.75, .75, distance);
    if (coverage <= 0.0) discard;

    vec2 normal;
    if (dot(corner, corner) > .0001) normal = normalize(corner) * side;
    else normal = q.x > q.y ? vec2(side.x, 0.0) : vec2(0.0, side.y);
    float depth = max(-distance, 0.0);
    float bevel = min(max(Radius, 6.0 * Scale), min(Size.x, Size.y) * .35);
    float curved = 1.0 - smoothstep(0.0, max(bevel, .001), depth);

    // A flat center and a curved rim: the scene bends with the surface normal,
    // rather than swimming under a time-dependent sine-wave displacement.
    vec2 offset = -normal * pow(curved, 1.45) * Refraction * Scale * 2.8;
    vec2 point = (gl_FragCoord.xy + offset) * Texel;
    point = clamp(point, Texel * .5, vec2(1.0) - Texel * .5);
    vec3 color = sceneAt(point, Texel, Blur, Scale);
    color *= mix(vec3(1.0), vertexColor.rgb, .22);

    // Directional highlights on the bevel, with a narrow polished outer rim
    // and a darker inner band. The middle stays transparent and scene-colored.
    float lighting = dot(normal, normalize(vec2(-.45, .85)));
    float reflection = pow(curved, 3.0);
    float rim = 1.0 - smoothstep(.35 * Scale, 1.35 * Scale, depth);
    float band = (depth - bevel * .65) / max(Scale * 1.1, bevel * .18);
    float innerBand = exp(-band * band);
    color *= 1.0 - innerBand * .16 - reflection * max(-lighting, 0.0) * .12;
    float shine = reflection * (.035 + .20 * pow(max(lighting, 0.0), 2.0))
            + rim * (.10 + .32 * abs(lighting));
    color = mix(color, vec3(1.0), clamp(shine, 0.0, .65));
    fragColor = vec4(color, vertexColor.a * coverage);
}
