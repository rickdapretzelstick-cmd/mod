#version 330
#extension GL_ARB_separate_shader_objects : require

// The motion-blur screen streak (client/render/MotionBlur): a short directional blur on your own fast move.
// Zoom (mode 0) smears along the ray from the centre, like rushing forward; horizontal (1) and vertical (2) smear
// along that screen axis. Strength is zero at the centre and grows toward the edges, so whatever you are aiming at
// stays sharp.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform StreakConfig {
    // x: mode (0 zoom, 1 horizontal, 2 vertical), y: strength (share of the screen at the edge),
    // z: inner radius kept sharp, w: unused
    vec4 Params;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0));
    float edge = smoothstep(Params.z, 0.75, r);
    vec2 dir;
    if (Params.x < 0.5) dir = c;
    else if (Params.x < 1.5) dir = vec2(sign(c.x + 1e-5) * 0.5, 0.0);
    else dir = vec2(0.0, sign(c.y + 1e-5) * 0.5);
    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 8; i++) {
        float k = float(i) / 7.0;
        vec2 uv = clamp(texCoord - dir * Params.y * k * edge, vec2(0.001), vec2(0.999));
        float w = 1.0 - 0.75 * k;
        acc += texture(InSampler, uv).rgb * w;
        wsum += w;
    }
    fragColor = vec4(acc / wsum, 1.0);
}
