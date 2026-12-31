package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.Random;

/**
 * Malevolent Shrine carved out of small cubes: a mound of skulls, a stone platform, lacquered pillars, a mouth in each wall,
 * two curved roofs with their corners swept up, horns along the ridge. Worked out once; only the sides that show are kept,
 * each with its own light baked in. Its front is toward -z.
 */
public final class VoxelShrine {
    private static final int X = 38, Z = 34, H = 88, W = X * 2 + 1, D = Z * 2 + 1;
    /** Blocks to a cube, in a domain 18 across. */
    private static final float CELL = 0.2f;
    private static final int[][] SIDES = {{0, 1, 0}, {0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final float[] LIT = {1f, 0.42f, 0.74f, 0.74f, 0.62f, 0.9f};

    private static final int BONE = 0xE6DCC0, BONE_DARK = 0xA8987A, SOCKET = 0x140606, STONE = 0x5C5658, STONE_DARK = 0x3A3638, RED = 0xA81420, RED_DARK = 0x6A0A14,
            GOLD = 0xD8A23A, DARK = 0x120608, TILE = 0x3C4A44, TILE_DARK = 0x27322E, TILE_EDGE = 0x5E7068, LIP = 0xC4495E, LIP_DARK = 0x7E2036, TOOTH = 0xF6F0E2, GUM = 0x5A0812,
            BLOOD = 0x8E0610, ROPE = 0xC9A66A, PAPER = 0xF2EEE4;

    /** x, y, z, side, colour, over and over. */
    private static int[] faces;

    private VoxelShrine() {}

    private static final class Clay {
        final int[] at = new int[W * D * H];

        void set(int x, int y, int z, int c) {
            if (x >= -X && x <= X && z >= -Z && z <= Z && y >= 0 && y < H) at[((y * D) + z + Z) * W + x + X] = c;
        }

        int get(int x, int y, int z) {
            return x >= -X && x <= X && z >= -Z && z <= Z && y >= 0 && y < H ? at[((y * D) + z + Z) * W + x + X] : 0;
        }

        void box(int x0, int y0, int z0, int x1, int y1, int z1, int c) {
            for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) set(x, y, z, c);
        }
    }

    private static void skull(Clay k, int x, int y, int z, int dx, int dz) {
        // (sideways, up, out) from its middle, turned to look the way (dx, dz).
        for (int a = -2; a <= 2; a++) for (int b = 0; b <= 5; b++) for (int o = -2; o <= 2; o++) {
            boolean jaw = b < 2;
            if (jaw && (Math.abs(a) > 1 || o < 0)) continue;
            if (!jaw && Math.abs(a) == 2 && (b == 5 || Math.abs(o) == 2)) continue;
            int c = b == 2 ? BONE_DARK : BONE;
            if (o == 2 && b == 3 && Math.abs(a) == 1) c = SOCKET;
            if (o == 2 && b == 2 && a == 0) c = SOCKET;
            if (o == 2 && b == 1) c = a == 0 ? BONE_DARK : TOOTH;
            k.set(x + (dx != 0 ? o * dx : a), y + b, z + (dz != 0 ? o * dz : a), c);
        }
        for (int a = -1; a <= 1; a += 2) k.set(x + (dx != 0 ? dx : a), y + 3, z + (dz != 0 ? dz : a), SOCKET);
    }

    /** A hipped roof over (hx, hz) from {@code y}, {@code rise} high: hollowed slopes, corners swept up, a rib every third tile. */
    private static void roof(Clay k, int hx, int hz, int y, int rise, float sweep, int flat) {
        for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) {
            float ax = Math.abs(x) / (float) hx, az = Math.abs(z) / (float) hz;
            float inX = hx - Math.abs(x), inZ = hz - Math.abs(z), in = Math.min(inX, inZ) / (hz - flat);
            float up = rise * (float) Math.pow(Math.min(1, in), 1.45) + sweep * (float) Math.pow(ax * az, 3);
            int top = y + Math.round(up);
            boolean along = inZ <= inX;
            int across = along ? x : z;
            boolean rib = Math.floorMod(across, 3) == 0, edge = Math.min(inX, inZ) < 1, hip = Math.abs(inX - inZ) < 1.5f;
            for (int d = 0; d <= 3; d++) {
                int c = d == 3 ? RED_DARK : d == 2 ? RED : hip ? TILE_EDGE : rib ? TILE : TILE_DARK;
                if (edge && d < 2) c = rib ? GOLD : TILE_EDGE;
                k.set(x, top - d, z, c);
            }
            if (rib || hip) k.set(x, top + 1, z, hip ? TILE_EDGE : TILE);
            // Rafters under the eaves.
            if (Math.min(inX, inZ) < 9 && Math.floorMod(across, 4) == 0) k.set(x, top - 4, z, RED);
        }
    }

    /** A mouth on a wall: {@code w} by {@code h} from its middle, looking along (dx, dz). */
    private static void mouth(Clay k, int wall, int cy, float w, float h, int dx, int dz) {
        for (int a = -(int) w - 1; a <= w + 1; a++) for (int b = -(int) h - 1; b <= h + 1; b++) {
            float fx = a / w, bend = 1 - fx * fx;
            if (bend <= 0) continue;
            // An almond, tilted a little: lips round it, teeth meeting along a line that wanders.
            float mid = 1.6f * fx, half = h * (float) Math.pow(bend, 0.75), v = b - mid, in = Math.abs(v) / Math.max(0.6f, half);
            if (in > 1) continue;
            float lip = 1 - Math.max(0.24f, 2.2f / Math.max(1, half));
            int out, c;
            if (in > lip) {
                out = 4 - (in > 0.93f ? 1 : 0);
                c = in > 0.9f ? LIP_DARK : LIP;
            } else {
                int tooth = Math.floorMod(a + 60, 4);
                float bite = 0.9f + 1.3f * Math.abs(tooth - 1.5f) / 1.5f + (Cubes.hash((a + 60) / 4, v > 0 ? 1 : 2) - 0.3f);
                if (tooth == 3 || Math.abs(v) < bite) {
                    out = 0;
                    c = Math.abs(v) < bite ? SOCKET : GUM;
                } else {
                    out = 2;
                    c = in > lip - 0.16f ? BONE : TOOTH;
                }
            }
            for (int o = 0; o <= out; o++) k.set(dx != 0 ? dx * (wall + o) : a, cy + b, dz != 0 ? dz * (wall + o) : a, o < out && c == TOOTH ? BONE : c);
        }
    }

    private static int[] carve() {
        Clay k = new Clay();
        Random r = new Random(66);
        // The platform, three courses, with steps down the front.
        k.box(-25, 0, -20, 25, 5, 20, STONE_DARK);
        k.box(-24, 6, -19, 24, 7, 19, STONE);
        k.box(-25, 5, -20, 25, 5, 20, RED_DARK);
        for (int s = 0; s < 6; s++) k.box(-8, 0, -21 - s * 2, 8, 6 - s, -20 - s * 2, s % 2 == 0 ? STONE : STONE_DARK);
        // Skulls heaped against it, two deep and piled at the corners.
        for (int x = -30; x <= 30; x += 5) {
            if (Math.abs(x) > 10) {
                skull(k, x + r.nextInt(2), 0, -24 - r.nextInt(3), 0, -1);
                skull(k, x + 2, 3 + r.nextInt(2), -22, 0, -1);
            }
            skull(k, x + r.nextInt(2), 0, 24 + r.nextInt(3), 0, 1);
            skull(k, x + 2, 3 + r.nextInt(2), 22, 0, 1);
        }
        for (int z = -20; z <= 20; z += 5) for (int s = -1; s <= 1; s += 2) {
            skull(k, s * (29 + r.nextInt(3)), 0, z + r.nextInt(2), s, 0);
            skull(k, s * 27, 3 + r.nextInt(2), z + 2, s, 0);
        }
        // Walls: dark boards behind everything, a red frame.
        k.box(-17, 8, -13, 17, 30, 13, DARK);
        for (int y = 8; y <= 30; y++) for (int x = -17; x <= 17; x++) if (y == 8 || y == 30 || Math.abs(x) == 17) {
            k.set(x, y, -14, RED_DARK);
            k.set(x, y, 14, RED_DARK);
        }
        mouth(k, 13, 19, 15.5f, 9.5f, 0, -1);
        mouth(k, 13, 19, 15.5f, 9.5f, 0, 1);
        mouth(k, 17, 19, 11.5f, 8.5f, 1, 0);
        mouth(k, 17, 19, 11.5f, 8.5f, -1, 0);
        // Pillars, round, gold at foot and head.
        for (int px : new int[] {-20, 20}) for (int pz : new int[] {-16, 16}) for (int y = 8; y <= 33; y++) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            boolean foot = y < 11;
            if (x * x + z * z > (foot ? 14 : 9)) continue;
            k.set(px + x, y, pz + z, foot ? STONE : y == 11 || y == 12 || y == 28 ? GOLD : x * x + z * z > 7 && Cubes.hash(x * 9 + z, y) < 0.2f ? RED_DARK : RED);
        }
        // Beams, their ends out past the pillars, and stepped brackets under the eaves.
        for (int s = -1; s <= 1; s += 2) {
            k.box(-26, 29, s * 16 - 1, 26, 32, s * 16 + 1, RED);
            k.box(-26, 30, s * 16 - 2, 26, 30, s * 16 + 2, GOLD);
            k.box(s * 20 - 1, 31, -21, s * 20 + 1, 34, 21, RED);
        }
        for (int step = 0; step < 4; step++) k.box(-20 - step * 2, 33 + step, -16 - step * 2, 20 + step * 2, 33 + step, 16 + step * 2, step % 2 == 0 ? RED_DARK : RED);
        roof(k, 36, 31, 37, 12, 9, 15);
        // The upper storey: barred windows, and its own roof.
        k.box(-15, 46, -10, 15, 58, 10, RED_DARK);
        for (int y = 50; y <= 56; y++) {
            for (int x = -13; x <= 13; x++) {
                int c = Math.floorMod(x, 3) == 0 ? RED : DARK;
                k.set(x, y, -10, c);
                k.set(x, y, 10, c);
            }
            for (int z = -8; z <= 8; z++) for (int s = -1; s <= 1; s += 2) k.set(s * 15, y, z, Math.floorMod(z, 3) == 0 ? RED : DARK);
        }
        k.box(-17, 57, -12, 17, 58, 12, GOLD);
        roof(k, 25, 20, 60, 14, 7, 2);
        // The ridge, a horn curling up from each end of it, and a horned skull on top.
        k.box(-9, 74, -1, 9, 76, 1, TILE_EDGE);
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 12; i++) {
            int x = s * Math.round(9 + 5.5f * Mth.sin(i * 0.17f)), th = i < 4 ? 1 : 0;
            k.box(x - 1, 73 + i, -th, x + (i < 8 ? 1 : 0), 73 + i, th, i > 8 ? BONE : BONE_DARK);
        }
        // A mouth on the lower roof too, front and back: it grins on while the ones below stand open.
        mouth(k, 26, 46, 11.5f, 6.2f, 0, -1);
        mouth(k, 26, 46, 11.5f, 6.2f, 0, 1);
        skull(k, 0, 77, 0, 0, -1);
        for (int i = 0; i < 9; i++) for (int e = -1; e <= 1; e += 2) k.box(e * (3 + i), 79 + i * i / 16, 0, e * (3 + i), 80 + i * i / 16, i < 5 ? 1 : 0, i > 6 ? BONE : BONE_DARK);
        // A rope across the front, sagging, with paper on it.
        for (int x = -18; x <= 18; x++) {
            int y = 28 - Math.round(3.4f * (1 - x * x / 324f));
            k.box(x, y, -20, x, y + 1, -19, (x & 3) == 0 ? BONE_DARK : ROPE);
            if (Math.floorMod(x, 9) == 0) for (int i = 1; i <= 5; i++) k.box(x + (i / 2 & 1), y - i, -20, x + 1 + (i / 2 & 1), y - i, -20, PAPER);
        }
        // Blood: out of the front mouth, down the step and the stairs.
        for (int x = -9; x <= 9; x++) {
            float run = Cubes.hash(x, 77);
            if (run < 0.35f) continue;
            for (int y = 11; y > 11 - run * 5; y--) for (int z = -18; z <= -14; z++) if (k.get(x, y, z) != 0 && k.get(x, y, z - 1) == 0) k.set(x, y, z, BLOOD);
            for (int z = -14; z > -14 - run * 20; z--) for (int y = 8; y >= 0; y--) if (k.get(x, y, z) != 0) {
                k.set(x, y, z, BLOOD);
                break;
            }
        }
        // What shows, and how much of the sky each face sees.
        java.util.stream.IntStream.Builder out = java.util.stream.IntStream.builder();
        for (int y = 0; y < H; y++) for (int z = -Z; z <= Z; z++) for (int x = -X; x <= X; x++) {
            int c = k.get(x, y, z);
            if (c == 0) continue;
            for (int s = 0; s < 6; s++) {
                int[] n = SIDES[s];
                if (k.get(x + n[0], y + n[1], z + n[2]) != 0 || s == 1 && y == 0) continue;
                int near = 0;
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                    int px = x + n[0] * 2 + (n[0] == 0 ? a : 0), py = y + n[1] * 2 + (n[1] == 0 ? n[0] == 0 ? b : a : 0), pz = z + n[2] * 2 + (n[2] == 0 ? b : 0);
                    if (k.get(px, py, pz) != 0) near++;
                }
                float lit = LIT[s] * (1 - 0.55f * near / 25f) * (0.93f + 0.14f * Cubes.hash(x * 91 + z, y));
                int rgb = Math.min(255, (int) ((c >> 16 & 255) * lit)) << 16 | Math.min(255, (int) ((c >> 8 & 255) * lit)) << 8 | Math.min(255, (int) ((c & 255) * lit));
                out.add(x).add(y).add(z).add(s).add(rgb);
            }
        }
        return out.build().toArray();
    }

    /**
     * The pose at the middle of its foot, its front toward -z. {@code risen}: how much of it stands, bottom up;
     * {@code coloured}: how much of that has its colour; {@code open}: how far its walls are out of the way.
     */
    static void render(SubmitNodeCollector c, PoseStack ps, float scale, float risen, float coloured, float open) {
        if (faces == null) faces = carve();
        int[] all = faces;
        float s = CELL * scale;
        Vector3f eye = Glow.cameraLocal(ps);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            for (int i = 0; i < all.length; i += 5) {
                int y = all[i + 1], side = all[i + 3], rgb = all[i + 4];
                float x = all[i] * s, h = (y + 0.5f) * s, z = all[i + 2] * s, half = s / 2;
                int[] n = SIDES[side];
                if ((eye.x - x) * n[0] + (eye.y - h) * n[1] + (eye.z - z) * n[2] < half) continue;
                if (open > 0 && wall(all[i], y, all[i + 2])) {
                    // From the middle of each wall outward, like the mouths opening.
                    float k = Mth.clamp(open * 2 - Math.abs(y - 17) / 17f, 0, 1);
                    if (k >= 1) continue;
                    half *= 1 - k;
                }
                if (risen < 1) {
                    // The course being laid comes up out of the ground, spread wide, and closes into place.
                    float k = Mth.clamp((risen * 1.25f - (float) y / H - 0.1f * Cubes.hash(all[i] * 77 + all[i + 2], y)) * 7, 0, 1);
                    if (k <= 0) continue;
                    float away = (1 - k) * (1 - k);
                    x *= 1 + away * 0.7f;
                    z *= 1 + away * 0.7f;
                    h *= 1 - away;
                    half *= 0.3f + 0.7f * k;
                }
                if ((float) y / H > coloured) {
                    int g = ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 3;
                    rgb = g * 0x010101;
                }
                face(pose, buf, x, h, z, half, side, 0xFF000000 | rgb);
            }
        });
    }

    /** What is between its pillars, and the steps up to it: all that would hide who stands inside. */
    private static boolean wall(int x, int y, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        if (y > 28 || y >= 8 && Math.abs(ax - 20) <= 4 && Math.abs(az - 16) <= 4) return false;
        return ax <= 25 && az <= 21 || ax <= 8 && z < 0;
    }

    private static final java.util.Map<Integer, float[]> OPEN = new java.util.HashMap<>();

    /** Nobody can hide in it: while someone stands inside, its walls draw back and leave the pillars and the roofs. */
    static float opened(net.minecraft.client.multiplayer.ClientLevel level, dev.rick.jjk.client.ClientState.Domain d, float scale, float yaw, float time) {
        if (OPEN.size() > 32) OPEN.clear();
        float[] o = OPEN.computeIfAbsent(d.id, k -> new float[] {0, time});
        float dt = Mth.clamp(time - o[1], 0, 5);
        o[1] = time;
        if (dt == 0) return o[0];
        float s = CELL * scale, w = 25 * s + 0.4f, l = 21 * s + 0.4f, cos = Mth.cos(yaw * Mth.DEG_TO_RAD), sin = Mth.sin(yaw * Mth.DEG_TO_RAD);
        boolean in = false;
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(d.center, d.center).inflate(w + l, 6 * scale, w + l))) {
            double x = e.getX() - d.center.x, z = e.getZ() - d.center.z;
            in |= Math.abs(x * cos + z * sin) < w && Math.abs(z * cos - x * sin) < l && !e.isSpectator();
        }
        return o[0] = Mth.clamp(o[0] + (in ? dt : -dt) / 9f, 0, 1);
    }

    private static void face(PoseStack.Pose p, VertexConsumer b, float x, float y, float z, float h, int side, int col) {
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 3 ? -h : h, v = i < 2 ? -h : h;
            switch (side) {
                case 0 -> b.addVertex(p, x + v, y + h, z + u);
                case 1 -> b.addVertex(p, x + u, y - h, z + v);
                case 2 -> b.addVertex(p, x + h, y + u, z + v);
                case 3 -> b.addVertex(p, x - h, y + v, z + u);
                case 4 -> b.addVertex(p, x + u, y + v, z + h);
                default -> b.addVertex(p, x + v, y + u, z - h);
            }
            b.setColor(col);
        }
    }
}
