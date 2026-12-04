#version 120

varying vec2 SkinUv;
uniform sampler2D Skin;
uniform vec4 Color;
uniform sampler2D SceneDepth;
uniform vec2 SceneSize;
uniform vec2 SceneOrigin;
uniform int SceneSide;

void main() {
    if (texture2D(Skin, SkinUv).a < 0.1) discard;
    if (SceneSide >= 0) {
        float depth = texture2D(SceneDepth, (gl_FragCoord.xy - SceneOrigin) / SceneSize).r;
        if (gl_FragCoord.z > depth + 0.0000002) discard;
    }
    gl_FragColor = vec4(Color.rgb * Color.a, Color.a);
}
