#version 330
#extension GL_ARB_separate_shader_objects : require
// Ambient menu particles as distance fields, so they stay smooth at every GUI scale.
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 q = p - a, r = b - a;
    return length(q - r * clamp(dot(q, r) / dot(r, r), 0., 1.));
}
vec2 spin(vec2 p, float a) { float s = sin(a), c = cos(a); return mat2(c, -s, s, c) * p; }
// Folds the plane into one of n mirrored wedges around the x axis.
vec2 fold(vec2 p, float n) {
    float a = atan(p.y, p.x), w = TAU / n;
    a = abs(mod(a + .5 * w, w) - .5 * w);
    return length(p) * vec2(cos(a), sin(a));
}
float star(vec2 p) {
    // Five points: the edge from a tip to the neighbouring notch.
    vec2 q = fold(vec2(p.y, p.x), 5.);
    vec2 tip = vec2(1., 0.), notch = .47 * vec2(cos(TAU / 10.), sin(TAU / 10.));
    vec2 e = notch - tip, r = q - tip;
    float side = e.x * r.y - e.y * r.x;
    return segment(q, tip, notch) * (side < 0. ? 1. : -1.);
}
float heart(vec2 p) {
    p = vec2(abs(p.x), p.y * .98 + .60) / 1.12;
    if (p.x + p.y > 1.) return (length(p - vec2(.25, .75)) - .35355) * 1.12;
    vec2 a = p - vec2(0., 1.), b = p - .5 * max(p.x + p.y, 0.);
    return sqrt(min(dot(a, a), dot(b, b))) * sign(p.x - p.y) * 1.12;
}
float cross_(vec2 p) {
    vec2 q = abs(p);
    if (q.y > q.x) q = q.yx;
    vec2 d = q - vec2(.92, .27) + .13;
    float arm = length(max(d, 0.)) + min(max(d.x, d.y), 0.) - .13;
    return arm;
}
float snowflake(vec2 p) {
    vec2 q = fold(p, 6.);
    float d = segment(q, vec2(0.), vec2(.96, 0.)) - .055;
    d = min(d, segment(q, vec2(.60, 0.), vec2(.82, .20)) - .048);
    d = min(d, segment(q, vec2(.34, 0.), vec2(.52, .17)) - .048);
    return min(d, abs(length(p) - .19) - .035);
}

void main() {
    vec2 tile = floor(texCoord0);
    vec2 p = (fract(texCoord0) - .5) * 8.; // the shape has radius 1, its glow reaches 2
    p.y = -p.y;
    int shape = int(tile.x) >> 9;
    float turn = float(int(tile.x) & 511) / 512. * TAU, age = tile.y / 32.;
    float px = max(length(vec2(dFdx(p.x), dFdy(p.x))), 1e-4);
    vec2 q = spin(p, turn);
    vec3 base = vertexColor.rgb;
    vec3 paint = base;
    float d, glow = .30, fill = 1.;
    float twinkle = .82 + .18 * sin(age * TAU / 4.);

    if (shape == 0) {
        d = star(q) - .04;
        // Every arm has a lit and a shaded facet.
        float a = atan(q.x, q.y), w = TAU / 5.;
        float facet = sign(mod(a + .5 * w, w) - .5 * w);
        paint = mix(base, vec3(1.), .26 + .20 * facet + .30 * (1. - smoothstep(0., .6, length(q))));
        glow = .42 * twinkle;
    } else if (shape == 1) {
        d = length(p) - .86;
        // A glass bead lit from the upper left.
        vec2 n = p / .86;
        float z = sqrt(max(0., 1. - dot(n, n)));
        float lit = clamp(dot(vec3(n, z), normalize(vec3(-.5, .62, .72))), 0., 1.);
        paint = base * (.42 + .62 * lit);
        paint += .35 * base * pow(1. - z, 2.5);
        paint = mix(paint, vec3(1.), .92 * smoothstep(.93, .995, lit));
        fill = .72 + .28 * max(lit, 1. - z);
    } else if (shape == 2) {
        float beat = 1. + .07 * pow(max(0., sin(age * TAU / 2.)), 6.);
        q /= beat;
        d = heart(q);
        paint = base * (.80 + .28 * smoothstep(-.9, .7, q.y));
        float shine = length((q - vec2(-.40, .38)) * mat2(.8, .6, -.6, .8) * vec2(1., 1.9));
        paint = mix(paint, vec3(1.), .70 * (1. - smoothstep(.08, .30, shine)));
        glow = .36;
    } else if (shape == 3) {
        d = cross_(q);
        paint = mix(base, vec3(1.), .55 * (1. - smoothstep(.0, .55, length(q))) + .10);
        paint *= 1. - .22 * smoothstep(-.14, .0, d);
    } else {
        d = snowflake(q);
        paint = mix(base, vec3(1.), .55 - .25 * smoothstep(.2, 1., length(q)));
        glow = .24 * twinkle;
    }

    float edge = max(px, .02);
    float cover = (1. - smoothstep(-.5 * edge, .5 * edge, d)) * fill;
    float halo = glow * exp(-3.2 * max(d, 0.)) * (1. - smoothstep(1.45, 1.98, length(p)));
    float alpha = cover + halo * (1. - cover);
    if (alpha < .003) discard;
    vec3 color = mix(base, clamp(paint, 0., 1.), cover / alpha);
    fragColor = vec4(color, alpha * vertexColor.a);
}
