#version 330
#extension GL_ARB_separate_shader_objects : require
#ifdef OUTLINE
// The glow reaches past the neighbouring row.
#define REACH 2
#endif
#include <vibe:silhouette.glsl>
uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 tile;
layout(location = 0) out vec4 fragColor;

void main() {
#ifdef OUTLINE
    // The quad reaches past the panel: UV .375 to .625 is the panel itself. See LegacyMenuPaint.rowsOutline.
    vec2 size = .25 / max(fwidth(texCoord0), vec2(.00001)), nearest, side;
    vec2 local = (texCoord0 - .5) * 4. * size;
    float radius = mod(tile.x, 512.) / 8., strength = mod(floor(tile.x / 512.), 32.) / 20.;
    float stroke = mod(tile.y, 256.) / 16., glow = floor(tile.y / 256.);
    float d;
    if (tile.x >= 16384.) {
        radius = min(radius, min(size.x, size.y) * .5);
        vec2 q = abs(local) - size * .5 + radius;
        d = length(max(q, 0.)) + min(max(q.x, q.y), 0.) - radius;
    } else d = silhouette(local, size, radius, nearest, side);
    d = abs(d) - stroke;
    float falloff = clamp(1. - d / max(glow, .001), 0., 1.);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * max(clamp(.5 - d, 0., 1.), .35 * strength * falloff * falloff));
#else
    vec2 size = .5 / max(fwidth(texCoord0), vec2(.00001)), nearest, side;
    float d = silhouette((texCoord0 * 2. - 1.) * size, size, tile.x / 64., nearest, side);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * clamp(.5 - d, 0., 1.));
#endif
}
