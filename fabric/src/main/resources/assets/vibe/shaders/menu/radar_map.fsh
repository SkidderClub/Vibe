#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 tile;
layout(location = 0) out vec4 fragColor;

void main() {
    // Clip the stationary view before rotating the terrain beneath it.
    vec2 size = .5 / max(fwidth(texCoord0), vec2(.00001));
    vec2 local = (texCoord0 * 2. - 1.) * size;
    float side = min(size.x, size.y);
    float radius = side * mod(tile.y, 128.) / 200.;
    vec2 q = abs(local) - .5 * size + radius;
    float distanceToEdge = length(max(q, 0.)) + min(max(q.x, q.y), 0.) - radius;
    if (distanceToEdge >= 0.) discard;
    float angle = radians(tile.x / 32.);
    mat2 inverseRotation = mat2(cos(angle), -sin(angle), sin(angle), cos(angle));
    vec4 bytes = floor(vertexColor * 255. + .5);
    float span = (bytes.b + (bytes.a - 1.) * 256.) / 4096.;
    vec2 fine = mod(floor(tile.y / vec2(128., 2048.)), 16.);
    vec2 uv = vec2(.5) + (bytes.rg * 16. + fine - 2048.) / 8192. + inverseRotation * local * (span / side);
    if (any(lessThan(uv, vec2(0.))) || any(greaterThan(uv, vec2(1.)))) discard;
    fragColor = texture(Sampler0, uv);
    fragColor.a *= smoothstep(0., 1., -distanceToEdge);
}
