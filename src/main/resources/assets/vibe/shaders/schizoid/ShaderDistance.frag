#version 120

uniform sampler2D Source;
uniform vec2 FieldSize;
uniform int Limit;
uniform int Vertical;
varying vec2 UV;

vec4 packOffset(vec2 offset) {
    return vec4((offset + 128.0) / 255.0, 0.0, 1.0);
}

float unpackX(vec4 value) {
    return floor(value.r * 255.0 + 0.5) - 128.0;
}

void consider(float y, inout float distanceSquared, inout vec2 nearest) {
    vec4 candidate = texture2D(Source, UV + vec2(0.0, y / FieldSize.y));
    float x = unpackX(candidate);
    float distance = x * x + y * y;
    if (candidate.a > 0.5 && distance < distanceSquared) {
        distanceSquared = distance;
        nearest = vec2(x, y);
    }
}

void main() {
    if (Vertical == 0) {
        if (texture2D(Source, UV).a > 0.002) {
            gl_FragColor = packOffset(vec2(0.0));
            return;
        }
        for (int i = 1; i <= 52; i++) {
            if (i > Limit) break;
            vec2 stepX = vec2(float(i) / FieldSize.x, 0.0);
            if (texture2D(Source, UV + stepX).a > 0.002) {
                gl_FragColor = packOffset(vec2(float(i), 0.0));
                return;
            }
            if (texture2D(Source, UV - stepX).a > 0.002) {
                gl_FragColor = packOffset(vec2(-float(i), 0.0));
                return;
            }
        }
        gl_FragColor = vec4(0.0);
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
    gl_FragColor = distanceSquared <= float(Limit * Limit) ? packOffset(nearest) : vec4(0.0);
}
