#version 330
#extension GL_ARB_separate_shader_objects : require

// Batto Circle's darkness (client/render/BattoDark): the world gone black but for what was marked for it: bodies that move
// (green below a quarter: a dark shape with a faint cold rim) and the light of her own circle (green above it). Strong
// coloured light, a beam or a blast, still shows a little.

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};

layout(std140) uniform DarkConfig {
    // x: how dark, y: 1 keeps her own hands (first person)
    vec4 Params;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

bool marked(vec3 c) {
    return c.r > 0.994 && c.b > 0.994 && c.g < 0.95; // (over half green: other light on top of the circle's)
}

// How much of a moving body is at this point (0 none).
float body(vec2 uv) {
    vec3 c = texture(InSampler, uv).rgb;
    return marked(c) && c.g < 0.265 ? c.g * 4.0 : 0.0;
}

void main() {
    vec2 px = 1.0 / InSize * max(1.0, InSize.y / 720.0);
    vec3 c = texture(InSampler, texCoord).rgb;
    float here = body(texCoord);
    float around = 0.0, near = 0.0, least = here;
    for (int i = 0; i < 12; i++) {
        float a = 6.2831853 * float(i) / 12.0;
        vec2 d = vec2(cos(a), sin(a)) * px;
        float n = body(texCoord + d * 2.0);
        least = min(least, n);
        near = max(near, n);
        around += body(texCoord + d * 5.0) + body(texCoord + d * 10.0) * 0.6;
    }
    around /= 19.2;
    // The inside almost as dark as the rest, the rim cold and thin, a breath of it beyond.
    float rim = here > 0.0 ? clamp((here - least) / max(here, 0.01), 0.0, 1.0) * here : near * 0.5;
    vec3 dark = vec3(0.075, 0.085, 0.16) * here + vec3(0.42, 0.5, 0.85) * rim * 0.8 + vec3(0.16, 0.18, 0.4) * around * (here > 0.0 ? 0.25 : 0.7);

    bool mark = marked(c);
    if (mark && c.g >= 0.265) {
        float l = clamp((c.g - 0.283) / 0.22, 0.0, 1.0);
        dark += vec3(0.72, 0.85, 1.0) * l;
    } else if (!mark && min(c.r, c.b) - c.g > 0.2 && abs(c.r - c.b) < 0.15) {
        // The circle's own light with something thin drawn over it: no longer the exact mark, still not to be seen as magenta.
        dark += vec3(0.72, 0.85, 1.0) * min(c.r, c.b) * 0.35;
    } else if (!mark) {
        float v = max(c.r, max(c.g, c.b)), s = (v - min(c.r, min(c.g, c.b))) / max(v, 0.001);
        dark += c * 0.6 * smoothstep(0.9, 1.0, v) * smoothstep(0.6, 0.8, s);
        // Reversed depth: only her own hands are drawn this close.
        float z = 0.05 / max(1e-6, texture(DepthSampler, texCoord).r);
        if (Params.y > 0.5 && z < 1.3) dark = c * 0.3;
    }
    vec3 lit = mark ? dark + vec3(0.04) : c;
    fragColor = vec4(mix(lit, dark, Params.x), 1.0);
}
