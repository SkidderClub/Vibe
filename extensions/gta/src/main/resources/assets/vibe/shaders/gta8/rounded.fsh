uniform vec3 box; // half width, half height, radius
varying vec2 local;
void main() {
    vec2 q = abs(local) - box.xy + box.z;
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - box.z;
    float pixel = length(vec2(dFdx(local.x), dFdy(local.x)));
    gl_FragColor = vec4(gl_Color.rgb, gl_Color.a * clamp(0.5 - d / pixel, 0.0, 1.0));
}
