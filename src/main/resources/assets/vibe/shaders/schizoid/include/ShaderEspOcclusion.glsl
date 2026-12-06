uniform sampler2D MaskDepth;
uniform sampler2D SceneDepth;
uniform int OcclusionMode;
uniform vec4 OccludedColor;

bool behindWall(vec2 source, vec2 destination) {
    if (OcclusionMode == 2) return true;
    if (OcclusionMode == 0) return false;
    float depth = texture2D(MaskDepth, source).r - 0.000001;
    // Effects follow the silhouette's depth and can also extend behind a nearby wall.
    return depth > texture2D(SceneDepth, source).r || depth > texture2D(SceneDepth, destination).r;
}
