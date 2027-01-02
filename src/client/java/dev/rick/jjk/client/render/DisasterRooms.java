package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.disaster.DisasterDomain;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;

/** The insides of the three disasters' domains, in cubes: a volcano, a wood in blossom, a beach. As in the others, all of it keeps to the edge and the sky. */
final class DisasterRooms {
    private DisasterRooms() {}

    private static boolean mine(ClientState.Domain d, float x, float y, float z) {
        return !DomainSpace.split(d) || DomainSpace.onSide(d, d.center.add(x, y, z));
    }

    /** The pose at the domain's centre; {@code since}: how long it has been shut (ticks). */
    static void render(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, DisasterDomain of, float r, float time, float since) {
        Cubes.draw(c, ps, pen -> {
            Cubes.Pen here = (x, y, z, h, rgb) -> {
                if (mine(d, x, y, z)) pen.cube(x, y, z, h, rgb);
            };
            switch (of.element()) {
                case FIRE -> coffin(here, r, time, d.id * 17);
                case WOOD -> grove(here, r, time, d.id * 17, since);
                case WATER -> shore(here, r, time, d.id * 17);
            }
        });
    }

    /** How far out a wall is, at that height. */
    private static float wall(float r, float y) {
        return Mth.sqrt(Math.max(1, r * r * 0.88f - y * y));
    }

    private static void coffin(Cubes.Pen pen, float r, float time, int seed) {
        // Lava down the walls, each fall in its own bed.
        for (int i = 0; i < 9; i++) {
            float a = Mth.TWO_PI * (i + 0.5f * Cubes.hash(i, seed)) / 9, wide = 0.5f + 1.3f * Cubes.hash(i, seed + 1), top = r * (0.45f + 0.35f * Cubes.hash(i, seed + 2));
            int rows = Math.round(top / 0.55f), across = Math.max(1, Math.round(wide / 0.5f));
            for (int y = 0; y < rows; y++) {
                float h = y * 0.55f, out = wall(r, h), bend = Mth.sin(y * 0.45f + i) * 0.45f;
                for (int x = -across; x <= across; x++) {
                    boolean side = Math.abs(x) == across;
                    float an = a + (x * 0.5f + bend) / out, v = Cubes.hash(x * 7 + i * 131 + Mth.floor(y + time * 0.22f), seed + 3);
                    pen.cube(Mth.cos(an) * (out - (side ? 0.25f : 0)), h - 0.3f, Mth.sin(an) * (out - (side ? 0.25f : 0)), side ? 0.34f : 0.28f, side ? v < 0.5f ? 0x24151A : 0x3A2420 : v < 0.16f ? 0xFFF3B8 : v < 0.45f ? 0xFFB03A : v < 0.8f ? 0xFF7A1E : 0xC8300A);
                }
            }
        }
        // And what it all runs into, round the edge; it heaves.
        for (int ring = 0; ring < 3; ring++) {
            float out = wall(r, 0) - 0.4f - ring * 0.62f;
            int n = Math.round(Mth.TWO_PI * out / 0.62f);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * i / n, v = Cubes.hash(i + ring * 400 + (int) (time * 0.05f) * 3, seed + 4), up = Mth.sin(time * 0.05f + i * 0.7f + ring) * 0.07f;
                pen.cube(Mth.cos(an) * out, -0.42f + up + (ring == 2 ? 0.1f : 0), Mth.sin(an) * out, 0.31f, ring == 2 ? v < 0.3f ? 0x6A1F12 : 0x2C1A1A : v < 0.2f ? 0xFFF3B8 : v < 0.6f ? 0xFF9A2E : 0xE0480E);
            }
        }
        // Teeth, from above; and up there, where it opens, the glow of it.
        for (int i = 0; i < 26; i++) {
            float a = Cubes.hash(i, seed + 5) * Mth.TWO_PI, out = r * (0.25f + 0.5f * Cubes.hash(i, seed + 6)), top = Mth.sqrt(Math.max(1, r * r * 0.9f - out * out)), len = 1.5f + 3 * Cubes.hash(i, seed + 7);
            int n = Math.round(len / 0.45f);
            for (int k = 0; k < n; k++) pen.cube(Mth.cos(a) * out, top - k * 0.45f, Mth.sin(a) * out, 0.42f * (1 - k / (float) n) + 0.06f, k == n - 1 ? 0xFF8A1E : Cubes.hash(i * 9 + k, seed) < 0.5f ? 0x2C1A1A : 0x1B1012);
        }
        for (int i = 0; i < 90; i++) {
            float q = Mth.sqrt(Cubes.hash(i, seed + 8)), a = Cubes.hash(i, seed + 9) * Mth.TWO_PI + time * 0.002f, out = q * r * 0.2f;
            pen.cube(Mth.cos(a) * out, Mth.sqrt(r * r * 0.9f - out * out), Mth.sin(a) * out, 0.32f, q < 0.45f ? 0xFFF3B8 : q < 0.75f ? 0xFFB03A : 0xE0480E);
        }
        // Ribs of it, up every wall and nearly together over your head: it is shut in there like a coffin, and it breathes.
        float breath = 0.5f + 0.5f * Mth.sin(time * 0.06f);
        for (int i = 0; i < 10; i++) {
            float a = Mth.TWO_PI * (i + 0.25f) / 10;
            for (int k = 0; k < 44; k++) {
                float q = k / 43f * 1.32f, out = r * 0.90f * Mth.cos(q), y = r * 0.90f * Mth.sin(q), v = Cubes.hash(i * 60 + k, seed + 30), w = Mth.sin(k * 0.5f + i) * 0.03f, h = 0.62f - 0.30f * k / 43f;
                for (int m = -1; m <= 1; m += 2) pen.cube(Mth.cos(a + w + m * 0.022f) * out, y - 0.3f, Mth.sin(a + w + m * 0.022f) * out, h, v < 0.5f ? 0x24151A : 0x33201F);
                // (The seam between, where it isn't shut quite.)
                if (k % 2 == 0) pen.cube(Mth.cos(a + w) * (out - h * 0.9f), y - 0.3f, Mth.sin(a + w) * (out - h * 0.9f), 0.13f + 0.07f * breath, v < 0.3f + 0.4f * breath ? 0xFFB03A : 0xE0480E);
            }
        }
        // Here and there by the wall it goes off, as high as a house.
        for (int i = 0; i < 4; i++) {
            float turn = time / 74 + i * 0.25f, q = turn % 1;
            int go = (int) turn;
            float a = Cubes.hash(go * 7 + i, seed + 31) * Mth.TWO_PI, out = r * 0.80f, x = Mth.cos(a) * out, z = Mth.sin(a) * out;
            if (q < 0.25f) {
                for (int k = 0; k < 10; k++) pen.cube(x + Mth.cos(k * 2.4f) * 0.8f * q * 4, -0.35f + 0.25f * Mth.sin(time * 0.5f + k), z + Mth.sin(k * 2.4f) * 0.8f * q * 4, 0.16f + 0.5f * q, k % 2 == 0 ? 0xFFF3B8 : 0xFF9A2E);
                continue;
            }
            float up = Mth.sin(Mth.PI * (q - 0.25f) / 0.75f), tall = r * 0.55f * Mth.sqrt(up);
            for (int k = 0; k < 90; k++) {
                float v = Cubes.hash(k, seed + 32 + i), age = (v * 7 + time * 0.045f) % 1, h = age * tall, an = k * 2.4f, wide = (0.35f + 1.1f * age * age) * Mth.sqrt(v);
                pen.cube(x + Mth.cos(an) * wide, h - 0.3f, z + Mth.sin(an) * wide, (0.34f - 0.18f * age) * (0.5f + 0.5f * up), age < 0.3f ? 0xFFF3B8 : age < 0.6f ? 0xFFB03A : age < 0.85f ? 0xFF7A1E : 0xC8300A);
            }
        }
        motes(pen, r, time, seed, 150, 0.085f, 0.045f, 0xFFD060, 0xFF6A1E);
    }

    private static void grove(Cubes.Pen pen, float r, float time, int seed, float since) {
        // Trees at the edge, each of them coming up as it shuts.
        for (int i = 0; i < 11; i++) {
            float up = Mth.clamp((since - i * 2) / 16, 0, 1);
            if (up <= 0) continue;
            up = 1 - (1 - up) * (1 - up);
            float a = Mth.TWO_PI * (i + 0.6f * Cubes.hash(i, seed)) / 11, out = r * (0.74f + 0.09f * Cubes.hash(i, seed + 1)), x = Mth.cos(a) * out, z = Mth.sin(a) * out, tall = (4.5f + 3.2f * Cubes.hash(i, seed + 2)) * up;
            int rows = Math.round(tall / 0.42f);
            for (int y = 0; y < rows; y++) {
                float k = y / (float) rows, w = Mth.sin(y * 0.3f + i) * 0.3f * k;
                for (int s = 0; s < 2; s++) pen.cube(x + w + (s - 0.5f) * 0.38f * (1 - 0.5f * k), y * 0.42f - 0.3f, z + w * 0.5f + (s - 0.5f) * 0.2f, 0.33f - 0.15f * k, Cubes.hash(i * 50 + y + s, seed) < 0.5f ? 0x8A6A4A : 0x6A4A30);
            }
            boolean pink = i % 3 != 0;
            for (int k = 0; k < 64; k++) {
                float y = 1 - 2 * (k + 0.5f) / 64, q = Mth.sqrt(1 - y * y), an = k * 2.39996f, big = (1.7f + 0.9f * Cubes.hash(i, seed + 3)) * up, v = Cubes.hash(i * 70 + k, seed + 4), sway = Mth.sin(time * 0.03f + i + y) * 0.07f;
                pen.cube(x + Mth.cos(an) * q * big * (0.85f + 0.3f * v) + sway, tall + y * big * 0.72f, z + Mth.sin(an) * q * big * (0.85f + 0.3f * v), 0.42f * up, pink ? v < 0.3f ? 0xFFE0EC : v < 0.7f ? 0xFFB9D4 : 0xF08FB8 : v < 0.3f ? 0xFFF6C8 : v < 0.7f ? 0xFFE27A : 0xB8DC7A);
            }
        }
        // Flowers, thicker and thicker toward the edge.
        for (int i = 0; i < 230; i++) {
            float out = r * (0.42f + 0.5f * Mth.sqrt(Cubes.hash(i, seed + 5))), a = Cubes.hash(i, seed + 6) * Mth.TWO_PI, h = (0.25f + 0.4f * Cubes.hash(i, seed + 7)) * Mth.clamp((since - 4) / 20, 0, 1), x = Mth.cos(a) * out + Mth.sin(time * 0.05f + i) * 0.04f, z = Mth.sin(a) * out;
            int rgb = new int[] {0xFFFFFF, 0xFFB9D4, 0xFFE27A, 0xC7A6FF}[i % 4];
            pen.cube(x, h * 0.4f - 0.5f, z, 0.035f, 0x5E9A3E);
            pen.cube(x, h - 0.5f, z, 0.13f, rgb);
            pen.cube(x, h - 0.42f, z, 0.07f, 0xFFD75E);
        }
        // The oldest of them: half the place is under it. Its roots are in the walls, and it is in flower to the last twig.
        float grown = Mth.clamp((since - 6) / 26, 0, 1);
        grown = 1 - (1 - grown) * (1 - grown) * (1 - grown);
        if (grown > 0) {
            float ta = 0.9f, tx = Mth.cos(ta) * r * 0.72f, tz = Mth.sin(ta) * r * 0.72f, tall = r * 0.45f * grown;
            int rows = Math.round(tall / 0.5f);
            for (int y = 0; y < rows; y++) {
                float k = y * 0.5f / (r * 0.45f), wide = 1.55f - 0.75f * k + 1.5f * Math.max(0, 0.14f - k) * 5;
                int n = Math.round(wide * 8);
                for (int i = 0; i < n; i++) {
                    float an = Mth.TWO_PI * i / n + y * 0.07f, ridge = 1 + 0.16f * Mth.sin(an * 5 + y * 0.25f), v = Cubes.hash(y * 40 + i, seed + 30);
                    pen.cube(tx + Mth.cos(an) * wide * ridge, y * 0.5f - 0.3f, tz + Mth.sin(an) * wide * ridge, 0.34f, v < 0.12f ? 0x86B84E : v < 0.5f ? 0x7A5A3C : v < 0.8f ? 0x62442C : 0x94744E);
                }
            }
            for (int b = 0; b < 9; b++) {
                // Its boughs go out under the whole of the sky; and off them hang strings of flowers, moving a little.
                float an = ta + Mth.PI + (b - 4) * 0.27f, len = r * (0.62f + 0.35f * Cubes.hash(b, seed + 31)) * grown;
                int n = Math.round(len / 0.5f);
                for (int i = 0; i < n; i++) {
                    float k = i / (float) n, l = i * 0.5f, x = tx + Mth.cos(an + 0.25f * k * Mth.sin(b)) * l, z = tz + Mth.sin(an + 0.25f * k * Mth.sin(b)) * l, y = tall - 0.5f + r * 0.22f * Mth.sin(k * 1.9f) + 0.3f * Mth.sin(i * 0.5f + b);
                    if (x * x + y * y + z * z > r * r * 0.84f) continue;
                    pen.cube(x, y, z, 0.46f - 0.32f * k, i % 3 == 0 ? 0x62442C : 0x7A5A3C);
                    for (int c = 0; c < 3; c++) {
                        float v = Cubes.hash(b * 90 + i * 3 + c, seed + 32);
                        pen.cube(x + (v - 0.5f) * 1.6f, y + 0.35f + 0.5f * Cubes.hash(i + c, b), z + (Cubes.hash(i * 5 + c, b + 7) - 0.5f) * 1.6f, 0.26f + 0.14f * v, v < 0.35f ? 0xFFE0EC : v < 0.75f ? 0xFFB9D4 : 0xFFFFFF);
                    }
                    if (i % 4 == 2) {
                        int drop = 3 + (int) (7 * Cubes.hash(b * 20 + i, seed + 33));
                        for (int j = 1; j <= drop; j++) pen.cube(x + Mth.sin(time * 0.03f + b + i + j * 0.3f) * 0.05f * j, y - j * 0.36f, z + Mth.cos(time * 0.026f + i + j * 0.3f) * 0.04f * j, 0.15f - 0.008f * j, j % 3 == 0 ? 0xC7A6FF : j % 2 == 0 ? 0xFFB9D4 : 0xFFFFFF);
                    }
                }
            }
        }
        // The light it is called after, coming down through all that in shafts.
        for (int i = 0; i < 9; i++) {
            float a = Cubes.hash(i, seed + 34) * Mth.TWO_PI + time * 0.0012f, out = r * (0.45f + 0.35f * Cubes.hash(i, seed + 35)), top = Mth.sqrt(r * r * 0.84f - out * out);
            for (int k = 0; k < 26; k++) {
                float y = (k / 26f + time * 0.004f * (1 + i % 3)) % 1;
                pen.cube(Mth.cos(a) * out - y * 1.6f, y * top, Mth.sin(a) * out - y * 1.6f, 0.05f + 0.05f * Mth.sin(time * 0.05f + k + i), 0xFFF6CC);
            }
        }
        sun(pen, r, time, 0xFFFFFF, 0xFFF3B8, 0xFFE27A);
        motes(pen, r, time, seed, 150, 0.075f, 0.018f, 0xFFFFFF, 0xFFE9A0);
    }

    private static void shore(Cubes.Pen pen, float r, float time, int seed) {
        // The sea is on one side: it comes up the sand, and goes again.
        float tide = Mth.sin(time * 0.035f);
        for (int row = 0; row < 13; row++) {
            float x = r * 0.50f + row * 0.72f - tide * 0.9f * Math.max(0, 1 - row / 5f), half = Mth.sqrt(Math.max(0, r * r * 0.9f - x * x));
            int n = (int) (half / 0.72f);
            for (int i = -n; i <= n; i++) {
                float z = i * 0.72f, swell = Mth.sin(row * 0.9f - time * 0.07f + Mth.sin(i * 0.3f) * 0.8f), v = Cubes.hash(row * 90 + i + (int) (time * 0.08f) * 5, seed);
                float in = row == 0 ? Mth.sin(i * 0.7f) * 0.25f : 0;
                pen.cube(x + in, -0.60f + 0.022f * row + 0.16f * Math.max(0, swell) * Math.min(1, row / 3f), z, 0.37f, row == 0 || swell > 0.86f ? v < 0.75f ? 0xFFFFFF : 0xC4F0FF : row < 3 ? 0x9AE4F4 : row < 7 ? v < 0.5f ? 0x5AC4E8 : 0x4AB4E0 : v < 0.5f ? 0x3A92D8 : 0x2E84CC);
            }
        }
        // Palms, on the other.
        for (int i = 0; i < 6; i++) {
            float a = Mth.PI * (0.62f + 0.76f * (i + 0.5f * Cubes.hash(i, seed + 1)) / 6), out = r * 0.80f, x = Mth.cos(a) * out, z = Mth.sin(a) * out, tall = 5 + 2.5f * Cubes.hash(i, seed + 2), lean = 0.6f + Cubes.hash(i, seed + 3);
            int rows = Math.round(tall / 0.36f);
            float tx = x, ty = 0, tz = z;
            for (int y = 0; y <= rows; y++) {
                float k = y / (float) rows;
                tx = x - Mth.cos(a) * lean * k * k * 1.6f;
                tz = z - Mth.sin(a) * lean * k * k * 1.6f;
                ty = y * 0.36f - 0.4f;
                pen.cube(tx, ty, tz, 0.24f - 0.07f * k, y % 3 == 0 ? 0x9A7A52 : 0xB8976A);
            }
            for (int f = 0; f < 8; f++) {
                float fa = Mth.TWO_PI * f / 8 + i, sway = Mth.sin(time * 0.045f + f + i) * 0.14f;
                for (int k = 1; k < 9; k++) {
                    float l = k * 0.33f;
                    pen.cube(tx + Mth.cos(fa) * l, ty + 0.35f + l * 0.35f - l * l * (0.155f + sway * 0.1f), tz + Mth.sin(fa) * l, 0.21f - 0.014f * k, k % 2 == 0 ? 0x4E9A3A : 0x69B84C);
                }
            }
            for (int k = 0; k < 3; k++) pen.cube(tx + Mth.cos(k * 2.1f) * 0.25f, ty - 0.1f, tz + Mth.sin(k * 2.1f) * 0.25f, 0.15f, 0x6A4326);
        }
        // Clouds, in no hurry at all.
        for (int i = 0; i < 7; i++) {
            float a = Cubes.hash(i, seed + 4) * Mth.TWO_PI + time * 0.0006f, y = r * (0.42f + 0.3f * Cubes.hash(i, seed + 5)), out = wall(r, y) - 0.8f;
            for (int k = 0; k < 15; k++) {
                float off = (Cubes.hash(i * 20 + k, seed + 6) - 0.5f) * 4.6f, an = a + off / out;
                pen.cube(Mth.cos(an) * out, y + (Cubes.hash(i * 20 + k, seed + 7) - 0.3f) * 0.9f * (1 - Math.abs(off) / 2.6f), Mth.sin(an) * out, 0.40f + 0.25f * Cubes.hash(k, i), Cubes.hash(k, i + 9) < 0.3f ? 0xE6F4FC : 0xFFFFFF);
            }
        }
        // Gulls.
        for (int i = 0; i < 4; i++) {
            float a = time * 0.010f * (i % 2 == 0 ? 1 : -1) + i * 1.9f, y = r * (0.4f + 0.05f * i), out = r * 0.52f, flap = Mth.sin(time * 0.35f + i * 2) * 0.16f, x = Mth.cos(a) * out, z = Mth.sin(a) * out;
            pen.cube(x, y, z, 0.09f, 0xFFFFFF);
            for (int w = -1; w <= 1; w += 2) for (int k = 1; k < 4; k++) pen.cube(x + Mth.cos(a) * w * k * 0.14f, y + flap * k * 0.7f, z + Mth.sin(a) * w * k * 0.14f, 0.075f - 0.01f * k, k == 3 ? 0x50585E : 0xFFFFFF);
        }
        // (It is fine weather, and out there is a wave as high as a church. It is always about to get here.)
        for (int w = 0; w < 2; w++) {
            float q = (time / 190 + w * 0.5f) % 1, x = r * (0.93f - 0.26f * q), high = r * 0.36f * Mth.sin(Mth.PI * Math.min(1, q * 1.15f)), half = Mth.sqrt(Math.max(0, r * r * 0.84f - x * x));
            int n = (int) (half / 0.66f);
            if (high < 0.6f) continue;
            for (int i = -n; i <= n; i++) {
                float z = i * 0.66f, tall = high * (0.72f + 0.28f * Mth.cos(z / half * 1.4f) + 0.07f * Mth.sin(i * 0.5f + time * 0.05f));
                int rows = Math.round(tall / 0.62f);
                for (int j = 0; j <= rows; j++) {
                    float k = j / (float) Math.max(1, rows), v = Cubes.hash(i * 31 + Mth.floor(j - time * 0.18f), seed + 30), fore = 1.5f * Mth.sin(k * 2.4f) - 3.2f * k * k * k * q;
                    if ((x + fore) * (x + fore) + tall * tall * k * k + z * z > r * r * 0.9f) continue;
                    pen.cube(x + fore, j * 0.62f - 0.4f, z, 0.35f, k > 0.88f ? v < 0.7f ? 0xFFFFFF : 0xD6F6FF : Math.floorMod(i * 5 + Mth.floor(j * 0.5f - time * 0.1f), 11) == 0 ? 0x9AE4F4 : k > 0.6f ? 0x5AC4E8 : k > 0.25f ? 0x3A92D8 : 0x2468B4);
                }
            }
        }
        // And who it belongs to: round the sky, a river of them.
        for (int i = 0; i < 260; i++) {
            float v = Cubes.hash(i, seed + 31), lane = i % 3, an = i * 0.0725f + v * 0.3f + time * (0.006f + 0.001f * lane) * (lane == 1 ? -1 : 1), y = r * (0.46f + 0.11f * lane) + 0.9f * Mth.sin(an * 3 + lane + time * 0.01f) + (v - 0.5f) * 1.3f, out = wall(r, y) - 1.8f - 1.6f * v, turn = lane == 1 ? -1 : 1, x = Mth.cos(an) * out, z = Mth.sin(an) * out, dx = -Mth.sin(an) * turn, dz = Mth.cos(an) * turn;
            boolean big = i % 26 == 0;
            float h = big ? 0.42f : 0.10f + 0.08f * v, wag = Mth.sin(time * (big ? 0.12f : 0.4f) + i) * h * 0.5f;
            int back = big ? 0x2A5478 : i % 3 == 0 ? 0xE86A4A : i % 3 == 1 ? 0x3A78B0 : 0xF0C050;
            pen.cube(x, y, z, h, back);
            pen.cube(x + dx * h * 1.4f, y - h * 0.15f, z + dz * h * 1.4f, h * 0.78f, big ? 0x1E4262 : 0xF4FAFC);
            pen.cube(x - dx * h * 1.5f + dz * wag, y, z - dz * h * 1.5f - dx * wag, h * 0.66f, back);
            pen.cube(x - dx * h * 2.6f + dz * wag * 2, y + h * 0.2f, z - dz * h * 2.6f - dx * wag * 2, h * 0.45f, big ? 0x3A6A90 : 0xFFFFFF);
            if (big) {
                pen.cube(x, y + h * 1.3f, z, h * 0.4f, 0x1E4262);
                pen.cube(x - dx * h * 3.4f + dz * wag * 3, y + h * 0.5f, z - dz * h * 3.4f - dx * wag * 3, h * 0.35f, 0x2A5478);
            }
        }
        sun(pen, r, time, 0xFFFFFF, 0xFFFBE0, 0xFFE9A0);
    }

    private static void sun(Cubes.Pen pen, float r, float time, int core, int near, int rays) {
        float x = -r * 0.25f, y = r * 0.84f, z = -r * 0.25f;
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
            float q = Mth.sqrt(i * i + j * j);
            if (q < 3.5f) pen.cube(x + i * 0.62f, y, z + j * 0.62f, 0.32f, q < 2.2f ? core : near);
        }
        for (int i = 0; i < 12; i++) for (int k = 0; k < 4; k++) {
            float a = Mth.TWO_PI * i / 12 + time * 0.002f, l = 2.8f + k * 0.75f + 0.25f * Mth.sin(time * 0.06f + i);
            pen.cube(x + Mth.cos(a) * l, y - 0.1f * k, z + Mth.sin(a) * l, 0.22f - 0.045f * k, rays);
        }
    }

    /** What is in the air. */
    private static void motes(Cubes.Pen pen, float r, float time, int seed, int n, float size, float fast, int a, int b) {
        for (int i = 0; i < n; i++) {
            float q = (time * fast * (0.6f + 0.8f * Cubes.hash(i, seed + 20)) / 8 + Cubes.hash(i, seed + 21)) % 1, an = Cubes.hash(i, seed + 22) * Mth.TWO_PI + q * 1.5f, out = r * (0.3f + 0.58f * Cubes.hash(i, seed + 23)), y = q * r * 0.8f;
            if (out * out + y * y > r * r * 0.85f) continue;
            pen.cube(Mth.cos(an) * out, y, Mth.sin(an) * out, size * Mth.sin(Mth.PI * q) * (0.5f + 0.7f * Cubes.hash(i, seed + 24)), Voxels.mix(a, b, Cubes.hash(i, seed + 25)));
        }
    }
}
