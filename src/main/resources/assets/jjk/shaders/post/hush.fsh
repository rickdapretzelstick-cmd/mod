#version 330
#extension GL_ARB_separate_shader_objects : require

// The Hush (docs/THE_HUSH.md, client/hush/HushLook): the colour gone out of everything but the players and what one came
// to find, one pale ring low over the horizon, and black water that shows the world back, perfectly still.

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
    vec2 MaskSize;
};

layout(std140) uniform HushLens {
    // Which way the camera looks; its right and its up, as long as half the picture is wide and high one block out.
    vec4 Forward;
    vec4 Right;
    vec4 Up;
    // xyz: which way the ring hangs, w: how much of the colour is let back in
    vec4 Ring;
    // rgb: the sky, w: 0 with the camera under water
    vec4 Charcoal;
    // x, y: where the fog begins and closes, z: the camera's far plane
    vec4 Air;
    // The lights over the nearest standing gates, from the camera; w: 0 for none
    vec4 Lamps[4];
    // rgb: the top of a story's own sky, w: how much of that there is in place of the Hush's
    vec4 High;
    // The light over the place one is going to, from the camera, w: how much of it; its colour; and the small ones along the way there, w: how bright
    vec4 Goal;
    vec4 Tint;
    vec4 Wisps[11];
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Reversed depth (0 is the sky): blocks out along the camera's axis.
float out_at(vec2 uv) {
    float d = texture(DepthSampler, uv).r;
    return d <= 1e-6 ? 1e6 : 1.0 / (d / 0.05 + 1.0 / Air.z);
}

vec3 grade(vec3 c, float kept) {
    float l = dot(c, vec3(0.30, 0.59, 0.11));
    vec3 grey = vec3(l) * vec3(0.95, 0.99, 1.06);
    return mix(grey, c, max(kept, Ring.w));
}

// The cursed energy of what lies on the pedestals (RestLook.energy, in the order of rest/Rest.java).
const vec3 ENERGY[6] = vec3[6](vec3(0.941, 0.110, 0.188), vec3(0.227, 0.612, 1.0), vec3(1.0, 0.361, 0.745), vec3(0.208, 0.941, 0.533), vec3(0.361, 0.847, 1.0), vec3(0.435, 0.714, 1.0));

// A body that keeps its colour is marked with how far off it is: none of it shows on a wall it is behind.
vec3 graded(vec2 uv, vec3 c, float far) {
    vec4 m = texture(MaskSampler, uv);
    if (m.a < 0.5) return grade(c, 0.0);
    float off = m.r * 255.0 / 4.0;
    int which = int(m.b * 255.0 + 0.5);
    if (which < 1 || which > 6) return grade(c, 1.0 - smoothstep(1.3, 1.9, abs(far - off)));
    // One sees through energy: as much of its colour is kept as there is of it in what one sees, and nothing of what is behind it.
    vec3 e = ENERGY[which - 1], own = e - vec3(dot(e, vec3(0.30, 0.59, 0.11))), is = c - vec3(dot(c, vec3(0.30, 0.59, 0.11)));
    float much = clamp(dot(is, own) / dot(own, own), 0.0, 1.0) * smoothstep(1.6, 0.6, off - far);
    return mix(grade(c, 0.0) + own * much, c, Ring.w);
}

// (So slow a fade would show its steps.)
float grain() {
    return (fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
}

vec3 sky(vec3 dir) {
    vec3 open = mix(Charcoal.rgb, High.rgb, smoothstep(0.02, 0.62, dir.y));
    if (High.w > 0.995) return open;
    float a = degrees(acos(clamp(dot(dir, Ring.xyz), -1.0, 1.0)));
    float line = smoothstep(0.42, 0.10, abs(a - 5.4));
    // Not quite whole: one side of it is nearly gone.
    vec3 side = normalize(cross(Ring.xyz, vec3(0.0, 1.0, 0.0)));
    float round = dot(normalize(dir - Ring.xyz * dot(dir, Ring.xyz) + vec3(1e-5)), normalize(side + vec3(0.0, 0.55, 0.0)));
    float glow = exp(-abs(a - 5.4) * 0.85) * 0.055 + exp(-a * 0.10) * 0.03;
    return open + vec3(0.80, 0.85, 0.92) * (line * (0.42 + 0.34 * round) + glow) * (1.0 - High.w);
}

// A thread of light standing over each gate, seen through any fog but not through a hill: how one finds the way home. It keeps
// its colour.
vec3 lamps(vec3 dir, float far) {
    vec3 sum = vec3(0.0);
    float flatness = length(dir.xz);
    if (flatness < 0.02) return sum;
    for (int i = 0; i < 4; i++) {
        if (Lamps[i].w < 0.5) continue;
        float d = length(Lamps[i].xz), t = d / flatness;
        if (d < 1.0 || t > far + 1.0 || dot(dir.xz, Lamps[i].xz) <= 0.0) continue;
        float side = abs(dir.x * Lamps[i].z - dir.z * Lamps[i].x) / flatness;
        float up = dir.y * t - Lamps[i].y;
        // Never thinner than a hair of the picture, however far.
        float thin = max(0.10, d * 0.0016), soft = max(0.9, d * 0.012);
        float rise = smoothstep(-0.2, 1.0, up) * exp(-max(up, 0.0) / 46.0);
        float core = exp(-(side * side) / (thin * thin)), halo = exp(-(side * side) / (soft * soft));
        float near = smoothstep(4.0, 22.0, d), away = 1.0 - smoothstep(260.0, 420.0, d);
        sum += vec3(1.0, 0.84, 0.58) * rise * (core * 0.42 + halo * 0.10) * mix(0.35, 1.0, near) * mix(0.35, 1.0, away);
        float ball = exp(-(side * side + up * up) / max(1.2, d * d * 0.00006));
        sum += vec3(1.0, 0.86, 0.62) * ball * 0.35 * away;
    }
    return sum * (1.0 - High.w);
}

// Where one is going: a taller, broader light in its own colour. A hill in front only dims it, so one always knows where it is.
vec3 way(vec3 dir, float far) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 11; i++) {
        if (Wisps[i].w <= 0.0) continue;
        float t = dot(dir, Wisps[i].xyz);
        if (t < 0.3) continue;
        // (Behind something they are only a glimmer, but one sees which way they went.)
        float hid = t > far + 0.6 ? 0.28 : 1.0, off = length(Wisps[i].xyz - dir * t);
        sum += (Tint.rgb * 0.34 * exp(-off * off / 0.14) + mix(Tint.rgb, vec3(1.0), 0.35) * exp(-off * off / 0.014)) * Wisps[i].w * hid;
    }
    float flatness = length(dir.xz), d = length(Goal.xz);
    if (Goal.w > 0.0 && flatness > 0.02 && dot(dir.xz, Goal.xz) > 0.0) {
        float t = d / flatness, side = abs(dir.x * Goal.z - dir.z * Goal.x) / flatness, up = dir.y * t - Goal.y;
        float thin = max(0.7, d * 0.006), soft = max(4.0, d * 0.035);
        float rise = smoothstep(-2.0, 4.0, up) * exp(-max(up, 0.0) / max(130.0, d * 0.45));
        float core = exp(-(side * side) / (thin * thin)), halo = exp(-(side * side) / (soft * soft));
        sum += (mix(Tint.rgb, vec3(1.0), 0.4) * core * 0.9 + Tint.rgb * halo * 0.3) * rise * Goal.w * (t > far + 2.0 ? 0.35 : 1.0);
    }
    return sum * (1.0 - High.w) * (1.0 - Ring.w);
}

// What is in the air in front of the sky has no depth of its own (light, smoke): it is whatever isn't the plain colour the
// sky was cleared to. Light goes on over the sky; what darkened that colour darkens the sky as much.
vec3 over_sky(vec3 open, vec3 c) {
    vec3 more = max(c - Charcoal.rgb - 0.008, vec3(0.0)) / (1.0 - Charcoal.rgb);
    float was = max(max(Charcoal.r, Charcoal.g), Charcoal.b), is = max(max(c.r, c.g), c.b);
    float dark = was < 0.03 ? 1.0 : clamp((is + 0.012) / was, 0.0, 1.0);
    open *= dark;
    // (As a share of what was left to white, so that white is white over any sky.)
    return open + (1.0 - open) * min(grade(more, 0.0), 1.0);
}

void main() {
    vec2 ndc = texCoord * 2.0 - 1.0;
    vec3 ray = Forward.xyz + Right.xyz * ndc.x + Up.xyz * ndc.y;
    float z = out_at(texCoord), len = length(ray);
    vec3 dir = ray / len, c = texture(InSampler, texCoord).rgb;
    if (z > 9e5) {
        fragColor = vec4(Charcoal.w > 0.5 ? over_sky(sky(dir), c) + lamps(dir, 1e6) + way(dir, 1e6) + grain() : grade(c, 0.0), 1.0);
        return;
    }
    float far = z * len, fog = clamp((far - Air.x) / (Air.y - Air.x), 0.0, 1.0);
    vec3 r = graded(texCoord, c, far);

    // The water has no light of its own at all: under its fog it is exactly black, and nothing else is.
    vec3 bare = c - Charcoal.rgb * fog;
    if (High.w < 0.5 && Charcoal.w > 0.5 && dir.y < -0.004 && fog < 0.995 && max(abs(bare.r), max(abs(bare.g), abs(bare.b))) < 0.0085) {
        vec3 at = dir * far, up = vec3(dir.x, -dir.y, dir.z);
        vec3 seen = sky(up) + lamps(up, 1e6) + way(up, 1e6);
        float s = 0.25, last = 0.0;
        for (int i = 0; i < 44; i++) {
            vec3 p = at + up * s;
            float pz = dot(p, Forward.xyz);
            if (pz < 0.06) break;
            vec2 q = vec2(dot(p, Right.xyz) / dot(Right.xyz, Right.xyz), dot(p, Up.xyz) / dot(Up.xyz, Up.xyz)) / pz;
            if (abs(q.x) > 1.0 || abs(q.y) > 1.0) break;
            vec2 uv = q * 0.5 + 0.5;
            float there = out_at(uv);
            if (there < pz && pz - there < max(0.8, (s - last) * 1.6)) {
                // Closer in on where it met it.
                float a = last, b = s;
                for (int j = 0; j < 5; j++) {
                    float m = (a + b) * 0.5;
                    vec3 t = at + up * m;
                    float tz = dot(t, Forward.xyz);
                    vec2 v = vec2(dot(t, Right.xyz) / dot(Right.xyz, Right.xyz), dot(t, Up.xyz) / dot(Up.xyz, Up.xyz)) / tz * 0.5 + 0.5;
                    if (out_at(v) < tz) { b = m; uv = v; } else a = m;
                }
                vec3 hit = texture(InSampler, uv).rgb;
                float hz = out_at(uv);
                vec2 e = smoothstep(vec2(1.0), vec2(0.88), abs(uv * 2.0 - 1.0));
                float more = clamp((far + s - Air.x) / (Air.y - Air.x), 0.0, 1.0);
                vec3 there_c = mix(graded(uv, hit, hz * length(Forward.xyz + Right.xyz * (uv.x * 2.0 - 1.0) + Up.xyz * (uv.y * 2.0 - 1.0))), Charcoal.rgb, more * 0.35);
                seen = mix(seen, there_c, e.x * e.y);
                break;
            }
            last = s;
            s *= 1.17;
            s += 0.12;
        }
        float graze = pow(1.0 - clamp(-dir.y, 0.0, 1.0), 3.0);
        r = mix(seen * (0.62 + 0.36 * graze), Charcoal.rgb, fog);
    }
    if (Charcoal.w > 0.5) r += lamps(dir, far) + way(dir, far);
    fragColor = vec4(r + grain(), 1.0);
}
