#version 150

uniform vec2 OutSize;
uniform vec2 InSize;
// A negative impact frame: the picture inverted and crushed to hard contrast, with a colour cast.

uniform sampler2D DiffuseSampler;



uniform vec4 Cast;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec3 c = 1.0 - texture(DiffuseSampler, texCoord).rgb;
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 hard = clamp((vec3(l) - 0.5) * Cast.a + 0.5, 0.0, 1.0);
    fragColor = vec4(mix(hard, hard * Cast.rgb, 0.65), 1.0);
}
