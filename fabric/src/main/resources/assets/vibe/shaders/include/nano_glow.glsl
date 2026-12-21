// Shared by silhouette outlines and two-sided strokes. All distances are in pixels.
vec4 nanoGlow(vec4 paint, float distancePx, float width, float radius, float strength, float brightness) {
    float rim = 1.0 - smoothstep(width - .65, width + .65, distancePx);
    float t = max(0.0, distancePx - width) / radius;
    float bloom = strength * exp(-4.5*t*t) * (1.0 - smoothstep(.65, 1.0, t));
    vec3 core = mix(paint.rgb, vec3(1.0), brightness);
    return vec4(mix(paint.rgb, core, rim), paint.a * mix(min(1.0, bloom), 1.0, rim));
}
