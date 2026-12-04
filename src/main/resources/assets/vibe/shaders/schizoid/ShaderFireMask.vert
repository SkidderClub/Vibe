#version 120

varying vec2 SkinUv;

void main() {
    SkinUv = gl_MultiTexCoord0.xy;
    gl_Position = ftransform();
}
