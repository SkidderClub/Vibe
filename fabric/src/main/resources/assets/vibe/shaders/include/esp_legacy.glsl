// Adapted from Vibe 1.8.9 ShaderFire, ShaderGlass and ShaderAura.
// Each effect reads its own appearance from the same five-row material texture.
vec4 param(int row, int slot) {
    return texelFetch(MaterialSampler, ivec2(slot,row), 0);
}

vec4 effectColor(ivec3 code, int effect, vec2 uv) {
    int row = code.b;
    int base = effect == 4 ? 84 : effect*3;
    vec4 front = param(row, base);
    if ((code.r & 32) != 0 && (effect != 4 || param(row,87).b > .5)) {
        vec4 back = param(row, base+1);
        if (effect == 4) return back;
        back.a *= front.a;
        return back;
    }
    int bits = int(param(row,18).r * 255.0 + .5);
    if ((bits & (1 << effect)) == 0) return front;
    vec3 dir = param(row,19).rgb;
    vec2 axis = dir.xy*2.0-1.0;
    if (effect == 4) {
        // Match EspGradient's screen-space direction and top-left origin.
        axis *= vec2(textureSize(Mask, 0)) * vec2(1.0, -1.0);
    }
    float t = .5 + dot(uv-.5,axis)/max(.001,abs(axis.x)+abs(axis.y));
    float stop = (1.0 - abs(mod(t+2.0*dir.z, 2.0)-1.0))*63.0;
    int x = 20 + int(stop);
    vec4 color = mix(param(row,x), param(row,min(x+1,83)), fract(stop));
    return vec4(color.rgb, color.a*front.a);
}
vec4 combine(vec4 under, vec4 over) {
    float a = over.a + under.a*(1.0-over.a);
    return vec4((over.rgb*over.a+under.rgb*under.a*(1.0-over.a))/max(.0001,a),a);
}
// Only covered pixels need an inward distance. The post chain already computed
// the Euclidean distance on the outside, where the wide halo is most visible.
float nanoInner(vec2 uv, vec2 size, float radius) {
    float reach = max(1.0, radius * .55);
    for (int i = 1; i <= 20; ++i) {
        if (float(i) > reach + .5) break;
        for (int j = 0; j < 8; ++j) {
            if (texture(Mask, uv + DIRECTIONS[j] * float(i) / size).a < .45) {
                float t = (float(i) - .5) / reach;
                return exp(-2.8*t*t) * (1.0 - smoothstep(.65, 1.0, t));
            }
        }
    }
    return 0.0;
}

vec4 nanoLayer(ivec3 code, vec2 uv, vec2 size, bool inside, float distancePx) {
    vec4 paint = effectColor(code, 4, uv);
    vec4 controls = param(code.b,86), extra = param(code.b,87);
    float width = controls.r * 6.0, radius = controls.g * 36.0, strength = controls.b * 2.0;
    if (inside) {
        float inner = 0.0;
        if (extra.r * strength > 0.0) inner = nanoInner(uv, size, radius) * extra.r * strength;
        return vec4(paint.rgb, paint.a * mix(extra.g, 1.0, min(inner, 1.0)));
    }
    float rim = 1.0 - smoothstep(width - .65, width + .65, distancePx);
    float t = max(0.0, distancePx - width) / radius;
    float bloom = strength * exp(-4.5*t*t) * (1.0 - smoothstep(.65, 1.0, t));
    vec3 core = mix(paint.rgb, vec3(1.0), controls.a);
    return vec4(mix(paint.rgb, core, rim), paint.a * mix(min(1.0, bloom), 1.0, rim));
}

vec4 auraLayer(vec4 color, float distance, int Waves, vec4 controls, float time) {
    float Reach = controls.x * (Waves == 1 ? 48.0 : 36.0);
    float Travel = controls.w * 60.0 * time;
    float Spacing = controls.y * 24.0, Width = controls.z * 5.0;
    float Softness = controls.z, Strength = controls.y * 2.0;
    vec3 tint = color.rgb;
    float alpha;
    float fade = 1.0 - smoothstep(Reach * 0.38, Reach, distance);
    if (Waves == 1) {
        float band = abs(mod(distance - Travel + Spacing * 0.5, Spacing) - Spacing * 0.5);
        float crest = 1.0 - smoothstep(max(0.0, Width * 0.5 - 0.55), Width * 0.5 + 0.65, band);
        float halo = 0.16 * exp(-band * band / max(0.5, Width * Width));
        alpha = (crest + halo) * fade * smoothstep(0.15, 2.8, distance);
        tint = mix(tint, vec3(1.0), crest * 0.16);
    } else {
        float falloff = exp(-mix(2.5, 6.0, Softness) * distance / Reach);
        alpha = Strength * falloff * fade;
        tint = mix(tint, vec3(1.0), 0.14 * falloff);
    }
    return vec4(tint, color.a * clamp(alpha, 0.0, 1.0));
}
vec4 glassLayer(ivec3 code, vec2 UV, vec2 Size) {
    vec4 data = param(code.b,11);
    float Refraction = data.x*14.0, Frost = data.y, TintStrength = data.z;
    float RimWidth = data.w*7.0, RimStrength = param(code.b,12).r;
    vec4 mask = effectColor(code,3,UV);
    vec3 tint = mask.rgb;
    float opacity = mask.a;
    mask.a = 1.0;
    vec2 stepSize = RimWidth / Size;
    float left = texture(Mask, UV - vec2(stepSize.x, 0.0)).a;
    float right = texture(Mask, UV + vec2(stepSize.x, 0.0)).a;
    float bottom = texture(Mask, UV - vec2(0.0, stepSize.y)).a;
    float top = texture(Mask, UV + vec2(0.0, stepSize.y)).a;
    float rim = clamp(1.0 - min(min(left, right), min(bottom, top)) / mask.a, 0.0, 1.0);
    vec2 slope = clamp(vec2(right - left, top - bottom) / mask.a, -1.0, 1.0);
    vec2 curve = vec2(sin(UV.y * 31.0), cos(UV.x * 27.0));
    vec2 position = UV + (0.32 * curve + slope) * Refraction / Size;
    vec3 refracted = texture(Scene, position).rgb;
    if (Frost > 0.0) {
        vec2 blur = (1.0 + 5.0 * Frost) / Size;
        vec3 soft = texture(Scene, position + blur).rgb + texture(Scene, position - blur).rgb
                  + texture(Scene, position + vec2(blur.x, -blur.y)).rgb
                  + texture(Scene, position + vec2(-blur.x, blur.y)).rgb;
        refracted = mix(refracted, soft * 0.25, Frost);
    }


    vec3 glass = mix(refracted, tint, TintStrength);
    vec3 highlight = mix(tint, vec3(1.0), 0.32);
    return vec4(mix(glass, highlight, rim * RimStrength), opacity * (0.84 + 0.16 * rim));
}
float randomCell(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float flameNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(randomCell(i), randomCell(i + vec2(1.0, 0.0)), f.x),
               mix(randomCell(i + vec2(0.0, 1.0)), randomCell(i + 1.0), f.x), f.y);
}

void takeSample(vec2 UV, vec2 Size, vec2 offset, float weight, inout vec4 best, inout vec2 source) {
    vec2 candidate = UV + offset / Size;
    vec4 sampleColor = vec4(texture(Mask, candidate).a * weight);
    if (sampleColor.a > best.a) {
        best = sampleColor;
        source = candidate;
    }
}


vec4 fireLayer(ivec3 code, vec2 UV, vec2 Size, float clock) {
    vec4 data = param(code.b,2);
    float Width = data.r*6.0, Height = data.g*32.0, Time = clock*data.b*3.0, Glow = data.a;
    // The tight contour carries the hottest flame color. The alternating diagonal
    // and cardinal samples keep corners connected at narrow outline widths.
    vec4 rim = vec4(0.0);
    vec2 source = UV;
    float r = Width + 0.45;
    float d = r * 0.7071;
    takeSample(UV,Size,vec2(r, 0.0), 0.98, rim, source);
    takeSample(UV,Size,vec2(-r, 0.0), 0.98, rim, source);
    takeSample(UV,Size,vec2(0.0, r), 0.98, rim, source);
    takeSample(UV,Size,vec2(0.0, -r), 0.98, rim, source);
    takeSample(UV,Size,vec2(d, d), 0.95, rim, source);
    takeSample(UV,Size,vec2(-d, d), 0.95, rim, source);
    takeSample(UV,Size,vec2(d, -d), 0.95, rim, source);
    takeSample(UV,Size,vec2(-d, -d), 0.95, rim, source);

    // Three inexpensive upstream probes discard clear space before computing noise.
    vec4 flame = vec4(0.0);
    vec2 flameSource = UV;
    takeSample(UV,Size,vec2(0.0, -Height * 0.26), 0.68, flame, flameSource);
    takeSample(UV,Size,vec2(0.0, -Height * 0.58), 0.42, flame, flameSource);
    takeSample(UV,Size,vec2(0.0, -Height * 0.89), 0.23, flame, flameSource);

    vec4 halo = vec4(0.0);
    vec2 haloSource = UV;
    if (Glow > 0.0 && rim.a < 0.75) {
        float reach = r + 2.0 + 5.0 * Glow;
        float strength = 0.28 * Glow;
        takeSample(UV,Size,vec2(reach, 0.0), strength, halo, haloSource);
        takeSample(UV,Size,vec2(-reach, 0.0), strength, halo, haloSource);
        takeSample(UV,Size,vec2(0.0, reach), strength, halo, haloSource);
        takeSample(UV,Size,vec2(0.0, -reach), strength, halo, haloSource);
    }
    if (max(rim.a, max(flame.a, halo.a)) < 0.003) return vec4(0.0);

    vec2 flow = UV * Size / vec2(3.0 + Height * 0.28, 4.0 + Height * 0.62);
    flow.y -= Time * 2.9;
    float weave = flameNoise(flow * vec2(1.8, 0.85) + vec2(-Time * 0.45, 0.0));
    float energy = 0.65 * flameNoise(flow) + 0.35 * flameNoise(flow * 2.06 + vec2(1.8, -Time));
    float gust = smoothstep(0.16, 0.84, energy);
    float climb = Height * mix(0.24, 1.0, gust);
    float curl = (weave - 0.5) * (1.0 + Height * 0.52);

    // Advection stretches and curls the silhouette upward into flame tongues.
    flame *= 0.20 + 0.48 * gust;
    takeSample(UV,Size,vec2(curl, -climb * 0.43), 0.52 * gust, flame, flameSource);
    takeSample(UV,Size,vec2(curl * 1.28, -climb * 0.72), 0.91 * gust, flame, flameSource);
    takeSample(UV,Size,vec2(curl * 1.65, -climb), 0.64 * gust * gust, flame, flameSource);

    vec4 fire = rim;
    float heat = 0.51 + 0.33 * energy;
    if (flame.a > fire.a) {
        fire = flame;
        source = flameSource;
        heat = 0.12 + 0.36 * energy;
    }
    if (halo.a > fire.a) {
        fire = halo;
        source = haloSource;
        heat = 0.05;
    }
    if (fire.a < 0.003) return vec4(0.0);

    vec4 paint = effectColor(code,0,source);
    vec3 tint = paint.rgb;
    fire.a *= paint.a;
    float warm = smoothstep(0.0, 0.5, tint.r - tint.b);
    vec3 hotColor = mix(vec3(1.0), vec3(1.0, 0.86, 0.48), warm);
    vec3 color = mix(tint * (0.76 + 0.24 * energy), hotColor, heat * heat * 0.76);
    return vec4(color, fire.a * (0.79 + 0.21 * gust));
}
vec4 legacyEsp(ivec3 code, vec2 uv, float time, bool inside, float distancePx) {
    int flags = code.r;
    vec2 size = vec2(textureSize(Mask,0));
    vec4 outColor = vec4(0.0);
    if ((flags & 16) != 0) {
        int side = (flags & 32) != 0 ? 15 : 13;
        vec4 tint = param(code.b,side), mode = param(code.b,side+1);
        if (code.g == 232 && mode.a <= .5) tint.a = 0.0;
        if (!inside && mode.g > .5 && distancePx < 12.0) {
            // Legacy ChamsHalo kernel integrated from the nearest silhouette edge.
            float outside = 0.0;
            for(int i=1;i<=12;++i)
                outside += exp(-float(i*i)/32.0) * clamp(float(i)-distancePx,0.,1.);
            outColor = vec4(tint.rgb, tint.a * outside * (2.2/10.009));
        }
        if (inside) {
            if (mode.r > .5 && side == 13) tint.rgb *= texture(Scene,uv).rgb;
            if (mode.g > .5 || mode.b > .5) {
                // Reconstruct a bevel around the projected silhouette. The outline
                // attachment contains no per-vertex normals.
                vec2 slope = vec2(0);
                for(int i=0;i<8;i++)
                    slope += DIRECTIONS[i]*(1.-step(.45,texture(Mask,uv+DIRECTIONS[i]*3./size).a));
                vec3 normal=normalize(vec3(slope,1.));
                vec3 view=normalize(vec3(.5-uv,1.));
                float facing=clamp(abs(dot(normal,view)),0.,1.);
                if(mode.g > .5) {
                    float rim=pow(1.-facing,2.);
                    tint.rgb=tint.rgb*(1.+.35*rim)+vec3(.12)*rim;
                } else {
                    vec3 reflected=reflect(-view,normal);
                    float band=pow(.5+.5*sin(reflected.y*14.+reflected.x*5.),10.);
                    float shine=pow(max(dot(reflected,normalize(vec3(-.35,.7,.65))),0.),40.);
                    tint.rgb=tint.rgb*(.3+.55*max(normal.y,0.)+.55*band)
                        +vec3(.85,.91,1.)*(.65*shine+.23*band+.28*pow(1.-facing,4.));
                }
            }
            outColor = clamp(tint,0.,1.);
        }
    }
    if (inside && (flags & 8) != 0) outColor = combine(outColor, glassLayer(code,uv,size));
    if (!inside) {
        if ((flags & 2) != 0) outColor = combine(outColor, auraLayer(effectColor(code,1,uv),distancePx,0,param(code.b,5),time));
        if ((flags & 4) != 0) outColor = combine(outColor, auraLayer(effectColor(code,2,uv),distancePx,1,param(code.b,8),time));
        if ((flags & 1) != 0) outColor = combine(outColor, fireLayer(code,uv,size,time));
    }
    if ((flags & 64) != 0) outColor = combine(outColor, nanoLayer(code,uv,size,inside,distancePx));
    return outColor;
}
