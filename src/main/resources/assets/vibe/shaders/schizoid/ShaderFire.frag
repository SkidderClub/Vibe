#version 120

varying vec2 UV;
uniform sampler2D Mask;
uniform sampler2D MaskDepth;
uniform sampler2D SceneDepth;
uniform int ClipScene;
uniform vec2 Size;
uniform float Width;
uniform float Height;
uniform float Time;
uniform float Glow;

float randomCell(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(randomCell(i), randomCell(i + vec2(1.0, 0.0)), f.x),
               mix(randomCell(i + vec2(0.0, 1.0)), randomCell(i + 1.0), f.x), f.y);
}

void takeSample(vec2 offset, float weight, inout vec4 best, inout vec2 source) {
    vec2 candidate = UV + offset / Size;
    vec4 sampleColor = texture2D(Mask, candidate) * weight;
    if (sampleColor.a > best.a) {
        best = sampleColor;
        source = candidate;
    }
}

void main() {
    if (texture2D(Mask, UV).a > 0.002) discard;

    // The tight contour carries the hottest flame color. The alternating diagonal
    // and cardinal samples keep corners connected at narrow outline widths.
    vec4 rim = vec4(0.0);
    vec2 source = UV;
    float r = Width + 0.45;
    float d = r * 0.7071;
    takeSample(vec2(r, 0.0), 0.98, rim, source);
    takeSample(vec2(-r, 0.0), 0.98, rim, source);
    takeSample(vec2(0.0, r), 0.98, rim, source);
    takeSample(vec2(0.0, -r), 0.98, rim, source);
    takeSample(vec2(d, d), 0.95, rim, source);
    takeSample(vec2(-d, d), 0.95, rim, source);
    takeSample(vec2(d, -d), 0.95, rim, source);
    takeSample(vec2(-d, -d), 0.95, rim, source);

    // Three inexpensive upstream probes discard clear space before computing noise.
    vec4 flame = vec4(0.0);
    vec2 flameSource = UV;
    takeSample(vec2(0.0, -Height * 0.26), 0.68, flame, flameSource);
    takeSample(vec2(0.0, -Height * 0.58), 0.42, flame, flameSource);
    takeSample(vec2(0.0, -Height * 0.89), 0.23, flame, flameSource);

    vec4 halo = vec4(0.0);
    vec2 haloSource = UV;
    if (Glow > 0.0 && rim.a < 0.75) {
        float reach = r + 2.0 + 5.0 * Glow;
        float strength = 0.28 * Glow;
        takeSample(vec2(reach, 0.0), strength, halo, haloSource);
        takeSample(vec2(-reach, 0.0), strength, halo, haloSource);
        takeSample(vec2(0.0, reach), strength, halo, haloSource);
        takeSample(vec2(0.0, -reach), strength, halo, haloSource);
    }
    if (max(rim.a, max(flame.a, halo.a)) < 0.003) discard;

    vec2 flow = UV * Size / vec2(3.0 + Height * 0.28, 4.0 + Height * 0.62);
    flow.y -= Time * 2.9;
    float weave = noise(flow * vec2(1.8, 0.85) + vec2(-Time * 0.45, 0.0));
    float energy = 0.65 * noise(flow) + 0.35 * noise(flow * 2.06 + vec2(1.8, -Time));
    float gust = smoothstep(0.16, 0.84, energy);
    float climb = Height * mix(0.24, 1.0, gust);
    float curl = (weave - 0.5) * (1.0 + Height * 0.52);

    // Advection stretches and curls the silhouette upward into flame tongues.
    flame *= 0.20 + 0.48 * gust;
    takeSample(vec2(curl, -climb * 0.43), 0.52 * gust, flame, flameSource);
    takeSample(vec2(curl * 1.28, -climb * 0.72), 0.91 * gust, flame, flameSource);
    takeSample(vec2(curl * 1.65, -climb), 0.64 * gust * gust, flame, flameSource);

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
    if (fire.a < 0.003) discard;
    if (ClipScene != 0 && texture2D(MaskDepth, source).r > texture2D(SceneDepth, UV).r + 0.000001) discard;

    vec3 tint = fire.rgb / fire.a;
    float warm = smoothstep(0.0, 0.5, tint.r - tint.b);
    vec3 hotColor = mix(vec3(1.0), vec3(1.0, 0.86, 0.48), warm);
    vec3 color = mix(tint * (0.76 + 0.24 * energy), hotColor, heat * heat * 0.76);
    gl_FragColor = vec4(color, fire.a * (0.79 + 0.21 * gust));
}
