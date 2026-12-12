#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D SourceSampler;
uniform sampler2D MaterialSampler;
layout(location = 0) in vec2 UV;
layout(location = 0) out vec4 fragColor;
#define FieldSize vec2(textureSize(SourceSampler, 0))
#define Limit int(texelFetch(MaterialSampler,ivec2(17,0),0).r*255.0+.5)
const int Vertical = 0;
vec4 packOffset(vec2 offset) {
    return vec4((offset + 128.0) / 255.0, 0.0, 1.0);
}

float unpackX(vec4 value) {
    return floor(value.r * 255.0 + 0.5) - 128.0;
}

void consider(float y, inout float distanceSquared, inout vec2 nearest) {
    vec4 candidate = texture(SourceSampler, UV + vec2(0.0, y / FieldSize.y));
    float x = unpackX(candidate);
    float distance = x * x + y * y;
    if (candidate.a > 0.5 && distance < distanceSquared) {
        distanceSquared = distance;
        nearest = vec2(x, y);
    }
}

void main() {
    if (Vertical == 0) {
        if (texture(SourceSampler, UV).a > 0.002) {
            fragColor = packOffset(vec2(0.0));
            return;
        }
        for (int i = 1; i <= 52; i++) {
            if (i > Limit) break;
            vec2 stepX = vec2(float(i) / FieldSize.x, 0.0);
            if (texture(SourceSampler, UV + stepX).a > 0.002) {
                fragColor = packOffset(vec2(float(i), 0.0));
                return;
            }
            if (texture(SourceSampler, UV - stepX).a > 0.002) {
                fragColor = packOffset(vec2(-float(i), 0.0));
                return;
            }
        }
        fragColor = vec4(0.0);
        return;
    }

    // This row search combines each row's nearest horizontal seed with its vertical offset.
    // The result is a Euclidean distance to the posed silhouette, including around corners.
    float distanceSquared = float(Limit * Limit + 1);
    vec2 nearest = vec2(0.0);
    consider(0.0, distanceSquared, nearest);
    for (int i = 1; i <= 52; i++) {
        if (i > Limit || float(i * i) >= distanceSquared) break;
        consider(float(i), distanceSquared, nearest);
        consider(-float(i), distanceSquared, nearest);
    }
    fragColor = distanceSquared <= float(Limit * Limit) ? packOffset(nearest) : vec4(0.0);
}
