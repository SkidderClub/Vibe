#version 120

varying vec2 SkinUv;
uniform sampler2D Skin;
uniform vec4 Color;
uniform sampler2D SceneDepth;
uniform vec2 SceneSize;
uniform vec2 SceneOrigin;
uniform int SceneSide;
uniform int GradientCount;
uniform vec2 GradientSize;
uniform vec2 GradientDirection;
uniform float GradientPhase;
uniform vec4 GradientColors[8];
uniform float GradientStops[8];

vec4 gradientColor() {
    vec2 p = vec2(gl_FragCoord.x, GradientSize.y - gl_FragCoord.y);
    float extent = max(0.001, dot(abs(GradientDirection), GradientSize));
    float t = 0.5 + dot(p - GradientSize * 0.5, GradientDirection) / extent;
    t = 1.0 - abs(mod(t + GradientPhase, 2.0) - 1.0);
    vec4 result = GradientColors[0];
    for (int i = 1; i < 8; i++) {
        if (i < GradientCount) {
            float span = max(0.00001, GradientStops[i] - GradientStops[i - 1]);
            result = mix(result, GradientColors[i], clamp((t - GradientStops[i - 1]) / span, 0.0, 1.0));
        }
    }
    return result;
}

void main() {
    if (texture2D(Skin, SkinUv).a < 0.1) discard;
    if (SceneSide >= 0) {
        float depth = texture2D(SceneDepth, (gl_FragCoord.xy - SceneOrigin) / SceneSize).r;
        if (gl_FragCoord.z > depth + 0.0000002) discard;
    }
    vec4 tint = Color;
    if (GradientCount > 0) {
        tint = gradientColor();
        tint.a *= Color.a;
    }
    gl_FragColor = vec4(tint.rgb * tint.a, tint.a);
}
