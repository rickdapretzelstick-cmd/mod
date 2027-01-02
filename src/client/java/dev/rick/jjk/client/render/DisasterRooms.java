package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.disaster.Growth;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.disaster.DisasterDomain;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;

/** The insides of the three disasters' domains: a volcano, a wood in blossom, a beach. What stands there is of blocks ({@link Growth#room}); what runs, flies or shines, of cubes. As in the others, all of it keeps to the edge and the sky. */
final class DisasterRooms {
    private DisasterRooms() {}

    private static boolean mine(ClientState.Domain d, float x, float y, float z) {
        return !DomainSpace.split(d) || DomainSpace.onSide(d, d.center.add(x, y, z));
    }

    /** The pose at the domain's centre; {@code since}: how long it has been shut (ticks). */
    static void render(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, DisasterDomain of, float r, float time, float since) {
        Growth.room(c, ps, d.id, of, d.center, d.radius, since, w -> !DomainSpace.split(d) || DomainSpace.onSide(d, w));
        Cubes.draw(c, ps, pen -> {
            Cubes.Pen here = (x, y, z, h, rgb) -> {
                if (mine(d, x, y, z)) pen.cube(x, y, z, h, rgb);
            };
            switch (of.element()) {
                case FIRE -> coffin(here, r, time, d.id * 17);
                case WOOD -> grove(here, r, time, d.id * 17);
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
                    float an = a + (x * 0.5f + bend) / out, v = Cubes.hash(x * 7 + i * 131 + Mth.floor(y + time * 0.22f), seed + 3);
                    pen.cube(Mth.cos(an) * out, h - 0.3f, Mth.sin(an) * out, 0.28f, v < 0.16f ? 0xFFF3B8 : v < 0.45f ? 0xFFB03A : v < 0.8f ? 0xFF7A1E : 0xC8300A);
                }
            }
        }
        // And what it all runs into, round the edge; it heaves.
        for (int ring = 0; ring < 2; ring++) {
            float out = wall(r, 0) - 0.4f - ring * 0.62f;
            int n = Math.round(Mth.TWO_PI * out / 0.62f);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * i / n, v = Cubes.hash(i + ring * 400 + (int) (time * 0.05f) * 3, seed + 4), up = Mth.sin(time * 0.05f + i * 0.7f + ring) * 0.07f;
                pen.cube(Mth.cos(an) * out, -0.42f + up, Mth.sin(an) * out, 0.31f, v < 0.2f ? 0xFFF3B8 : v < 0.6f ? 0xFF9A2E : 0xE0480E);
            }
        }
        // Up there, where it opens, the glow of it.
        for (int i = 0; i < 90; i++) {
            float q = Mth.sqrt(Cubes.hash(i, seed + 8)), a = Cubes.hash(i, seed + 9) * Mth.TWO_PI + time * 0.002f, out = q * r * 0.2f;
            pen.cube(Mth.cos(a) * out, Mth.sqrt(r * r * 0.9f - out * out), Mth.sin(a) * out, 0.32f, q < 0.45f ? 0xFFF3B8 : q < 0.75f ? 0xFFB03A : 0xE0480E);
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

    private static void grove(Cubes.Pen pen, float r, float time, int seed) {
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
