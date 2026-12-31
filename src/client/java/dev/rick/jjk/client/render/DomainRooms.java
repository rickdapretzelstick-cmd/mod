package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.sanctum.SceneMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * What stands and hangs inside the domains, in cubes. Everything big keeps to the walls and the sky, so that the middle of
 * the room, where the fight is, stays clear. Split in a clash, each thing is only on its own domain's side.
 */
final class DomainRooms {
    private DomainRooms() {}

    private static boolean mine(ClientState.Domain d, double x, double y, double z) {
        return !DomainSpace.split(d) || DomainSpace.onSide(d, d.center.add(x, y, z));
    }

    // ---------------------------------------------------------------- Infinite Void

    /** Stars, a galaxy's band across them, galaxies turning on the walls, the black hole, and what flows through it all. */
    static void infiniteVoid(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, float r, float time, float pulse, boolean floor) {
        int seed = d.id * 31 + 7;
        float t = time * 0.02f;
        Cubes.draw(c, ps, pen -> {
            // The stars: most of them small and white, a few big, twinkling.
            for (int i = 0; i < 620; i++) {
                float u = Cubes.hash(i, seed), an = Cubes.hash(i, seed + 1) * Mth.TWO_PI, y = u * 0.98f, q = Mth.sqrt(1 - y * y), out = r * (0.86f + 0.07f * Cubes.hash(i, seed + 2));
                if (i % 5 < 2) {
                    // The band: along a great circle that leans.
                    float a = Cubes.hash(i, seed + 3) * Mth.PI, w = (Cubes.hash(i, seed + 4) + Cubes.hash(i, seed + 5) - 1) * 0.32f;
                    float bx = Mth.cos(a), by = Mth.sin(a) * 0.82f, bz = Mth.sin(a) * 0.57f;
                    float n = Mth.sqrt(1 + w * w);
                    float x = bx / n, yy = (by - 0.57f * w) / n, z = (bz + 0.82f * w) / n;
                    if (yy < 0.02f || !mine(d, x * out, yy * out, z * out)) continue;
                    pen.cube(x * out, yy * out, z * out, r * (0.0025f + 0.005f * Cubes.hash(i, seed + 6)), i % 3 == 0 ? 0xB79CFF : i % 4 == 0 ? 0x5F7CFF : 0xDDE6FF);
                    continue;
                }
                float x = Mth.cos(an) * q * out, z = Mth.sin(an) * q * out;
                if (!mine(d, x, y * out, z)) continue;
                float big = Cubes.hash(i, seed + 7), size = r * (big > 0.96f ? 0.009f : 0.002f + 0.0042f * big) * (0.8f + 0.2f * Mth.sin(time * 0.11f + i));
                pen.cube(x, y * out, z, size, big > 0.9f ? 0xBFE0FF : big < 0.12f ? 0xFFD9B0 : 0xFFFFFF);
                if (big > 0.96f) for (int s = -1; s <= 1; s += 2) pen.cube(x, y * out + s * size * 2.2f, z, size * 0.45f, 0x8FC2FF);
            }
            // What flows through it: thoughts, in broken lines of small cubes round the room, above everybody's head.
            for (int i = 0; i < 5; i++) {
                float rr = r * (0.62f + 0.05f * i), tilt = 0.35f + 0.42f * i + Mth.sin(t + i) * 0.15f, ct = Mth.cos(tilt), st = Mth.sin(tilt), turn = t * (1 + 0.15f * i) + i;
                int n = 92;
                for (int k = 0; k < n; k++) {
                    if (Cubes.hash(k / 4, i + seed) < 0.55f) continue;
                    float a = Mth.TWO_PI * k / n + turn, x = Mth.cos(a) * rr, w = Mth.sin(a) * rr, y = w * st, z = w * ct;
                    if (y < 3 || !mine(d, x, y, z)) continue;
                    pen.cube(x, y, z, r * (0.0035f + 0.003f * pulse), k % 4 == 0 ? 0xFFFFFF : 0x9FC8FF);
                }
            }
            if (floor) {
                for (int i = 1; i <= 5; i++) {
                    float rr = r * i / 5.5f;
                    int n = Math.round(rr * 5);
                    for (int k = 0; k < n; k++) if (Cubes.hash(k / 3, i) > 0.4f) pen.cube(Mth.cos(Mth.TWO_PI * k / n) * rr, -0.47f, Mth.sin(Mth.TWO_PI * k / n) * rr, 0.035f, 0x6E93D8);
                }
            }
        });
        Random g = new Random(d.id * 31L);
        for (int i = 0; i < 4; i++) {
            double yaw = i * Math.PI / 2 + g.nextDouble() * 1.1, pitch = 0.42 + g.nextDouble() * 0.4;
            float size = r * (0.09f + 0.05f * g.nextFloat());
            int hot = i % 2 == 0 ? 0xCFE2FF : 0xFFE0F6, cool = i % 2 == 0 ? 0x4C74F0 : 0x9A55E8;
            Vec3 at = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch)).scale(r * 0.8);
            if (!mine(d, at.x, at.y, at.z)) continue;
            int ii = i;
            ps.pushPose();
            ps.translate(at.x, at.y, at.z);
            ps.rotate(Axis.YP.rotation((float) -yaw));
            ps.rotate(Axis.ZP.rotation(Mth.HALF_PI + 0.7f - 0.5f * i));
            ps.rotate(Axis.YP.rotation(t * (0.35f + 0.1f * i)));
            Cubes.draw(c, ps, pen -> {
                // Two arms winding out of a bright middle.
                for (int k = 0; k < 280; k++) {
                    float o = (k + 0.5f) / 280, a = o * 6.6f + (k & 1) * Mth.PI + (Cubes.hash(k, ii) - 0.5f) * 0.55f, rr = size * (0.08f + 0.92f * o);
                    pen.cube(Mth.cos(a) * rr, (Cubes.hash(k, ii + 9) - 0.5f) * size * 0.16f * (1 - o), Mth.sin(a) * rr, size * 0.036f * (1.2f - 0.7f * o), o < 0.25f ? hot : Cubes.shade(cool, Cubes.hash(k, 3)));
                }
                for (int k = 0; k < 14; k++) pen.cube((Cubes.hash(k, 1) - 0.5f) * size * 0.2f, (Cubes.hash(k, 2) - 0.5f) * size * 0.14f, (Cubes.hash(k, 4) - 0.5f) * size * 0.2f, size * 0.06f, 0xFFFFFF);
            });
            ps.popPose();
        }
        float up = r * 0.5f, hole = Math.max(1.6f, r * 0.105f);
        if (!mine(d, 0, up, 0)) return;
        ps.pushPose();
        ps.translate(0, up, 0);
        Cubes.draw(c, ps, pen -> {
            float s = hole / 6;
            for (int x = -6; x <= 6; x++) for (int y = -6; y <= 6; y++) for (int z = -6; z <= 6; z++) {
                int q = x * x + y * y + z * z;
                if (q <= 38 && q > 24) pen.cube(x * s, y * s, z * s, s * 0.5f, 0x020207);
            }
        });
        ps.rotate(Axis.XP.rotation(0.32f));
        ps.rotate(Axis.ZP.rotation(0.18f));
        Cubes.draw(c, ps, pen -> {
            // The disc round it, faster the nearer it runs; white where it falls in.
            for (int i = 0; i < 520; i++) {
                float o = Cubes.hash(i, 41), rr = hole * (1.45f + 1.75f * o), a = Cubes.hash(i, 42) * Mth.TWO_PI + time * 0.075f / (float) Math.pow(rr / hole, 1.5);
                int col = o < 0.16f ? 0xFFFBEA : o < 0.42f ? 0xFFC765 : o < 0.72f ? 0xF2802C : 0x9C3A24;
                pen.cube(Mth.cos(a) * rr, (Cubes.hash(i, 43) - 0.5f) * hole * 0.16f, Mth.sin(a) * rr, hole * (0.075f - 0.035f * o), Cubes.shade(col, Cubes.hash(i, 44)));
            }
        });
        ps.popPose();
        // Its light bent over the top of it, always round to whoever looks.
        ps.pushPose();
        ps.translate(0, up, 0);
        var eye = Glow.cameraLocal(ps);
        ps.rotate(new org.joml.Quaternionf().rotationTo(0, 0, 1, eye.x, eye.y, eye.z));
        Cubes.draw(c, ps, pen -> {
            for (int i = 0; i < 96; i++) {
                float a = Mth.TWO_PI * i / 96 + time * 0.01f, rr = hole * (1.22f + 0.05f * Cubes.hash(i, 51));
                pen.cube(Mth.cos(a) * rr, Mth.sin(a) * rr, 0, hole * (0.035f + 0.02f * Cubes.hash(i, (int) time / 3)), i % 3 == 0 ? 0xFFFFFF : 0xFFD08A);
            }
        });
        ps.popPose();
    }

    // ---------------------------------------------------------------- Idle Death Gamble

    private static final RenderType CAR = RenderTypes.entityCutout(JJK.id("textures/entity/gamble_car.png")), CAR_LIT = RenderTypes.entityTranslucentEmissive(JJK.id("textures/entity/gamble_car_glow.png"));

    /** A train car (tools/voxel_train.py) three blocks long, along x, its foot on the pose's origin. */
    static void car(SubmitNodeCollector c, PoseStack ps) {
        SceneMesh m = SceneMesh.get("gamble_car");
        c.submitCustomGeometry(ps, CAR, (p, b) -> m.put(p, b, "car", SceneMesh.IN, 0, false, 9, i -> LightCoordsUtil.FULL_BRIGHT));
        c.submitCustomGeometry(ps, CAR_LIT, (p, b) -> m.put(p, b, "car", SceneMesh.LIT, 0, false, 9, i -> LightCoordsUtil.FULL_BRIGHT));
    }

    /** The settled room: trains running round the walls in stacked rings, one way and the other, and lights chasing along under them. */
    static void gamble(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, float r, float time) {
        for (int ring = 0; ring < 3; ring++) {
            float y = r * (0.16f + 0.23f * ring), rr = Mth.sqrt(Math.max(1, r * r * 0.86f - y * y)) - 0.6f, s = 1.35f;
            int way = ring % 2 == 0 ? 1 : -1, n = Math.max(3, Mth.floor(Mth.TWO_PI * rr / (3.25f * s)));
            // (Two gaps in each, so it reads as trains and not a belt.)
            for (int i = 0; i < n; i++) {
                if (i == 0 || i == n / 2) continue;
                float a = Mth.TWO_PI * i / n + way * time * 0.16f / rr;
                float x = Mth.cos(a) * rr, z = Mth.sin(a) * rr;
                if (!mine(d, x, y, z)) continue;
                ps.pushPose();
                ps.translate(x, y, z);
                ps.rotate(Axis.YP.rotation(-a - Mth.HALF_PI));
                ps.scale(s, s, s);
                car(c, ps);
                ps.popPose();
            }
        }
        Cubes.draw(c, ps, pen -> {
            for (int row = 0; row < 4; row++) {
                float y = row == 0 ? -0.3f : r * (0.16f + 0.23f * (row - 1)) - 0.25f, rr = Mth.sqrt(Math.max(1, r * r * 0.9f - y * y)) - 0.25f;
                int n = Math.round(Mth.TWO_PI * rr / 0.62f);
                for (int i = 0; i < n; i++) {
                    float a = Mth.TWO_PI * i / n;
                    if (!mine(d, Mth.cos(a) * rr, y, Mth.sin(a) * rr)) continue;
                    int k = Math.floorMod(i + (row % 2 == 0 ? 1 : -1) * (int) (time / 3), 6);
                    pen.cube(Mth.cos(a) * rr, y, Mth.sin(a) * rr, k == 0 ? 0.16f : 0.11f, k == 0 ? 0xFFF2B4 : k == 1 ? 0xFFC62E : k < 4 ? 0x18B45C : 0x0E7C40);
                }
            }
        });
    }

    /** One bar of a counter, {@code w} by {@code h} about (x, y), as lamps; {@code on}: lit, or dark. */
    static void lamps(Cubes.Pen pen, float x, float y, float w, float h, boolean on, int rgb, float time) {
        float cell = Math.min(w, h) / 2;
        int nx = Math.max(2, Math.round(w / cell)), ny = Math.max(2, Math.round(h / cell));
        for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) {
            // (Its ends taken off, as on such a counter.)
            if (nx > ny ? (i == 0 || i == nx - 1) && j == ny - 1 && ny > 2 : (j == 0 || j == ny - 1) && i == nx - 1 && nx > 2) continue;
            float flick = 0.45f + 0.35f * Cubes.hash(i * 7 + j, (int) (time / 5));
            pen.cube(x + (i + 0.5f - nx / 2f) * w / nx, y + (j + 0.5f - ny / 2f) * h / ny, on ? 0.05f : -0.05f, Math.min(w / nx, h / ny) * (on ? 0.47f : 0.4f), on ? Cubes.shade(rgb, flick) : 0x3A1216);
        }
    }

    // ---------------------------------------------------------------- Authentic Mutual Love

    /** A grave cross, thirty pixels high, its foot on the pose's origin (a pose in blocks). */
    static void cross(SubmitNodeCollector c, PoseStack ps, int seed) {
        float s = 1.6f / 16;
        Cubes.draw(c, ps, pen -> {
            for (int y = 0; y < 19; y++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                // Chipped, and mossy toward the ground.
                if (y == 18 && Cubes.hash(seed + a, b) < 0.4f) continue;
                pen.cube((a - 0.5f) * s, (y + 0.5f) * s, (b - 0.5f) * s, s / 2, stone(seed, y * 4 + a * 2 + b, y));
            }
            for (int x = -5; x < 5; x++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                if (x == 0 || x == -1 || (x == 4 || x == -5) && Cubes.hash(seed + x, a * 2 + b) < 0.3f) continue;
                pen.cube((x + 0.5f) * s, (12.5f + a) * s, (b - 0.5f) * s, s / 2, stone(seed, 100 + x * 4 + a * 2 + b, 13));
            }
            for (int x = -2; x < 2; x++) for (int z = -2; z < 2; z++) pen.cube((x + 0.5f) * s, 0.5f * s, (z + 0.5f) * s, s / 2, stone(seed, 200 + x * 4 + z, 0));
        });
    }

    private static int stone(int seed, int i, int y) {
        return Cubes.shade(y < 5 && Cubes.hash(seed + i, 5) < 0.35f - y * 0.06f ? 0x6E7A62 : 0xC4BFCE, Cubes.hash(seed + i, 6) * 0.9f);
    }

    /** Their love, a thick rope of two strands wound together round the sky, tied in loose loops. */
    static void rope(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, float r, float time) {
        float h = r * 0.55f, rr = r * 0.8f, spin = time * 0.0015f, s = Math.max(0.16f, r * 0.0105f);
        int n = Math.round(Mth.TWO_PI * rr / (s * 1.5f));
        Cubes.draw(c, ps, pen -> {
            for (int i = 0; i < n; i++) {
                float a = Mth.TWO_PI * i / n + spin, y = h + Mth.sin(a * 5) * 1.6f;
                if (!mine(d, Mth.cos(a) * rr, y, Mth.sin(a) * rr)) continue;
                for (int k = 0; k < 2; k++) {
                    float w = i * 0.55f + k * Mth.PI, o = rr + Mth.cos(w) * s * 0.95f;
                    pen.cube(Mth.cos(a) * o, y + Mth.sin(w) * s * 0.95f, Mth.sin(a) * o, s * 0.85f, Cubes.shade(k == 0 ? 0xE9D3B4 : 0xC9A67E, Cubes.hash(i, k)));
                }
            }
            for (int k = 0; k < 8; k++) {
                float a = Mth.TWO_PI * k / 8 + spin, y = h + Mth.sin(a * 5) * 1.6f, x = Mth.cos(a) * rr, z = Mth.sin(a) * rr, w = 1.15f + 0.1f * Mth.sin(time * 0.03f + k);
                if (!mine(d, x, y, z)) continue;
                // A bow: two loops and two ends hanging.
                for (int e = -1; e <= 1; e += 2) {
                    for (int i = 0; i < 20; i++) {
                        float q = Mth.TWO_PI * i / 20, along = e * w * (1 + Mth.cos(q)) * 0.75f, up = Mth.sin(q) * w * 0.55f - 0.25f * Math.abs(along);
                        pen.cube(x - Mth.sin(a) * along, y + up, z + Mth.cos(a) * along, s * 0.8f, Cubes.shade(0xE9D3B4, Cubes.hash(i, k)));
                    }
                    for (int i = 0; i < 9; i++) pen.cube(x - Mth.sin(a) * e * (0.2f + i * 0.09f), y - i * s * 1.5f, z + Mth.cos(a) * e * (0.2f + i * 0.09f), s * (0.8f - 0.03f * i), Cubes.shade(0xC9A67E, Cubes.hash(i, k + 9)));
                }
                pen.cube(x, y, z, s * 1.9f, 0xF08CC4);
            }
        });
    }

    // ---------------------------------------------------------------- Moon on Still Water

    private static final int MOON = 44;
    private static int[] moon;

    /** The moon's picture, a cube to a pixel (0: outside of its disc). Read once. */
    private static int[] moon(float disc) {
        if (moon != null) return moon;
        int[] out = new int[MOON * MOON];
        try (var in = Minecraft.getInstance().getResourceManager().open(JJK.id("textures/entity/still_moon.png")); var img = com.mojang.blaze3d.platform.NativeImage.read(in)) {
            for (int y = 0; y < MOON; y++) for (int x = 0; x < MOON; x++) {
                float u = (x + 0.5f) / MOON * 2 - 1, v = (y + 0.5f) / MOON * 2 - 1;
                if (u * u + v * v > 1) continue;
                out[y * MOON + x] = img.getPixel((int) ((0.5f + u * disc / 2) * img.getWidth()), (int) ((0.5f + v * disc / 2) * img.getHeight())) & 0xFFFFFF | 1;
            }
        } catch (java.io.IOException e) {
            JJK.LOGGER.warn("No moon", e);
        }
        return moon = out;
    }

    /** Its light on the water, from under it (the pose) toward (dx, dz): flat broken bands, breathing, parting as it is cut. */
    static void glitter(SubmitNodeCollector c, PoseStack ps, ClientState.Domain d, Vec3 m, float dx, float dz, float reach, float size, float time, float strength, float part) {
        Cubes.draw(c, ps, pen -> {
            int n = 46;
            for (int i = 0; i < n; i++) {
                float f = (i + 0.5f) / n, along = reach * (f * f * 0.5f + f * 0.5f), half = size * (0.95f - 0.45f * f), cell = 0.07f + 0.05f * (1 - f);
                float gap = part * size * 0.4f * (1 - f * 0.6f);
                int w = Mth.ceil(half / (cell * 2));
                for (int k = -w; k <= w; k++) {
                    // Runs of light, longest down the middle, that come and go.
                    float edge = Math.abs(k) / (float) w, lit = 0.5f + 0.5f * Mth.sin((k / 3) * 2.3f + i * 1.7f + time * 0.05f + 3 * Cubes.hash(i, k / 3));
                    lit = lit * (1.25f - edge) * (1 - 0.55f * f) * strength;
                    if (lit < 0.34f) continue;
                    float side = k * cell * 2 + Mth.sin(i * 0.9f + time * 0.03f) * 0.25f + (k >= 0 ? gap : -gap), x = dx * along - dz * side, z = dz * along + dx * side;
                    if (Math.hypot(m.x + x, m.z + z) > d.radius - 1 || !mine(d, m.x + x, 0, m.z + z)) continue;
                    pen.cube(x, -cell * 0.7f, z, cell * Math.min(1, 0.45f + lit * 0.6f), lit > 0.8f ? 0xF6FBFF : lit > 0.55f ? 0xB9D2F2 : 0x6F92C4);
                }
            }
        });
    }

    /** One half of it ({@code half}: 1 above the cut, -1 below), a bowl of cubes, the seas set back in it. */
    static void moon(SubmitNodeCollector c, PoseStack ps, float size, int half, float cut, float shade, float disc) {
        int[] all = moon(disc);
        float cell = size * 2 / MOON, cos = Mth.cos(cut), sin = Mth.sin(cut);
        Cubes.draw(c, ps, pen -> {
            for (int y = 0; y < MOON; y++) for (int x = 0; x < MOON; x++) {
                int p = all[y * MOON + x];
                if (p == 0) continue;
                // (It is seen from -z: its picture runs the other way.)
                float px = -((x + 0.5f) * cell - size), py = size - (y + 0.5f) * cell;
                if ((py * cos - px * sin) * half < 0) continue;
                float q = Mth.sqrt(Math.max(0, 1 - (px * px + py * py) / (size * size))), lum = (p >> 8 & 255) / 255f;
                int r = (int) ((p >> 16 & 255) * shade), g = (int) ((p >> 8 & 255) * shade), b = (int) ((p & 255) * shade);
                pen.cube(px, py, -q * size * 0.1f - lum * cell * 0.8f, cell * 0.52f, r << 16 | g << 8 | b);
            }
        });
    }
}
