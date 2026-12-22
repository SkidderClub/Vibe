varying vec2 local;
void main() {
    gl_Position = ftransform();
    gl_FrontColor = gl_Color;
    local = gl_MultiTexCoord0.xy;
}
