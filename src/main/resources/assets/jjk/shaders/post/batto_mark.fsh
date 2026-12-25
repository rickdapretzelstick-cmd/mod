#version 330
#extension GL_ARB_separate_shader_objects : require

// Batto Circle's darkness, first half (client/render/BattoDark): whatever moves is painted into the picture in a colour
// nothing in the world has (red and blue full, green up to a quarter for how much it moves), for batto_dark to find.

uniform sampler2D InSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 MaskSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 m = texture(MaskSampler, texCoord);
    vec3 c = texture(InSampler, texCoord).rgb;
    fragColor = m.a > 0.4 ? vec4(1.0, m.r / max(m.a, 0.01) * 0.25, 1.0, 1.0) : vec4(c, 1.0);
}
