// Which surface of a pixel the current fog pass works on, and how much fog that surface gets.
// layer 0: everything already drawn. layer 1: transparent surfaces that wrote depth, told apart by the
// solid depth in Sampler2. layer 2: improved transparency, whose nearest depth is Sampler2's blue channel.
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

float fogDepth(vec2 at, float layer, out bool covered) {
    float depth = texture(Sampler1, at).r;
    covered = true;
    if (layer > 1.5) {
        float nearest = texture(Sampler2, at).b;
        covered = nearest > depth;
        depth = max(depth, nearest);
    } else if (layer > .5) covered = depth > texture(Sampler2, at).r;
    return depth;
}

// planes: near plane, far plane, fog start, fog end.
float fogAmount(float depth, vec4 planes, float sky) {
    if (depth <= .000001 && sky < .5) return 0.;
    // Minecraft 26.4 projects the near plane to 1 and the far plane to 0.
    float distanceZ = planes.x / max(.000001, mix(planes.x / planes.y, 1., depth));
    return clamp((distanceZ - planes.z) / max(.000001, planes.w - planes.z), 0., 1.);
}
