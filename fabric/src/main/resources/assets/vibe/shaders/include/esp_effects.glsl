const vec2 DIRECTIONS[8] = vec2[8](
    vec2(1,0), vec2(0,1), vec2(-1,0), vec2(0,-1),
    vec2(.707,.707), vec2(-.707,.707), vec2(-.707,-.707), vec2(.707,-.707));
const vec3 PALETTE[5] = vec3[5](
    vec3(.24,.91,.98), vec3(1,.75,.22), vec3(1,.28,.32),
    vec3(.68,.39,1), vec3(.91,.97,1));

vec3 hue(float phase) {
    return .57 + .43 * cos(6.283185 * (phase + vec3(0,.66,.33)));
}

float noise(vec2 p) {
    vec2 a = floor(p), f = smoothstep(vec2(0), vec2(1), fract(p));
    vec4 corners = fract(sin(vec4(dot(a, vec2(41.7,289.1)), dot(a+vec2(1,0), vec2(41.7,289.1)),
            dot(a+vec2(0,1), vec2(41.7,289.1)), dot(a+vec2(1,1), vec2(41.7,289.1)))) * 43758.5453);
    return mix(mix(corners.x,corners.y,f.x), mix(corners.z,corners.w,f.x), f.y);
}

vec2 refractionOffset(vec2 uv, float time) {
    return vec2(sin(uv.y * 120.0 + time), cos(uv.x * 110.0 - time)) * 3.0;
}

vec4 espEffect(int flags, int mode, int palette, float strength, float time, vec2 uv,
               float inside, float distancePx, vec3 refracted) {
    float rim = (1.0 - smoothstep(1.7, 3.0, distancePx)) * (1.0 - inside);
    float halo = (1.0 - smoothstep(0.0, 10.0, distancePx)) * (1.0 - inside);
    vec3 color = PALETTE[palette];
    if (mode == 1) color = mix(color, PALETTE[(palette + 2) % 5], .5 + .5*sin(time * 2.0));
    if (mode == 2) color = hue(time * .15);
    if (mode == 3) color = mix(vec3(.27,.96,.78), vec3(.70,.40,.98),
            .5 + .5*sin(uv.x * 6.283 + uv.y * 2.1 + time));
    float opacity = rim * .86;
    if ((flags & 2) != 0) opacity = max(opacity, halo * halo * .85);
    if ((flags & 4) != 0) {
        float waves = pow(max(0.0, sin(distancePx * 1.6 - time * 10.0)), 2.0);
        opacity = max(opacity, halo * waves * .75);
    }
    if ((flags & 1) != 0) {
        float flame = noise(uv * vec2(110.0, 60.0) - vec2(0.0, time * 4.0));
        float hot = smoothstep(.30, .68, flame + halo * .42);
        color = mix(color, mix(vec3(.96,.24,.055), vec3(1.0,.95,.55), hot), .65);
        opacity = max(opacity, halo * hot * .86);
    }
    if ((flags & 8) != 0) {
        float facet = pow(.5 + .5 * sin((uv.x+uv.y*.7)*210.0 + time * .8), 13.0);
        color = mix(color, refracted, inside * .68);
        color = mix(color, vec3(.92,.98,1.0), facet * .36 + rim * .30);
        opacity = max(opacity, inside * (.26 + facet*.26) + halo*.24);
    }
    return vec4(color, clamp(opacity * strength, 0.0, 1.0));
}
