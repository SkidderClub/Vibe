#version 330
#extension GL_ARB_separate_shader_objects : require
// Loaded from the jar before Minecraft's resource packs exist, so it must not use includes.
layout(std140) uniform Startup {
    vec4 Screen; // width and height in pixels, seconds, pixels per unit
    vec4 Card;   // left, top, width, height in units
    vec4 Bar;    // left, top, width, height in units
    vec4 State;  // progress, intro, floor and pool below the bar's top
    vec4 Accent;
    vec4 Wax;
    vec4 Light;
    vec4 Back;
    vec4 Drops[12];
    vec4 Forms[12];
    vec4 Necks[12];
};
layout(location = 0) out vec4 fragColor;

float seeded(float value) { return fract(sin(value * 12.9898 + 78.233) * 43758.5453); }
float unite(float a, float b, float amount) {
    float h = clamp(.5 + .5 * (b - a) / amount, 0., 1.);
    return mix(b, a, h) - amount * h * (1. - h);
}
float roundBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - radius;
}
float capsule(vec2 p, vec2 a, vec2 b, float radius) {
    vec2 delta = b - a;
    return length(p - a - delta * clamp(dot(p - a, delta) / max(.001, dot(delta, delta)), 0., 1.)) - radius;
}

// Wax rising from the lower pool into the upper one. p.y runs from 0 at the bottom to 1 at the top.
float lamp(vec2 p, float aspect, float time, float seedOffset, float size) {
    float wax = min(p.y - .105 - .008 * sin(p.x * 7. + time * .7) - .006 * sin(p.x * 12. - time * .46),
                    .93 + .009 * sin(p.x * 6.2 - time * .47) + .005 * sin(p.x * 13. + time * .61) - p.y);
    for (int i = 0; i < 9; i++) {
        float n = float(i) + seedOffset;
        float seed = seeded(n + 1.7);
        float life = 8.5 + 3. * seeded(n + 7.1);
        float period = life + 1.5 + 3. * seeded(n + 12.8);
        // Start in the middle of the animation, so the first frames already show moving wax.
        float clock = time + 30. + n * 2.31;
        float age = mod(clock, period);
        if (age >= life) continue;
        float r = (.038 + .033 * seeded(n * 3.1 + floor(clock / period) * 7.3 + 19.)) * (.85 + .15 * seed) * size;
        float travel = smoothstep(.55, life, age);
        float arrival = smoothstep(.76, 1., travel);
        vec2 center = vec2((.06 + float(i) * .11 + sin(travel * 4.4 + seed * 6.28) * (.018 + .018 * seed)) * aspect,
                .105 - r * .8 + travel * (.82 + r * 2.85));
        float wobble = sin(age * 1.15 + seed * 6.28);
        vec2 stretch = vec2(.87 + .065 * wobble + .26 * arrival, 1.16 - .08 * wobble - .34 * arrival);
        float angle = .23 * sin(age * .71 + seed * 6.28);
        vec2 offset = mat2(cos(angle), -sin(angle), sin(angle), cos(angle)) * (p - center);
        r *= .35 + .65 * smoothstep(0., .85, age);
        vec2 shape = offset / (stretch * r);
        float bend = shape.y / sqrt(1. + .25 * shape.y * shape.y);
        shape.x = shape.x * (1. + .12 * bend) + .23 * sin(age * .62 + seed * 8.) * (bend * bend - .25);
        wax = unite(wax, (length(shape) - 1.) * r * min(stretch.x, stretch.y), max(.012, r * .58));
    }
    return wax;
}

void over(inout vec3 behind, vec3 color, float opacity) { behind = mix(behind, color, clamp(opacity, 0., 1.)); }

void bar(inout vec3 color, vec2 pixel) {
    vec2 p = pixel - Bar.xy, size = Bar.zw;
    float time = Screen.z, pool = State.w, bottom = State.z;
    if (p.x < -24. || p.x > size.x + 24. || p.y < -16. || p.y > bottom + 6.) return;
    float aa = .65 / Screen.w, fill = size.x * State.x;
    float track = roundBox(p - size * .5, size * .5 + 1., size.y * .5 + 1.);
    float liquid = 10000.;
    if (fill > .01) {
        float ripple = .42 * sin(p.x * .048 - time * 1.1) + .22 * sin(p.x * .105 + time * .7);
        liquid = roundBox(p - vec2(fill * .5, size.y * .5 + ripple), vec2(fill, size.y) * .5, min(size.y, fill) * .5);
    }
    for (int i = 0; i < 12; i++) {
        vec4 drop = Drops[i], form = Forms[i], neck = Necks[i];
        if (drop.z < .01 || drop.w < .01) continue;
        vec2 delta = p - drop.xy;
        vec2 shape = vec2(form.x * delta.x + form.y * delta.y, -form.y * delta.x + form.x * delta.y) / drop.zw;
        shape.x /= max(.50, 1. + form.z * clamp(shape.y, -1., 1.));
        float angle = atan(shape.y, shape.x);
        float outline = 1. + form.w * (.65 * sin(angle * 3. + neck.z) + .35 * cos(angle * 2. - neck.z));
        liquid = unite(liquid, (length(shape) - outline) * min(drop.z, drop.w), max(1.4, neck.w * .35));
        if (neck.y > .01) liquid = unite(liquid,
                capsule(p, vec2(neck.x, size.y - 1.), drop.xy, neck.y), max(1.8, neck.w * .45));
    }
    float visible = (1. - smoothstep(pool - 4., pool + 10., p.y)) * (1. - smoothstep(bottom - 6., bottom + 4., p.y));
    float outside = max(liquid, 0.);
    float glow = (.17 * exp(-outside / 6.5) + .24 * exp(-outside / 2.4)) * (1. - smoothstep(10., 16., outside));
    color += mix(Wax.rgb, Light.rgb, .35) * glow * visible;
    over(color, mix(vec3(.025, .04, .065), Accent.rgb, .055), (1. - smoothstep(-aa, aa, track)) * .90 * visible);
    over(color, mix(Accent.rgb, vec3(1.), .18), exp(-abs(track) / .65) * .23 * visible);

    float coverage = 1. - smoothstep(-aa, aa, liquid);
    vec2 gradient = vec2(dFdx(liquid), dFdy(liquid) * sign(dFdy(p.y)));
    gradient /= max(length(gradient), .001);
    float core = clamp(-liquid / (size.y * .5), 0., 1.);
    float volume = sqrt(max(0., 1. - (1. - core) * (1. - core)));
    vec3 normal = normalize(vec3(gradient * (1. - core), max(.02, volume)));
    float diffuse = max(dot(normal, normalize(vec3(-.4, -.7, .8))), 0.);
    float flow = .5 + .5 * sin(p.x * .055 - time * 1.7 + sin(p.y * .55) * .65);
    vec3 wax = mix(Wax.rgb * .68, Light.rgb, .18 + core * .37 + flow * .10) * (.68 + diffuse * .40);
    wax += mix(Light.rgb, vec3(1.), .3) * pow(max(dot(normal, normalize(vec3(-.25, -.5, 1.))), 0.), 20.) * .24;
    wax = mix(wax, Light.rgb, smoothstep(pool - 12., pool + 6., p.y) * .70);
    over(color, wax, coverage * visible);
    over(color, mix(Light.rgb, vec3(1.), .25), exp(-abs(p.y - 2.) / .65) * .22 * coverage * (1. - smoothstep(-aa, aa, track)));
}

void main() {
    vec2 screen = Screen.xy / Screen.w;
    vec2 pixel = vec2(gl_FragCoord.x, Screen.y - gl_FragCoord.y) / Screen.w;
    float time = Screen.z, intro = State.y;
    vec2 uv = pixel / screen;

    // Large, soft wax behind the glass.
    vec3 color = mix(Back.rgb * .95, Back.rgb * .42, smoothstep(.1, 1., 1. - uv.y));
    color += Accent.rgb * .085 * exp(-dot((uv - vec2(.5, 1.)) * vec2(1.1, 1.5), (uv - vec2(.5, 1.)) * vec2(1.1, 1.5)) * 2.6);
    float aspect = screen.x / screen.y;
    float behind = lamp(vec2(uv.x * aspect, 1. - uv.y), aspect, time * .8, 23., 2.1);
    float soft = 1. - smoothstep(-.035, .012, behind);
    vec3 dim = mix(Wax.rgb * .50, Accent.rgb * .62, clamp(-behind * 7., 0., 1.));
    over(color, dim, soft * .55);
    color += Accent.rgb * exp(-max(behind, 0.) / .055) * (1. - soft) * .10;

    float d = roundBox(pixel - Card.xy - Card.zw * .5, Card.zw * .5, 24.);
    // Shadow and light that the lamp throws around itself.
    color *= 1. - .45 * exp(-max(d, 0.) / 26.) * intro;
    color += Accent.rgb * .11 * exp(-max(d, 0.) / 34.) * step(0., d) * intro;
    float aa = .75 / Screen.w;
    float pane = (1. - smoothstep(-aa, aa, d)) * intro;
    if (pane > 0.) {
        vec2 local = (pixel - Card.xy) / Card.w;
        float wide = Card.z / Card.w;
        float wax = lamp(vec2(local.x, 1. - local.y), wide, time, 0., 1.);
        vec3 inside = mix(color * .55, mix(vec3(.021, .033, .052), Accent.rgb, .17), .62);
        float edge = 1. / (Card.w * Screen.w);
        float solid = 1. - smoothstep(-edge, edge, wax);
        inside += Light.rgb * exp(-max(wax, 0.) / .030) * (1. - solid) * .17;
        vec3 body = mix(Wax.rgb * .85, Light.rgb, .30 + .50 * clamp(-wax * 12., 0., 1.));
        over(inside, body, solid * .80);
        // Keep the text and the bar readable over passing wax.
        float panel = roundBox(pixel - vec2(Bar.x + Bar.z * .5, Bar.y - 6.), vec2(Bar.z * .5 + 14., 32.), 12.);
        over(inside, Back.rgb * .8, (1. - smoothstep(-16., 12., panel)) * .74);
        bar(inside, pixel);
        vec2 q = abs(pixel - Card.xy - Card.zw * .5) - Card.zw * .5 + 24.;
        vec2 outward = max(q, 0.) * sign(pixel - Card.xy - Card.zw * .5);
        outward /= max(length(outward), .001);
        float highlight = clamp(dot(outward, normalize(vec2(-.55, -.85))), 0., 1.);
        over(inside, mix(Accent.rgb, vec3(1.), .45), exp(-abs(d + .5) / .8) * (.30 + highlight * .45) + exp(-abs(d + 2.6) / .9) * .07);
        over(color, inside, pane);
    }
    // A little noise hides the banding of the dark gradient.
    color += (seeded(dot(gl_FragCoord.xy, vec2(.0713, .1137))) - .5) / 255.;
    fragColor = vec4(color, 1.);
}
