#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 local;
layout(location = 1) out vec4 vertexColor;
layout(location = 2) flat out vec3 shape;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // Integer UV tiles hold the shape: quarter-unit radius and stroke, corner percent, 1/64 pixel scale.
    vec2 tile = floor(UV0);
    float scale = floor(tile.y / 51.) / 64.;
    shape = vec3(vec2(mod(tile.x, 1024.), floor(tile.x / 1024.)) * .25 * scale, mod(tile.y, 51.) * .01);
    local = fract(UV0) * 4. - 2.;
    vertexColor = Color;
}
