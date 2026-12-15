#version 150

uniform vec2 OutSize;
uniform vec2 InSize;
// The look of time slowing: colour drained toward grey, a heavy vignette, and the edges of the frame split slightly
// into red and blue as if smeared.

uniform sampler2D DiffuseSampler;



uniform vec4 Params;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0));
    vec2 split = c * Params.z / InSize;
    vec3 col;
    col.r = texture(DiffuseSampler, texCoord + split).r;
    col.g = texture(DiffuseSampler, texCoord).g;
    col.b = texture(DiffuseSampler, texCoord - split).b;
    float l = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(col, vec3(l), Params.x);
    col = mix(col, col * vec3(0.82, 0.92, 1.12), Params.w);
    col *= 1.0 - smoothstep(0.35, 0.95, r) * Params.y;
    fragColor = vec4(col, 1.0);
}
