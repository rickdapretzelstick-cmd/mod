#version 330
#extension GL_ARB_separate_shader_objects : require

// The moment before a first death: colour and light drained out of everything but what is near, as if the two of them were
// the only things left (client/firstdeath/FirstDeathClient).

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};

layout(std140) uniform StillConfig {
    // x: how far gone it is, y: how far out (blocks) things are still themselves, z: over how many blocks they go
    vec4 Params;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    // Reversed depth: near is large, the sky 0.
    float z = 0.05 / max(1e-6, texture(DepthSampler, texCoord).r);
    float far = smoothstep(Params.y, Params.y + Params.z, z);
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    // Bright, strongly coloured light (a move's own) keeps some of itself.
    float hi = max(c.r, max(c.g, c.b)), own = smoothstep(0.75, 1.0, hi) * smoothstep(0.35, 0.7, (hi - min(c.r, min(c.g, c.b))) / max(hi, 0.001));
    vec3 grey = vec3(l) * vec3(0.92, 0.96, 1.08);
    vec3 near = mix(c, grey, 0.28) * 1.02;
    vec3 gone = grey * grey * 0.16 + grey * 0.035;
    gone = mix(gone, c * 0.85, own * 0.8);
    vec2 p = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    vec3 r = mix(near, gone, far) * (1.0 - 0.45 * smoothstep(0.35, 1.0, length(p)));
    fragColor = vec4(mix(c, r, Params.x), 1.0);
}
