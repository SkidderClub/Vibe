#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
#ifdef HUD_WAX
#define HUD_LAVA
#endif
#ifdef SILHOUETTE
#include <vibe:silhouette.glsl>
#endif

uniform sampler2D Sampler0;
const float CLOCK_SIDE = 4096.; // LegacyMenuPaint.clock
layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 tile;
layout(location = 0) out vec4 fragColor;

float seeded(float value) { return fract(sin(value * 12.9898 + 78.233) * 43758.5453); }
float unite(float a, float b, float amount) {
    float h = clamp(.5 + .5 * (b - a) / amount, 0., 1.);
    return mix(b, a, h) - amount * h * (1. - h);
}

void main() {
    int state = int(vertexColor.a * 255. + .5);
    float scale = float(max(1, state & 15));
    bool window = (state & 16) != 0;
    float hover = float(state >> 5) / 7.;
    vec2 uv = (texCoord0 - .25) * 2.;
    vec2 size = .5 / max(fwidth(texCoord0), vec2(.00001));
    float radius = min(scale * (window ? 14. : 10.), min(size.x, size.y) * .5);
#if defined(HUD_LAVA) || defined(HUD_GLASS)
    window = true;
    hover = 0.;
    vec2 parameters = floor(tile / CLOCK_SIDE);
    radius = min(scale * (parameters.x + parameters.y * 8.), min(size.x, size.y) * .5);
#endif
    vec2 local = (uv - .5) * size;
#ifdef SILHOUETTE
    vec2 q, side;
    float d = silhouette(local, size, radius, q, side);
#else
    vec2 q = abs(local) - size * .5 + radius, side = sign(local);
    float d = length(max(q, 0.)) + min(max(q.x, q.y), 0.) - radius;
#endif
    float pane = 1. - smoothstep(-.8, .15, d);
    if (pane <= 0.) discard;
    vec2 outward = max(q, 0.) * side;
    outward /= max(length(outward), .001);
    float rim = exp(-abs(d + scale * .35) / max(.7, scale * .65));
    float inner = exp(-abs(d + scale * 2.6) / max(.8, scale * .9));
    float highlight = clamp(dot(outward, normalize(vec2(-.55, -.85))), 0., 1.);
    vec3 accent = vertexColor.rgb;
    vec3 tint = mix(vec3(.021,.033,.052), accent, window ? .17 : .22);
    float alpha = window ? .36 : .40 + .12 * hover;
    vec3 color = tint * alpha;
#ifdef HUD_WAX
    // The scene and its refractive rim were already drawn by the LiquidGlass pass.
    color = vec3(0.);
    alpha = 0.;
#endif
#ifdef FROSTED
    // Legacy MenuGlass samples its reduced-size frosted scene, bending the sampling point at the bevel.
    float bend = exp(-abs(d) / max(1., scale * 9.));
    vec2 direction = outward * vec2(1., sign(dFdy(texCoord0.y)));
    vec2 refracted = (gl_FragCoord.xy - direction * bend * scale * 4.) / max(ScreenSize, vec2(1.));
    vec3 scene = texture(Sampler0, refracted).rgb;
    float brightness = window ? .96 : .79;
    float tintAmount = window ? .18 : .44;
    // Keep some of the window's moving wax visible through a translucent control.
    alpha = window ? 1. : .78 + hover * .14;
    color = (mix(scene * brightness, tint, tintAmount) + accent * hover * .045) * alpha;
#endif

#ifdef HUD_GLASS
    vec3 gleam = mix(accent, vec3(1.), .68);
    float reflection = rim * (.24 + highlight * .43) + inner * .09 + .08 * (1. - uv.y);
    fragColor = vec4(mix(tint, gleam, reflection), (.55 + reflection * .45) * pane * float(state >> 4) / 15.);
    return;
#endif
    vec2 clockTile = mod(tile, CLOCK_SIDE);
    float time = (clockTile.x + clockTile.y * CLOCK_SIDE) / 1000.;
    vec2 p = vec2(uv.x * size.x / size.y, 1. - uv.y);
    float wax = min(p.y - .105 - .008 * sin(p.x * 7. + time * .7) - .006 * sin(p.x * 12. - time * .46),
                    .925 + .009 * sin(p.x * 6.2 - time * .47) + .005 * sin(p.x * 13. + time * .61) - p.y);
    if (window) {
        for (int i = 0; i < 8; i++) {
            float n = float(i);
            float seed = seeded(n + 1.7);
            float life = 8.5 + 3. * seeded(n + 7.1);
            float period = life + 4. + 4. * seeded(n + 12.8);
            float clock = time + n * 2.31;
            float age = mod(clock, period);
            if (age >= life) continue;
            float r = (.038 + .033 * seeded(n * 3.1 + floor(clock / period) * 7.3 + 19.)) * (.85 + .15 * seed);
            float travel = smoothstep(.55, life, age);
            float arrival = smoothstep(.76, 1., travel);
            vec2 center = vec2((.09 + n * .117 + sin(travel * 4.4 + seed * 6.28) * (.018 + .018 * seed)) * size.x / size.y,
                    .105 - r * .8 + travel * (.82 + r * 2.85));
            // Outside the wax halo, there is no visible contribution from this bubble.
            if (any(greaterThan(abs(p - center), vec2(r * 1.65 + .13)))) continue;
            vec2 stretch = vec2(.87 + .065 * sin(age * 1.15 + seed * 6.28) + .26 * arrival,
                    1.16 - .08 * sin(age * 1.15 + seed * 6.28) - .34 * arrival);
            float angle = .23 * sin(age * .71 + seed * 6.28);
            vec2 offset = mat2(cos(angle), -sin(angle), sin(angle), cos(angle)) * (p - center);
            r *= .35 + .65 * smoothstep(0., .85, age);
            vec2 shape = offset / (stretch * r);
            float bend = shape.y / sqrt(1. + .25 * shape.y * shape.y);
            shape.x = shape.x * (1. + .12 * bend) + .23 * sin(age * .62 + seed * 8.) * (bend * bend - .25);
            wax = unite(wax, (length(shape) - 1.) * r * min(stretch.x, stretch.y), max(.012, r * .58));
        }
    }
    float solid = 1. - smoothstep(-1. / size.y, 1. / size.y, wax);
    vec3 light = mix(accent, vec3(1.), .40);
    float halo = exp(-max(wax, 0.) / .030) * (1. - solid);
    float liquid = window ? .72 * solid : .075 * solid;
    vec3 waxColor = mix(accent * .72, light, .44 + .42 * clamp(-wax * 12., 0., 1.));
    color = waxColor * liquid + color * (1. - liquid);
    alpha = mix(alpha, 1., liquid);
    color += light * halo * (window ? .18 : .065 + hover * .14);
    float sheen = rim * (.16 + highlight * .37 + hover * .25) + inner * .055;
    color = mix(color, light, sheen);
    alpha = max(alpha, sheen);
#ifndef HUD_LAVA
    vec2 mode = floor(tile / CLOCK_SIDE);
    float day = (mode.x + mode.y * 8.) / 63.;
    if (day > 0.) {
        // White glass keeps a hint of the accent, the moving wax and the scene behind it.
        vec3 paper = mix(window ? vec3(.925, .945, .97) : vec3(.995), mix(accent, vec3(1.), .45), window ? .10 : .06 + hover * .55);
        paper = mix(paper, mix(light, vec3(1.), .42), liquid * (window ? .75 : .5));
        paper = mix(paper, mix(accent, vec3(.55, .62, .70), .5), rim * (.22 + hover * .3));
        color = mix(color / max(alpha, .001), paper, day * (window ? .90 : .94));
        alpha = mix(alpha, max(alpha, window ? .97 : .93), day);
        color *= alpha;
    }
#endif
    fragColor = vec4(color / max(alpha, .001), alpha * pane);
#ifdef HUD_LAVA
    fragColor.a *= float(state >> 4) / 15.;
#endif
}
