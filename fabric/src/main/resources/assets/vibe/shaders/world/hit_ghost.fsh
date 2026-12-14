#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Impact {
    mat4 Projection;
    mat4 View;
    vec4 Ink;
    vec4 Options;
    vec4 Flags;
    vec4 Vertices[576];
};
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) out vec4 fragColor;
bool hidden() {
    return gl_FragCoord.z < texelFetch(Sampler1, ivec2(gl_FragCoord.xy), 0).r;
}
layout(location = 0) in vec2 uv;
layout(location = 1) in vec3 normal;
layout(location = 2) in vec3 viewPosition;
void main(){
    if (Flags.x < .5 && hidden()) discard;
    vec3 Tint = Ink.rgb;
    float Opacity = Ink.a, SkinMix = Options.x, GlowStrength = Options.y;
    int BrightnessOnly = int(Options.z), MaskPass = int(Options.w), OuterLayer = int(Flags.y);
    vec4 skin=texture(Sampler0,uv);
    if(OuterLayer==1&&skin.a<0.1)discard;
    float luminance=dot(skin.rgb,vec3(0.2126,0.7152,0.0722));
    vec3 detail=BrightnessOnly==1?Tint*luminance:skin.rgb;
    float edge=pow(1.0-abs(dot(normalize(normal),normalize(-viewPosition))),2.5);
    vec3 color=mix(Tint,detail,SkinMix);
    color=mix(color,min(vec3(1.0),Tint*1.35+0.15),edge*0.38);
    float alpha=Opacity*(0.65+0.35*edge);
    fragColor=MaskPass==1?vec4(Tint*alpha*GlowStrength,alpha):vec4(color,alpha);
}
