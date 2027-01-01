#version 330
#extension GL_ARB_separate_shader_objects : require

// Space ruptured around a Black Flash: the frame smeared outward from the centre (radial streaks, the speed of the
// blow), its colour split into red and cyan toward the edges, a little darker at the rim (and as crimson as Params.z: not at all now).
// The centre (the fighters) stays sharp.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform RuptureConfig {
    // x: radial smear (share of the distance to the centre), y: colour split (texels at the edge),
    // z: crimson grade, w: dark rim
    vec4 Params;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0));
    float edge = smoothstep(0.12, 0.7, r);
    // radial streaks: samples pulled toward the centre along the ray, more at the edges
    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 8; i++) {
        float k = float(i) / 7.0;
        vec2 uv = texCoord - c * Params.x * 8.0 * k * edge;
        float w = 1.0 - 0.6 * k;
        acc += texture(InSampler, uv).rgb * w;
        wsum += w;
    }
    vec3 col = acc / wsum;
    // chromatic split, growing toward the edges
    vec2 split = normalize(c + 1e-5) * Params.y * edge / InSize;
    col.r = mix(col.r, texture(InSampler, texCoord + split).r, edge);
    col.b = mix(col.b, texture(InSampler, texCoord - split).b, edge);
    // crimson grade: the darks go deep red, the lights stay
    float l = dot(col, vec3(0.299, 0.587, 0.114));
    vec3 crimson = vec3(l * 1.25, l * 0.18, l * 0.2);
    col = mix(col, crimson, Params.z * (0.35 + 0.65 * edge));
    // a dark rim
    col *= 1.0 - smoothstep(0.38, 0.95, r) * Params.w;
    fragColor = vec4(col, 1.0);
}
