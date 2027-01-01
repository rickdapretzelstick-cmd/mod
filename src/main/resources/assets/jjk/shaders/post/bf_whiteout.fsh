#version 330
#extension GL_ARB_separate_shader_objects : require

// The Black Flash's contact: an almost blinding white flash, white-hot at the centre of the frame, and gone
// by the edges, the picture only just showing through as faint dark shapes.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform WhiteConfig {
    // x: strength, y: how far the white core reaches
    vec4 Params;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0));
    vec3 col = texture(InSampler, texCoord).rgb;
    float l = dot(col, vec3(0.299, 0.587, 0.114));
    // (White at the blow, and the picture as it was toward the edges: no tint.)
    vec3 hot = vec3(1.0, 0.99, 0.98);
    // the shapes survive as a faint darker print
    vec3 o = hot * (0.86 + 0.14 * l);
    fragColor = vec4(mix(col, o, Params.x * (1.0 - smoothstep(0.1, 0.75 * Params.y, r))), 1.0);
}
