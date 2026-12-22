// One stepped panel behind equally tall rows. Each texel of Sampler1 describes a row: fifteen bits of width,
// one bit for right alignment, then the first and last row of the largest rectangle with that width.
// The rectangles overlap and share one distance field, so no edge remains between two rows.
uniform sampler2D Sampler1;
#ifndef REACH
#define REACH 1
#endif

vec4 rowBytes(int row) { return floor(texelFetch(Sampler1, ivec2(row, 0), 0) * 255. + .5); }
float rowWidth(vec4 bytes, float full) { return (mod(bytes.r, 128.) * 256. + bytes.g) / 32767. * full; }

float silhouette(vec2 local, vec2 size, float radius, out vec2 nearest, out vec2 side) {
    int count = textureSize(Sampler1, 0).x;
    float pitch = size.y / float(count), limit = min(radius, .45 * pitch);
    float align = rowBytes(0).r >= 128. ? 1. : -1.;
    vec2 p = vec2(local.x * align, local.y), halfSize = size * .5;
    int row = clamp(int(floor((p.y + halfSize.y) / pitch)), 0, count - 1);
    float best = 1e9;
    for (int i = max(0, row - REACH); i <= min(count - 1, row + REACH); i++) {
        vec4 bytes = rowBytes(i);
        float width = rowWidth(bytes, size.x);
        vec2 span = vec2(bytes.b, bytes.a + 1.) * pitch - halfSize.y;
        vec2 halfBox = vec2(width, span.y - span.x) * .5;
        vec2 center = vec2(halfSize.x - halfBox.x, (span.x + span.y) * .5);
        // Half of a step belongs to its outer corner and half to its inner corner.
        int next = p.y > center.y ? int(bytes.a) + 1 : int(bytes.b) - 1;
        float r = min(limit, halfBox.x);
        if (p.x < center.x && next >= 0 && next < count) r = min(r, .45 * (width - rowWidth(rowBytes(next), size.x)));
        vec2 q = abs(p - center) - halfBox + r;
        float d = length(max(q, 0.)) + min(max(q.x, q.y), 0.) - r;
        if (d < best) {
            best = d;
            nearest = q;
            side = sign(p - center);
        }
    }
    // Fill the inner corner of each step with a matching arc.
    for (int seam = max(1, row); seam <= min(count - 1, row + 1); seam++) {
        float above = rowWidth(rowBytes(seam - 1), size.x), below = rowWidth(rowBytes(seam), size.x);
        float r = min(limit, .45 * abs(above - below)), into = above < below ? -1. : 1.;
        vec2 v = p - vec2(halfSize.x - min(above, below) - r, float(seam) * pitch - halfSize.y + into * r);
        float d = r - length(v), edge = halfSize.x - max(above, below) - p.x;
        if (r > .25 && v.x > 0. && v.y * into < 0. && d > max(max(-.5 * pitch, p.x - halfSize.x), edge)) {
            best = d;
            nearest = abs(v);
            side = -sign(v);
        }
    }
    side.x *= align;
    return best;
}
