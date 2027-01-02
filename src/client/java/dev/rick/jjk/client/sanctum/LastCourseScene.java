package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.render.Pixels;
import dev.rick.jjk.client.fx.Puffs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.render.ClientBeam;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.RyuBeams;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.LastCourse.*;

/**
 * What moves in "The Last Course": a storm all round, and the sea under it; every tube of the neon, and what it does when it has had
 * enough; a pier that goes a plank at a time; a wave; what had been burned off for years, coming up through somebody's feet; where
 * all of it goes; and a morning, and a jar.
 */
final class LastCourseScene extends Scene {
    private static final RenderType THINGS = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/diner.png")),
            CUBES = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/voxel_diner.png"));
    /** Where the sea lies, and how far one sees across it before the weather closes. */
    private static final float SEA = -4.35f, FAR_OFF = 24.2f;
    private static final Vec3 MIDDLE = new Vec3(0, 0, 3);
    /** The end of the hair: where it gathers, and (all of them thrown back) where it leaves. tools/gen_sanctum_anims.py prints both. */
    private static final Vec3 TIP = new Vec3(-0.09, 1.89, 14.96), MUZZLE = new Vec3(0, 2.05, 14.5);
    private static final float[] PINK = {1f, 0.30f, 0.62f}, CYAN = {0.25f, 0.88f, 1f}, WARM = {1f, 0.55f, 0.62f}, POWER = {0.42f, 0.86f, 1f};
    private static final int BEAM = -7419;
    // (After what it is made with.)
    static final Scene IT = new LastCourseScene();

    /** A length of neon tube, and the tick it has had enough. */
    private record Tube(Vec3[] pts, float[] color, int until, boolean last) {
        Vec3 along(float k) {
            float at = k * (pts.length - 1);
            int i = Math.min(pts.length - 2, (int) at);
            return pts[i].lerp(pts[i + 1], at - i);
        }
    }

    /** The way the camera is turned, in the place's own terms. */
    private static final Quaternionf FACE = new Quaternionf();

    private final List<Tube> tubes = new ArrayList<>();

    private LastCourseScene() {
        // Over the roof, a comb, on both its faces.
        for (int f = -1; f <= 1; f += 2) {
            List<Vec3> p = new ArrayList<>(List.of(v(-6.3, 11.8, f * 0.6), v(6.3, 11.8, f * 0.6)));
            for (int x = 6; x >= -6; x -= 2) {
                p.add(v(x + 0.3, 7.2, f * 0.6));
                p.add(v(x - 0.3, 7.2, f * 0.6));
                if (x > -6) {
                    p.add(v(x - 0.3, 9.75, f * 0.6));
                    p.add(v(x - 1.7, 9.75, f * 0.6));
                }
            }
            p.add(v(-6.3, 11.8, f * 0.6));
            tubes.add(new Tube(p.toArray(new Vec3[0]), PINK, 446, false));
            tubes.add(new Tube(new Vec3[] {v(-5.6, 10.9, f * 0.6), v(5.6, 10.9, f * 0.6)}, CYAN, 438, false));
        }
        // What it is called, at both ends of it, and at the shore; and that it is open.
        word("LAST COURSE", v(0, 4.55, 8.6), 1, 0.86f, 0.44f, 0.2f, CYAN, 404, 4, false);
        word("LAST COURSE", v(0, 4.55, -8.6), -1, 0.86f, 0.44f, 0.2f, CYAN, 404, 4, false);
        word("COME AGAIN", v(0, 4.5, -19.4), 1, 0.8f, 0.38f, 0.14f, CYAN, 244, 1, false);
        word("CUTS+DINNER", v(0, 4.5, -20.6), -1, 0.8f, 0.36f, 0.13f, PINK, 236, 1, false);
        for (int f = -1; f <= 1; f += 2) word("OPEN", v(-4, 2.62, 14 + f * 0.6), f, 0.8f, 0.42f, 0.16f, WARM, HUSH, 0, true);
        for (int f = -1; f <= 1; f += 2) tubes.add(new Tube(frame(-5.35, 2.2, -2.65, 3.8, 14 + f * 0.6), WARM, HUSH, true));
        // Along the pier: this way; a hot cup; a pair of scissors.
        for (int f = -1; f <= 1; f += 2) {
            double z = -16 + f * 0.6;
            tubes.add(new Tube(new Vec3[] {v(6.1, 3.5, z), v(4.6, 3.5, z), v(5.3, 4.4, z), v(4.6, 3.5, z), v(5.3, 2.6, z)}, CYAN, 262, false));
            z = -13 + f * 0.6;
            tubes.add(new Tube(new Vec3[] {v(-5.9, 3.7, z), v(-5.7, 2.5, z), v(-4.7, 2.5, z), v(-4.5, 3.7, z), v(-5.9, 3.7, z)}, PINK, 290, false));
            tubes.add(new Tube(new Vec3[] {v(-4.5, 3.4, z), v(-4.0, 3.3, z), v(-4.1, 2.8, z), v(-4.65, 2.8, z)}, PINK, 290, false));
            for (double x : new double[] {-5.5, -5.0}) tubes.add(new Tube(new Vec3[] {v(x, 3.95, z), v(x + 0.15, 4.2, z), v(x - 0.05, 4.4, z), v(x + 0.1, 4.7, z)}, CYAN, 286, false));
            z = -10 + f * 0.6;
            tubes.add(new Tube(new Vec3[] {v(3.8, 4.5, z), v(5.2, 3.3, z), v(5.9, 3.2, z), v(6.1, 2.7, z), v(5.7, 2.4, z), v(5.3, 2.7, z), v(5.2, 3.3, z)}, CYAN, 318, false));
            tubes.add(new Tube(new Vec3[] {v(3.8, 2.6, z), v(5.2, 3.5, z), v(5.9, 3.6, z), v(6.1, 4.1, z), v(5.7, 4.4, z), v(5.3, 4.1, z), v(5.2, 3.5, z)}, PINK, 318, false));
        }
        // Round the eaves.
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 4; i++) tubes.add(new Tube(new Vec3[] {v(s * 8.6, 4.75, -7.2 + i * 3.7), v(s * 8.6, 4.75, -3.8 + i * 3.7)}, i % 2 == 0 ? PINK : CYAN, 336 + 26 * i, false));
        // Overhead, inside, in pairs from the door to the far end; and along the front of the counter.
        int[] go = {FIRST, 250, 287, 296, 304};
        for (int i = 0; i < 5; i++) for (int s = -1; s <= 1; s += 2) {
            double z = -5.6 + i * 2.35;
            tubes.add(new Tube(new Vec3[] {v(s * 1.7, 3.84, z), v(s * 1.7, 3.84, z + 2.0)}, (i + (s > 0 ? 1 : 0)) % 2 == 0 ? CYAN : PINK, go[i] + (s > 0 ? 5 : 0), false));
        }
        tubes.add(new Tube(new Vec3[] {v(2.44, 0.86, -4.4), v(2.44, 0.86, 3.4)}, PINK, 300, false));
        tubes.add(new Tube(new Vec3[] {v(-6.44, 2.94, -3.3), v(-6.44, 2.94, 2.3)}, CYAN, 291, false));
    }

    private static Vec3[] frame(double x0, double y0, double x1, double y1, double z) {
        return new Vec3[] {v(x0, y0, z), v(x1, y0, z), v(x1, y1, z), v(x0, y1, z), v(x0, y0, z)};
    }

    /** Letters of a few straight strokes: points on a grid 2 wide and 4 high, a stroke lifted at each space. */
    private static String strokes(char c) {
        return switch (c) {
            case 'A' -> "00 03 14 23 20|02 22";
            case 'C' -> "23 14 03 01 10 21";
            case 'D' -> "00 04 14 23 21 10 00";
            case 'E' -> "24 04 00 20|02 12";
            case 'G' -> "23 14 03 01 10 21 22 12";
            case 'M' -> "00 04 12 24 20";
            case 'I' -> "10 14";
            case 'L' -> "04 00 20";
            case 'N' -> "00 04 20 24";
            case 'O' -> "10 01 03 14 23 21 10";
            case 'P' -> "00 04 14 23 12 02";
            case 'R' -> "00 04 14 23 12 02|12 20";
            case 'S' -> "23 14 03 12 21 10 01";
            case 'T' -> "10 14|04 24";
            case 'U' -> "04 01 10 21 24";
            case '+' -> "11 13|02 22";
            default -> "";
        };
    }

    /** {@code mid}: the middle of its lower edge. {@code way}: 1 if it is read by somebody looking to -z. */
    private void word(String s, Vec3 mid, int way, float high, float wide, float gap, float[] color, int until, int each, boolean last) {
        double all = s.length() * (wide + gap) - gap, x = -all / 2;
        for (int i = 0; i < s.length(); i++, x += wide + gap) {
            for (String line : strokes(s.charAt(i)).split("\\|")) {
                if (line.isEmpty()) continue;
                String[] at = line.split(" ");
                Vec3[] p = new Vec3[at.length];
                for (int k = 0; k < at.length; k++) p[k] = mid.add(way * (x + (at[k].charAt(0) - '0') / 2.0 * wide), (at[k].charAt(1) - '0') / 4.0 * high, 0);
                tubes.add(new Tube(p, color, until + i * each, last));
            }
        }
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static float noise(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    /** Time as the weather has it: it stands still while nobody breathes. */
    private static float weather(float t) {
        return t < HUSH ? t : t < SHOT ? HUSH + 0.06f * (t - HUSH) : t - (SHOT - HUSH) * 0.94f;
    }

    /** Whether the storm is over. */
    private static boolean calm(float t) {
        return t >= WHITE;
    }

    /** Whether one sees it from a long way off. */
    private static boolean afar(float t) {
        return t >= FAR && t < WHITE;
    }

    // ---------------------------------------------------------------- them

    @Override
    ItemStack holding(float t) {
        return t >= HELD ? new ItemStack(Keepsakes.of(Thought.RYU)) : ItemStack.EMPTY;
    }

    /** Up it springs. */
    @Override
    float hair(float t) {
        return t < POMF ? 0 : 1 - (float) Math.exp(-(t - POMF) / 4) * Mth.cos((t - POMF) * 0.75f);
    }

    @Override
    List<Person> people() {
        return List.of();
    }

    @Override
    long hour(float t) {
        return calm(t) ? 23600 : 12300;
    }

    @Override
    Sky sky(float t) {
        return calm(t) ? new Sky(0xFFDDB8, 0x7FB4E6, 0xFFEBD0, 0.75f) : new Sky(0x6A8790, 0x33475A, 0xCFE6F0, 0.72f);
    }

    // ---------------------------------------------------------------- drawn

    private static void at(PoseStack ps, Vec3 cam, Stage s, Vec3 where) {
        Vec3 w = s.at(where);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
    }

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Vec3 eye = s.local(cam);
        FACE.rotationY((float) Math.toRadians(s.yaw())).mul(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        at(ps, cam, s, Vec3.ZERO);
        try {
            if (afar(t)) {
                fromAfar(c, ps, eye, t);
                return;
            }
            weatherWall(c, ps, eye, t);
            c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> sea(p, b, weather(t), calm(t) ? 0.16f : 1, calm(t), 0));
            if (!calm(t) && t > RISE) wave(c, ps, t);
            neon(c, ps, eye, t);
            things(c, ps, eye, level, s, t);
            jar(c, ps, eye, level, s, t);
            power(c, ps, eye, t);
            if (!calm(t)) rain(c, ps, eye, t);
            else spray(c, ps, eye, t);
        } finally {
            ps.popPose();
        }
        falling(c, ps, cam, level, s, t);
        if (t < HELD && t >= 0) comb(c, ps, cam, level, s, t);
    }

    // ---- what is all round

    private static void quad(PoseStack.Pose p, VertexConsumer b, Vec3 a, Vec3 d, Vec3 e, Vec3 f, float r, float g, float bl, float al) {
        b.addVertex(p, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, al);
        b.addVertex(p, (float) d.x, (float) d.y, (float) d.z).setColor(r, g, bl, al);
        b.addVertex(p, (float) e.x, (float) e.y, (float) e.z).setColor(r, g, bl, al);
        b.addVertex(p, (float) f.x, (float) f.y, (float) f.z).setColor(r, g, bl, al);
    }

    /** What the sky is in one direction ({@code up}: how steeply, -1..1; {@code a}: which way round). */
    private static float[] sky(float a, float up, float t, boolean calm) {
        if (calm) {
            // The sun has only just come up, straight out from the end of the pier.
            float off = Mth.wrapDegrees((float) Math.toDegrees(a) - 90) / 57.3f, near = (float) Math.exp(-(off * off * 2.2f + Math.max(0, up - 0.1f) * Math.max(0, up - 0.1f) * 9));
            if (up < 0) return new float[] {0.38f + 0.34f * near, 0.60f + 0.10f * near, 0.71f - 0.12f * near};
            float k = smooth(up / 0.34f), k2 = smooth((up - 0.22f) / 0.6f), warm = 0.10f * near;
            // A few long low clouds, lit from under.
            float bank = Mth.sin(a * 2.3f + up * 31) + 0.6f * Mth.sin(a * 5.1f - up * 17 + 2), cloud = up > 0.10f && up < 0.62f ? 0.09f * smooth((bank - 0.75f) / 0.5f) : 0;
            float r = Mth.lerp(k2, Mth.lerp(k, 1.00f, 0.90f), 0.46f), g = Mth.lerp(k2, Mth.lerp(k, 0.76f, 0.80f), 0.68f), bl = Mth.lerp(k2, Mth.lerp(k, 0.58f, 0.84f), 0.92f);
            return new float[] {Math.min(1, r + warm + cloud), Math.min(1, g + warm * 0.8f + cloud * 0.8f), Math.min(1, bl + cloud * 0.6f)};
        }
        // Banks of it, one behind the other, going round.
        float w = weather(t), roll = Mth.sin(a * 3 + up * 5 + w * 0.012f) + 0.7f * Mth.sin(a * 7 - up * 9 - w * 0.02f) + 0.5f * Mth.sin(a * 13 + up * 17 + w * 0.031f);
        float k = 0.86f + 0.09f * roll + 0.10f * (noise((int) Math.floor(a * 11.5f), (int) Math.floor(up * 14), (int) (w / 26)) - 0.5f);
        float h = smooth((up + 0.1f) / 0.9f), sheet = sheet(t);
        return new float[] {Math.min(1, Mth.lerp(h, 0.46f, 0.20f) * k + 0.45f * sheet), Math.min(1, Mth.lerp(h, 0.60f, 0.29f) * k + 0.5f * sheet), Math.min(1, Mth.lerp(h, 0.65f, 0.38f) * k + 0.5f * sheet)};
    }

    /** Light somewhere up in it, now and then: never a bolt, only the clouds from inside. */
    private static float sheet(float t) {
        float s = 0;
        for (int at : new int[] {28, 131, 246, 398, 486, 566, 668}) if (t >= at && t < at + 16) s = Math.max(s, (1 - (t - at) / 16) * ((t - at) % 5 < 3 ? 0.6f : 0.25f));
        return s;
    }

    /** The weather, shut like a wall round the place (and when it has gone, the sky it had hidden). It hides what land there is. */
    private static void weatherWall(SubmitNodeCollector c, PoseStack ps, Vec3 eye, float t) {
        boolean calm = calm(t);
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> {
            int n = 96;
            float line = (float) eye.y;
            float[] rows = new float[24];
            for (int i = 0; i < 6; i++) rows[i] = Mth.lerp(i / 5f, -6, line - 0.02f);
            for (int i = 0; i < 18; i++) rows[6 + i] = line + 0.0f + 34 * (float) Math.pow(i / 17f, 1.5);
            for (int j = 0; j < 23; j++) for (int i = 0; i < n; i++) {
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
                Vec3 q0 = wall(a0, rows[j], line), q1 = wall(a1, rows[j], line), q2 = wall(a1, rows[j + 1], line), q3 = wall(a0, rows[j + 1], line);
                Vec3 to = q0.add(q2).scale(0.5).subtract(eye);
                float up = (float) (to.y / to.length()), a = (float) Math.atan2(to.z, to.x);
                float[] k = sky(a, j < 5 ? Math.min(up, -0.001f) : Math.max(up, 0), t, calm);
                quad(p, b, q0, q1, q2, q3, k[0], k[1], k[2], 1);
            }
            float[] k = sky(1, 1, t, calm);
            quad(p, b, v(-20, line + 32.5, -17), v(20, line + 32.5, -17), v(20, line + 32.5, 23), v(-20, line + 32.5, 23), k[0], k[1], k[2], 1);
        });
        if (!calm) return;
        // The sun, low.
        ps.pushPose();
        ps.translate(1.2, eye.y + 2.1, MIDDLE.z + FAR_OFF - 5);
        Quaternionf face = new Quaternionf(FACE);
        Glow.halo(c, ps, face, 1.15f, 1f, 0.97f, 0.88f, 1f);
        Glow.halo(c, ps, face, 1.0f, 1f, 0.97f, 0.88f, 1f);
        Glow.halo(c, ps, face, 4.6f, 1f, 0.80f, 0.55f, 0.36f);
        ps.popPose();
    }

    /** It leans in overhead. */
    private static Vec3 wall(double a, float y, float line) {
        double r = FAR_OFF * Math.sqrt(Math.max(0.02, 1 - Math.pow(Math.max(0, y - line - 3) / 32, 2.4)));
        return new Vec3(r * Math.cos(a), y, MIDDLE.z + r * Math.sin(a));
    }

    private static float swell(float x, float z, float w, float much) {
        return much * (0.40f * Mth.sin(0.36f * x + 0.30f * z - 0.085f * w) + 0.30f * Mth.sin(-0.28f * x + 0.62f * z - 0.12f * w) + 0.17f * Mth.sin(1.15f * x + 0.8f * z - 0.17f * w));
    }

    /** The sea, a cell at a time, the way everything is here; {@code afar} (0, 1): from a long way off, round the origin. */
    private static void sea(PoseStack.Pose p, VertexConsumer b, float w, float much, boolean calm, int afar) {
        int R = 28;
        w = Mth.floor(w / 2) * 2;
        for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) {
            if (x * x + z * z > R * R) continue;
            float cx = x, cz = z + (afar > 0 ? 0 : 3), y0 = swell(cx, cz, w, much), y1 = swell(cx, cz + 1, w, much), y2 = swell(cx + 1, cz + 1, w, much), y3 = swell(cx + 1, cz, w, much);
            float mid = (y0 + y1 + y2 + y3) / 4, slope = (y2 + y1 - y0 - y3) * 0.5f, n = noise(x, z, 3);
            float r, g, bl;
            if (calm) {
                float path = (float) Math.exp(-(cx - 1) * (cx - 1) * 0.045f) * (noise(x, z, (int) (w / 6)) > 0.45f ? 1 : 0.35f), k = 0.95f + 0.7f * mid + 0.05f * n;
                r = 0.20f * k + 0.52f * path;
                g = 0.52f * k + 0.24f * path;
                bl = 0.62f * k - 0.02f * path;
            } else {
                float k = 0.86f + 0.30f * mid / much - 0.40f * slope + 0.10f * n;
                r = 0.13f * k;
                g = 0.34f * k;
                bl = 0.40f * k;
                float foam = mid / much - 0.36f - 0.35f * noise(x, z, (int) (w / 14));
                if (foam > 0) {
                    float f = Math.min(0.75f, 0.35f + foam * 2);
                    r = Mth.lerp(f, r, 0.80f);
                    g = Mth.lerp(f, g, 0.90f);
                    bl = Mth.lerp(f, bl, 0.92f);
                }
            }
            float o = afar > 0 ? 0 : SEA;
            quad(p, b, v(cx, o + y0, cz), v(cx, o + y1, cz + 1), v(cx + 1, o + y2, cz + 1), v(cx + 1, o + y3, cz), Math.min(1, r), Math.min(1, g), Math.min(1, bl), 1);
        }
    }

    /** How high it stands, how far over it leans, how near it is. */
    private static float high(float t) {
        return 0.8f + 16.5f * smooth((t - RISE) / (STANDS - RISE)) + 0.8f * smooth((t - STANDS) / 60);
    }

    private static float lean(float t) {
        return smooth((t - 560) / 190);
    }

    /** Its face, from the foot of it (0) to the crest (0.8) and out over the lip (1): how far this side of the middle, and how high. */
    private static float[] face(float k, float H, float over) {
        if (k <= 0.8f) {
            float u = k / 0.8f, i = 1 - u;
            float z = i * i * i * -8.5f + 3 * i * i * u * 1.2f + 3 * i * u * u * 2.6f + u * u * u * (0.6f - 2.2f * over);
            float y = i * i * i * 0 + 3 * i * i * u * 0.04f * H + 3 * i * u * u * 0.62f * H + u * u * u * H;
            return new float[] {z, y};
        }
        float u = (k - 0.8f) / 0.2f;
        return new float[] {0.6f - 2.2f * over - (1.2f + 4.2f * over) * u, H * (1 + 0.035f * Mth.sin(u * 2.2f)) - 3.4f * over * u * u};
    }

    /** The wave. {@code hole}: how wide it has been put through, round {@code at}. */
    private static void waveFace(PoseStack.Pose p, VertexConsumer b, float w, float H, float over, float z0, float hole, Vec3 at, float half, float bend, boolean back) {
        int nx = 60, nk = 30;
        Vec3[][] q = new Vec3[nx + 1][nk + 1];
        float step = 2 * half / nx;
        for (int i = 0; i <= nx; i++) {
            float x = -half + step * i, h = H * (1 + 0.07f * Mth.sin(x * 0.21f + w * 0.013f) + 0.035f * Mth.sin(x * 0.53f - w * 0.021f)) * (1 - 0.30f * (x / half) * (x / half));
            for (int j = 0; j <= nk; j++) {
                float k = j / (float) nk;
                float[] f = face(k, h, over);
                float rag = k > 0.8f ? 0.55f * (noise(i, (int) (w / 5), 9) - 0.5f) * (k - 0.8f) * 5 : 0, lump = 0.22f * Mth.sin(x * 0.9f + k * 19 - w * 0.10f) * (k < 0.05f ? 0 : 1);
                q[i][j] = v(x, SEA + f[1] + rag, z0 + f[0] + lump - bend * x * x);
                if (hole > 0) {
                    double dx = q[i][j].x - at.x, dy = q[i][j].y - at.y, d = Math.sqrt(dx * dx + dy * dy) + 1e-3, out = Math.sqrt(d * d + hole * hole);
                    q[i][j] = v(at.x + dx / d * out, at.y + dy / d * out, q[i][j].z + 2.2 * hole / (1 + d));
                }
            }
        }
        for (int i = 0; i < nx; i++) for (int j = 0; j < nk; j++) {
            Vec3 a = q[i][j], d = q[i + 1][j], e = q[i + 1][j + 1], f = q[i][j + 1];
            if (hole > 0.1f && (a.distanceTo(e) > step * 1.6 + hole * 0.55 || d.distanceTo(f) > step * 1.6 + hole * 0.55)) continue;
            float k = (j + 0.5f) / nk, n = noise(i, j - (int) (w * 0.30f), 1), m = noise(i, (j - (int) (w * 0.22f)) / 4, 2);
            // Deep at the foot; higher up the light comes through it.
            float g0 = smooth(k / 0.8f), r = Mth.lerp(g0, 0.05f, 0.22f), g = Mth.lerp(g0, 0.21f, 0.60f), bl = Mth.lerp(g0, 0.28f, 0.62f);
            if (k > 0.58f && k < 0.86f) {
                float th = 0.5f * (1 - Math.abs(k - 0.72f) / 0.14f);
                r += 0.20f * th;
                g += 0.36f * th;
                bl += 0.32f * th;
            }
            float shade = 0.88f + 0.20f * n;
            // (It is drawn up in long threads, and it is white where it is coming apart.)
            float foam = k > 0.80f ? 0.42f + 0.6f * (k - 0.80f) * 5 * n + 0.25f * m : m > 0.82f ? 0.15f : k < 0.09f ? 0.22f * n : 0;
            if (hole > 0.1f && Math.hypot(a.x - at.x, a.y - at.y) < hole * 1.22) foam = Math.max(foam, 0.55f + 0.35f * n);
            foam = Math.min(0.95f, foam);
            quad(p, b, a, d, e, f, Math.min(1, Mth.lerp(foam, r * shade, 0.88f)), Math.min(1, Mth.lerp(foam, g * shade, 0.95f)), Math.min(1, Mth.lerp(foam, bl * shade, 0.97f)), 1);
        }
        if (!back) return;
        for (int i = 0; i < nx; i++) {
            Vec3 a = q[i][24], d = q[i + 1][24];
            quad(p, b, a, d, v(d.x, SEA, z0 + 13), v(a.x, SEA, z0 + 13), 0.10f, 0.30f, 0.36f, 1);
        }
    }

    private static float standsAt(float t) {
        return 25.5f - 3.5f * smooth((t - RISE) / (HUSH - RISE));
    }

    private void wave(SubmitNodeCollector c, PoseStack ps, float t) {
        float w = weather(t), z0 = standsAt(t), hole = t < SHOT + 3 ? 0 : 6.5f * (1 - (float) Math.exp(-(t - SHOT - 3) / 9));
        Vec3 at = MUZZLE.add(AIM.scale((z0 - MUZZLE.z) / AIM.z));
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> waveFace(p, b, w, high(t), lean(t), z0, hole, at, 25, 0.022f, false));
        if (t < 500) return;
        // Spindrift off the top of it.
        float H = high(t);
        c.order(2).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.2f, 1f);
            Random r = new Random(31);
            for (int i = 0; i < 90; i++) {
                float x = -24 + 48 * r.nextFloat(), k = (w * (0.012f + 0.014f * r.nextFloat()) + r.nextFloat()) % 1, sz = 0.05f + 0.10f * r.nextFloat();
                double y = SEA + H * (1 - 0.30 * (x / 27) * (x / 27)) + 0.3 - 5 * k * k, z = z0 - 0.022 * x * x - 3.4 - 6.5 * lean(t) * k - 3 * k;
                float al = 0.42f * (1 - k);
                quadBoth(p, b, v(x - sz, y - sz, z), v(x + sz, y - sz, z), v(x + sz, y + sz * 1.6, z), v(x - sz, y + sz * 1.6, z), 0.8f, 0.92f, 1f, al);
            }
        });
    }

    private static void quadBoth(PoseStack.Pose p, VertexConsumer b, Vec3 a, Vec3 d, Vec3 e, Vec3 f, float r, float g, float bl, float al) {
        quad(p, b, a, d, e, f, r, g, bl, al);
        quad(p, b, f, e, d, a, r, g, bl, al);
    }

    private static boolean indoors(double x, double y, double z) {
        return Math.abs(x) < 8.6 && Math.abs(z) < 8.6 && y > -1 && y < 6;
    }

    /** Rain, near enough to see: long and slanting; and it hangs where it is when everything does. */
    private static void rain(SubmitNodeCollector c, PoseStack ps, Vec3 eye, float t) {
        float w = weather(t), hush = smooth((t - HUSH) / 6) * (1 - smooth((t - SHOT) / 2)), len = Mth.lerp(hush, 0.85f, 0.07f);
        double side = 0.30, dx = eye.x, dz = eye.z;
        c.order(3).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.2f, 1f);
            Random r = new Random(77);
            for (int i = 0; i < 420; i++) {
                double x = r.nextDouble() * 22, z = r.nextDouble() * 22, y = r.nextDouble() * 15, speed = 0.62 + 0.25 * r.nextDouble();
                y = Mth.positiveModulo(y - w * speed, 15);
                x = Mth.positiveModulo(x - side * (15 - y) - dx + 11, 22) - 11 + dx;
                z = Mth.positiveModulo(z - dz + 11, 22) - 11 + dz;
                y += eye.y - 6;
                if (y < SEA || indoors(x, y, z) || Math.hypot(x - dx, z - dz) < 0.9) continue;
                Vec3 lo = v(x, y, z), up = v(side * len, len, 0), out = v(-(z - dz), 0, x - dx).normalize().scale(hush > 0.5f ? 0.022 : 0.010);
                float al = 0.20f + 0.25f * hush;
                quadBoth(p, b, lo.subtract(out), lo.add(out), lo.add(up).add(out), lo.add(up).subtract(out), 0.75f, 0.90f, 1f, al);
            }
        });
    }

    /** What is left of a wave, coming down in the sun. */
    private static void spray(SubmitNodeCollector c, PoseStack ps, Vec3 eye, float t) {
        float k = 1 - smooth((t - WHITE - 60) / 90);
        if (k <= 0) return;
        c.order(3).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.2f, 1f);
            Random r = new Random(78);
            for (int i = 0; i < 300 * k; i++) {
                double x = eye.x - 11 + r.nextDouble() * 22, z = eye.z - 11 + r.nextDouble() * 22, y = Mth.positiveModulo(r.nextDouble() * 12 - t * (0.10 + 0.08 * r.nextDouble()), 12) + eye.y - 5;
                if (indoors(x, y, z) || Math.hypot(x - eye.x, z - eye.z) < 1) continue;
                Vec3 out = v(-(z - eye.z), 0, x - eye.x).normalize().scale(0.016);
                Vec3 lo = v(x, y, z), up = v(0, 0.13, 0);
                quadBoth(p, b, lo.subtract(out), lo.add(out), lo.add(up).add(out), lo.add(up).subtract(out), 1f, 0.92f, 0.75f, 0.55f * k);
            }
        });
    }

    // ---- the neon

    /** How bright a tube burns: too bright from the first; then far too bright; then not at all. The last one comes back. */
    private static float burns(Tube u, float t, int i) {
        if (u.last && t >= LAST) {
            float k = t - LAST;
            if (k < 26) return Mth.sin(k * 1.9f) + Mth.sin(k * 3.1f) > 0.2f ? 0.55f : 0.08f;
            return 0.62f + 0.04f * Mth.sin(t * 0.11f);
        }
        if (t >= u.until) return 0;
        float left = u.until - t, up = left < 14 && !u.last ? 1 + 0.9f * (1 - left / 14) : 1;
        float dip = Mth.sin(t * 0.7f + i * 2.3f) + Mth.sin(t * 1.9f + i) > 1.72f ? 0.55f : 1;
        return (1.12f + 0.16f * Mth.sin(t * 2.6f + i * 1.7f)) * up * dip;
    }

    private void neon(SubmitNodeCollector c, PoseStack ps, Vec3 eye, float t) {
        Vector3f cam = eye.toVector3f();
        for (int i = 0; i < tubes.size(); i++) {
            Tube u = tubes.get(i);
            // (The posts of those along the pier stand by themselves; the ones that hung on it went with it.)
            float k = burns(u, t, i / 2);
            int which = i;
            float[] col = u.color;
            c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> {
                float w = Math.min(1, k);
                float r = k > 0 ? Mth.lerp(0.35f + 0.5f * w, col[0], 1) : 0.30f, g = k > 0 ? Mth.lerp(0.35f + 0.5f * w, col[1], 1) : 0.31f, bl = k > 0 ? Mth.lerp(0.35f + 0.5f * w, col[2], 1) : 0.34f;
                for (int j = 0; j + 1 < u.pts.length; j++) {
                    // (Where it broke, there is none of it left.)
                    if (k <= 0 && !u.last && noise(which, j, 7) > 0.62f) continue;
                    rod(p, b, u.pts[j], u.pts[j + 1], 0.026f, r, g, bl);
                }
            });
            if (k > 0 && dev.rick.jjk.client.fx.Voxels.on()) {
                // (Flat, in small squares, and behind the tube: cubes round it would be all one sees of a letter.)
                float al = Math.min(1, 0.5f * k);
                c.order(3).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
                    var b = Pixels.of(soft, 0.06f, 0.55f);
                    for (int j = 0; j + 1 < u.pts.length; j++) {
                        Vec3 from = u.pts[j], to = u.pts[j + 1], side = to.subtract(from).cross(from.subtract(eye));
                        if (side.lengthSqr() < 1e-8) continue;
                        side = side.normalize().scale(0.18);
                        for (int z = -1; z < 2; z += 2) {
                            Vec3 o1 = from.add(side.scale(z)), o2 = to.add(side.scale(z));
                            b.addVertex(p, (float) from.x, (float) from.y, (float) from.z).setColor(col[0], col[1], col[2], al);
                            b.addVertex(p, (float) to.x, (float) to.y, (float) to.z).setColor(col[0], col[1], col[2], al);
                            b.addVertex(p, (float) o2.x, (float) o2.y, (float) o2.z).setColor(col[0], col[1], col[2], 0);
                            b.addVertex(p, (float) o1.x, (float) o1.y, (float) o1.z).setColor(col[0], col[1], col[2], 0);
                        }
                    }
                });
            } else if (k > 0) {
                Vector3f[] q = new Vector3f[u.pts.length];
                for (int j = 0; j < q.length; j++) q[j] = u.pts[j].toVector3f();
                Glow.strip(c, ps, q, 0.13f, col[0], col[1], col[2], Math.min(1, 0.75f * k), cam);
                Glow.strip(c, ps, q, 0.42f, col[0], col[1], col[2], 0.20f * k, cam);
            }
            if (u.last || t < u.until || t > u.until + 34) continue;
            burst(c, ps, eye, u, i, t - u.until);
        }
    }

    /** A square rod between two points, standing in the open. */
    private static void rod(PoseStack.Pose p, VertexConsumer b, Vec3 a, Vec3 d, float h, float r, float g, float bl) {
        Vec3 n = d.subtract(a).normalize(), u = Math.abs(n.y) > 0.9 ? v(1, 0, 0) : v(0, 1, 0), s = n.cross(u).normalize().scale(h), o = s.cross(n).normalize().scale(h);
        Vec3[] k = {s.add(o), s.subtract(o), s.scale(-1).subtract(o), o.subtract(s)};
        for (int i = 0; i < 4; i++) quad(p, b, a.add(k[i]), d.add(k[i]), d.add(k[(i + 1) % 4]), a.add(k[(i + 1) % 4]), r, g, bl, 1);
    }

    /** One goes: a flash the length of it, and what was in it, out over the floor. */
    private static void burst(SubmitNodeCollector c, PoseStack ps, Vec3 eye, Tube u, int seed, float k) {
        Vec3 mid = u.along(0.5f);
        if (k < 7) {
            ps.pushPose();
            ps.translate(mid.x, mid.y, mid.z);
            Quaternionf face = new Quaternionf(FACE);
            float f = (1 - k / 7) * (1 - k / 7);
            Glow.halo(c, ps, face, 1.6f, u.color[0], u.color[1], u.color[2], 0.8f * f);
            Glow.halo(c, ps, face, 0.6f, 1, 1, 1, 0.9f * f);
            ps.popPose();
        }
        // (A few, for a letter; a lot, for a whole tube.)
        double len = u.pts[0].distanceTo(u.pts[u.pts.length - 1]);
        int n = len > 1.5 ? 34 : 12;
        c.order(3).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.2f, 1f);
            Random r = new Random(seed * 77L + 5);
            for (int i = 0; i < n; i++) {
                Vec3 from = u.along(r.nextFloat());
                double vx = r.nextGaussian() * 0.095, vy = 0.03 + r.nextGaussian() * 0.075, vz = r.nextGaussian() * 0.095, floor = indoors(from.x, 0, from.z) && from.y < 4 ? 0.02 : SEA + 0.3;
                float life = 14 + 20 * r.nextFloat();
                if (k > life) continue;
                Vec3 now = flies(from, vx, vy, vz, floor, k), was = flies(from, vx, vy, vz, floor, Math.max(0, k - 1.3f));
                float al = 1 - k / life, hot = Mth.clamp(1 - k / 9, 0, 1);
                streak(p, b, was, now, eye, 0.013f, Mth.lerp(hot, 1f, 1f), Mth.lerp(hot, 0.62f, 1f), Mth.lerp(hot, 0.28f, 1f), al);
            }
        });
    }

    private static Vec3 flies(Vec3 from, double vx, double vy, double vz, double floor, float k) {
        double g = 0.022, y = from.y + vy * k - 0.5 * g * k * k;
        if (y >= floor) return v(from.x + vx * k, y, from.z + vz * k);
        // It hops once.
        double hit = (vy + Math.sqrt(vy * vy + 2 * g * (from.y - floor))) / g, up = Math.abs(vy - g * hit) * 0.42, l = k - hit;
        return v(from.x + vx * (hit + l * 0.6), Math.max(floor, floor + up * l - 0.5 * g * l * l), from.z + vz * (hit + l * 0.6));
    }

    private static void streak(PoseStack.Pose p, VertexConsumer b, Vec3 a, Vec3 d, Vec3 eye, float half, float r, float g, float bl, float al) {
        Vec3 n = d.subtract(a);
        if (n.lengthSqr() < 1e-8) return;
        Vec3 o = n.cross(a.subtract(eye)).normalize().scale(half);
        quadBoth(p, b, a, d.subtract(o), d.add(n.normalize().scale(half * 1.5)), d.add(o), r, g, bl, al);
    }

    // ---- the things

    private static void put(SubmitNodeCollector c, PoseStack ps, String part, Vec3 where, float turn, int light) {
        ps.pushPose();
        ps.translate(where.x, where.y, where.z);
        ps.rotate(new Quaternionf().rotationY(turn));
        boolean cubes = dev.rick.jjk.client.fx.Voxels.on();
        c.submitCustomGeometry(ps, cubes ? CUBES : THINGS, (p, b) -> SceneMesh.get(cubes ? "voxel_diner" : "diner").put(p, b, part, SceneMesh.OUT, 0, false, 99, i -> light));
        ps.popPose();
    }

    private static int lit(ClientLevel level, Stage s, Vec3 where) {
        return LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.at(where)));
    }

    private static void things(SubmitNodeCollector c, PoseStack ps, Vec3 eye, ClientLevel level, Stage s, float t) {
        int in = lit(level, s, v(0, 1.5, 0)), out = lit(level, s, v(0, 2.5, 12));
        put(c, ps, "table", SET, 0, out);
        put(c, ps, "setting", SET, 0, out);
        // (Somebody was sitting in it: it still turns a little.)
        float turned = chairTurn(t);
        put(c, ps, "chair", chair(t), turned, in);
        if (t >= SCOOP + 5 && t < POMF + 10) put(c, ps, "clamp", chair(t), turned, in);
        float down = smooth((t - DRYER) / 9) * (1 - smooth((t - POMF + 1) / 5));
        if (down > 0.01f) {
            Vec3 hood = v(0.01 * Mth.sin(t * 3) * (t > ZAP && t < POMF ? 1 : 0), Mth.lerp(down, 4.3, 1.66), CHAIR_Z - 0.05);
            put(c, ps, "dryer", hood, 0, in);
            if (t >= ZAP && t < POMF) dryer(c, ps, eye, hood, t);
        }
        for (int z = -3; z <= 3; z += 2) put(c, ps, "stool", v(1.35, 0, z), 0, in);
        for (int e = -1; e <= 1; e += 2) {
            Vec3 pole = v(-2, 1.1, e * 7.72);
            put(c, ps, "caps", pole, 0, LightCoordsUtil.FULL_BRIGHT);
            put(c, ps, "pole", pole, t < 420 ? -t * 0.09f : -37.8f, LightCoordsUtil.FULL_BRIGHT);
        }
    }

    /** The barber's chair. It stood there for years; then it comes round behind them, has them, and lets them go. */
    private static Vec3 chair(float t) {
        Vec3 home = v(-4, 0, 0);
        if (t < SCOOP) {
            float k = Mth.clamp((t - CHAIR) / (SCOOP - CHAIR), 0, 1), j = 1 - k * k, i = k * k;
            return home.scale(j * j).add(v(-4.4, 0, -7.0).scale(2 * i * j)).add(v(0, 0, -4.45).scale(i * i));
        }
        if (t < THROW) return v(0, 0, SCRIPT.hero(t).z);
        return v(0, 0, CHAIR_Z).lerp(home, smooth((t - THROW - 2) / 22));
    }

    private static float chairTurn(float t) {
        float home = -(float) Math.PI / 2;
        if (t < SCOOP) return Mth.lerp(smooth((t - CHAIR) / (SCOOP - CHAIR)), home + 0.25f * Mth.sin(t * 0.02f) * (1 - smooth((t - CHAIR + 8) / 8)), 0);
        if (t < THROW) return -(float) Math.toRadians(spin(t));
        return home * smooth((t - THROW - 2) / 22);
    }

    /** All that the neon had, through a hair dryer. */
    private static void dryer(SubmitNodeCollector c, PoseStack ps, Vec3 eye, Vec3 hood, float t) {
        float k = 0.65f + 0.35f * Mth.sin(t * 2.7f);
        ps.pushPose();
        ps.translate(hood.x, hood.y, hood.z);
        Glow.halo(c, ps, new Quaternionf(FACE), 0.95f, POWER[0], POWER[1], POWER[2], 0.55f * k);
        ps.popPose();
        Vector3f cam = eye.toVector3f();
        for (int i = 0; i < 3; i++) {
            Vector3f[] q = new Vector3f[14];
            for (int j = 0; j < 14; j++) {
                double a = j / 13.0 * Math.PI * 2 + i * 2 + t * 0.9, rad = 0.44 + 0.05 * noise(i, j, (int) t);
                q[j] = hood.add(rad * Math.cos(a), 0.06 + 0.17 * i + 0.05 * noise(j, i, (int) t), rad * Math.sin(a)).toVector3f();
            }
            Glow.strip(c, ps, q, 0.022f, 0.85f, 0.97f, 1f, k, cam);
            Glow.strip(c, ps, q, 0.12f, POWER[0], POWER[1], POWER[2], 0.4f * k, cam);
        }
        c.order(3).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.2f, 1f);
            for (int i = 0; i < 46; i++) {
                Random r = new Random(4000 + i);
                float born = ZAP + 20 * r.nextFloat(), l = t - born;
                if (l < 0 || l > 13) continue;
                double a = r.nextDouble() * 6.283, s = 0.05 + 0.07 * r.nextDouble();
                Vec3 from = hood.add(0.40 * Math.cos(a), 0, 0.40 * Math.sin(a));
                double vx = Math.cos(a) * s, vz = Math.sin(a) * s, vy = 0.02 + 0.06 * r.nextDouble();
                streak(p, b, flies(from, vx, vy, vz, 0.02, Math.max(0, l - 1.3f)), flies(from, vx, vy, vz, 0.02, l), eye, 0.012f, 1f, 0.78f, 0.42f, 1 - l / 13);
            }
        });
    }

    /** Where the lid is: down, coming round under a hand, up, and laid by. (The hand's own way: tools/gen_sanctum_anims.py prints it.) */
    private static final double[][] LID = {{TURNED, 2.0, 1.285, 12.98}, {TURNED + 6, 2.11, 1.42, 12.90}, {OFF - 2, 2.24, 1.14, 12.92}, {OFF, 2.31, 0.875, 12.90}};

    private static Vec3 lid(float t) {
        for (int i = 0; i + 1 < LID.length; i++) if (t < LID[i + 1][0]) {
            double k = Mth.clamp((t - LID[i][0]) / (LID[i + 1][0] - LID[i][0]), 0, 1);
            return v(Mth.lerp(k, LID[i][1], LID[i + 1][1]), Mth.lerp(k, LID[i][2], LID[i + 1][2]), Mth.lerp(k, LID[i][3], LID[i + 1][3]));
        }
        return v(LID[3][1], LID[3][2], LID[3][3]);
    }

    private static void jar(SubmitNodeCollector c, PoseStack ps, Vec3 eye, ClientLevel level, Stage s, float t) {
        int out = lit(level, s, v(0, 2.5, 12));
        put(c, ps, "jar", JAR, 0, out);
        // (It rattles, as long as there is anything in it that wants out.)
        float shake = t < HUSH ? 0.004f * Mth.sin(t * 2.9f) : 0, round = 2.6f * smooth((t - TOUCH) / (TURNED - TOUCH));
        put(c, ps, "lid", lid(t).add(shake, 0.018 * smooth((t - TOUCH) / (TURNED - TOUCH)), 0), -round, out);
        Vector3f cam = eye.subtract(JAR).toVector3f(), n = new Vector3f(0, 1, 0), u = new Vector3f(1, 0, 0), w = new Vector3f(0, 0, 1);
        ps.pushPose();
        ps.translate(JAR.x, JAR.y + 0.058, JAR.z);
        // Blue, what it stands in; and the glass round that.
        Glow.tube(c, ps, n, u, w, 0.27f, k -> 0.098, 2, 20, 0.16f, 0.62f, 0.86f, 0.26f, cam, 0.8f, true);
        Glow.tube(c, ps, n, u, w, 0.35f, k -> 0.106, 2, 20, 0.80f, 0.94f, 1f, 0.16f, cam, 0.9f, true);
        if (t < HUSH) {
            float beat = 0.55f + 0.45f * Mth.sin(t * 0.35f);
            Glow.tube(c, ps, n, u, w, 0.35f, k -> 0.12, 2, 16, POWER[0], POWER[1], POWER[2], 0.16f * beat + 0.08f, cam, 0.2f);
            ps.translate(0, 0.17, 0);
            Glow.halo(c, ps, new Quaternionf(FACE), 0.42f, POWER[0], POWER[1], POWER[2], 0.12f + 0.12f * beat);
        }
        ps.popPose();
    }

    private static void comb(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (afar(t)) return;
        ScenePieces.item(c, ps, cam, level, s, new ItemStack(Keepsakes.of(Thought.RYU)), JAR.add(0, 0.235 + (t < HUSH ? 0.006 * Math.sin(t * 0.13) : 0), 0),
                new Quaternionf().rotationY(0.4f + (t < HUSH ? 0.1f * Mth.sin(t * 0.05f) : 0)).rotateZ((float) Math.PI / 4), 0.24f);
    }

    // ---- what was in it

    /** From the jar, down the table, over the boards, and up whoever stands there. */
    private static void power(SubmitNodeCollector c, PoseStack ps, Vec3 eye, float t) {
        Vector3f cam = eye.toVector3f();
        Vec3 me = SCRIPT.hero(t);
        // While there is neon to burn it off: up the wire, over the terrace, to the house.
        if (t < 448) {
            Vec3[] wire = {JAR.add(0, 0.43, 0), v(2.6, 0.05, 12.2), v(3.2, 0.05, 9), v(3.2, 0.6, 7.7), v(3.2, 4.4, 8.4)};
            for (int i = 0; i < 3; i++) {
                float k = (t * 0.018f + i / 3f) % 1;
                Vector3f[] q = new Vector3f[7];
                for (int j = 0; j < 7; j++) q[j] = on(wire, Mth.clamp(k + j * 0.012f, 0, 1)).toVector3f();
                Glow.strip(c, ps, q, 0.07f, POWER[0], POWER[1], POWER[2], 0.9f, cam);
            }
            return;
        }
        if (t > SHOT + 130) return;
        float gone = smooth((t - SHOT) / 40), held = 1 - 0.6f * smooth((t - HUSH) / 10) * (1 - smooth((t - SHOT) / 1));
        // It has nowhere to go: out of the walls, along the boards after them, a dozen of it side by side.
        float reach = Mth.clamp((t - 470) / 56, 0, 1), head = t < OUT ? Mth.lerp(reach, -7, 6) : (float) Math.min(me.z - 0.05, Mth.lerp(Mth.clamp((t - OUT) / (RIGHT + 6 - OUT), 0, 1), 6, 14.15));
        float w = Mth.floor(weather(t) / 2);
        for (int i = 0; i < 11; i++) {
            Random r = new Random(900 + i);
            float lane = (i - 5) * 0.42f, lag = 1.4f * r.nextFloat(), end = head - lag * (1 - smooth((t - LEFT) / 20)), from = Math.max(t < OUT ? -7 : 6.5f, end - 7.5f);
            if (end - from < 0.3f) continue;
            int n = 26;
            Vector3f[] q = new Vector3f[n];
            for (int j = 0; j < n; j++) {
                float k = j / (n - 1f), z = Mth.lerp(k, from, end), into = smooth((z - (float) me.z + 3.2f) / 3.2f);
                // (All of it comes together where they stand.)
                float x = lane * (1 - into * 0.9f) + 0.20f * Mth.sin(z * 2.3f + i * 1.9f + w * 0.9f) * (1 - 0.7f * into) + 0.10f * Mth.sin(z * 6.1f + i + w * 2.3f) * (1 - 0.6f * into);
                q[j] = new Vector3f(x, 0.02f + 0.02f * noise(i, j, (int) w), z);
            }
            float al = 0.95f * (1 - gone) * held;
            Glow.strip(c, ps, q, 0.05f, 0.85f, 0.97f, 1f, al, cam);
            Glow.strip(c, ps, q, 0.24f, POWER[0], POWER[1], POWER[2], 0.42f * al, cam);
        }
        if (t < LEFT + 6) return;
        // Round and up them, from the boards to the hand.
        float up = smooth((t - LEFT - 6) / 50);
        Vec3 palm = t < RAISE ? v(0.12, 1.24, 14.76) : v(0.13, 1.24, 14.76).lerp(TIP, smooth((t - RAISE - 4) / 14));
        for (int i = 0; i < 7; i++) {
            int n = 22;
            Vector3f[] q = new Vector3f[n];
            for (int j = 0; j < n; j++) {
                float k = j / (n - 1f) * up, a = i * 0.9f + k * 5.5f + w * 0.21f, rad = 0.34f - 0.10f * k + 0.05f * noise(i, j, (int) w);
                Vec3 body = v(me.x + rad * Math.cos(a), 0.04 + 1.42 * k, me.z + rad * Math.sin(a));
                q[j] = body.lerp(palm, smooth((k - 0.72f) / 0.28f)).toVector3f();
            }
            float al = 0.8f * (1 - gone) * held;
            Glow.strip(c, ps, q, 0.028f, 0.85f, 0.97f, 1f, al, cam);
            Glow.strip(c, ps, q, 0.15f, POWER[0], POWER[1], POWER[2], 0.35f * al, cam);
        }
        if (t < HAND - 8) return;
        // What it comes to, in the hand: a little; a lot; and, when it is quiet, a point.
        float grow = 0.05f + 0.05f * smooth((t - HAND) / 20) + 0.16f * smooth((t - RAISE) / 40), quiet = smooth((t - HUSH) / 24) * (1 - smooth((t - SHOT) / 1));
        if (t > SHOT + 70) return;
        float rad = Mth.lerp(quiet, grow * (1 + 0.10f * Mth.sin(t * 1.7f)), 0.055f);
        ps.pushPose();
        ps.translate(palm.x, palm.y, palm.z);
        Quaternionf face = new Quaternionf(FACE);
        Glow.orb(c, ps, face, eye.subtract(palm).toVector3f(), rad, POWER, 1.1f);
        ps.popPose();
        if (t < RAISE + 6 || t >= HUSH) return;
        // Everything loose goes to it.
        c.order(3).submitCustomGeometry(ps, Glow.ADDITIVE, (p, soft) -> {
            var b = Pixels.of(soft, 0.2f, 1f);
            Random r = new Random(55);
            for (int i = 0; i < 40; i++) {
                double a = r.nextDouble() * 6.283, e = r.nextDouble() * 2 - 0.6, d = 1.6 + 1.6 * r.nextDouble();
                float k = (t * (0.035f + 0.03f * r.nextFloat()) + r.nextFloat()) % 1, l = 1 - k * k;
                Vec3 dir = v(Math.cos(a) * d, e, Math.sin(a) * d);
                streak(p, b, palm.add(dir.scale(Math.min(1, l + 0.09))), palm.add(dir.scale(l)), eye, 0.012f, 0.75f, 0.95f, 1f, 0.9f * k);
            }
        });
    }

    private static Vec3 on(Vec3[] p, float k) {
        float at = k * (p.length - 1);
        int i = Math.min(p.length - 2, (int) at);
        return p[i].lerp(p[i + 1], at - i);
    }

    // ---- the pier

    /** When the plank at {@code x, z} goes: from the shore on, a few at a time, no two together. */
    private static int goes(int x, int z) {
        return (int) (256 + (z + 20) / 11f * (PLANK - 262) + 9 * noise(x, z, 4) - (z == -9 ? 6 : 0)) + (z == -8 ? 1 : 0);
    }

    private static void falling(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t < 250 || t > PLANK + 60) return;
        for (int z = -20; z <= -9; z++) for (int x = -2; x <= 2; x++) {
            float k = t - goes(x, z);
            if (k < 0 || k > 44) continue;
            BlockState is = SanctumClient.there(level, s, x, -1, z);
            if (is.isAir()) continue;
            Random r = new Random(x * 31L + z * 17L);
            // Up a hand's width as the nails let go, over, and down.
            double y = -0.5 + 0.075 * k - 0.011 * k * k, spin = (0.05 + 0.07 * r.nextDouble()) * k;
            if (y < SEA - 1) continue;
            Quaternionf turn = new Quaternionf().rotationYXZ((float) (0.3 * spin), (float) (spin * (r.nextBoolean() ? 1 : -1)), (float) (spin * 0.6 * (r.nextBoolean() ? 1 : -1)));
            ScenePieces.bit(c, ps, cam, level, s, is, v(x + (r.nextDouble() - 0.5) * 0.03 * k, y, z + (r.nextDouble() - 0.7) * 0.03 * k), turn, 0.98f, BlockPos.containing(s.at(x, 1.5, z)));
        }
    }

    // ---- from a long way off

    /** The whole of it, small: the sea, the wave, a speck of a house; a thread out of it; and the lid coming off the sky. */
    private static void fromAfar(SubmitNodeCollector c, PoseStack ps, Vec3 eye, float t) {
        float k = t - FAR, open = smooth((k - 14) / 48);
        ps.pushPose();
        ps.translate(eye.x, eye.y, eye.z);
        Vec3 house = v(4.2, -1.35, 11.5), out = v(-8.5, 6.2, 4.0).normalize(), hits = house.add(out.scale(9.6));
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> {
            // The sky behind the sky.
            int n = 48;
            for (int j = -4; j < 16; j++) for (int i = 0; i < n; i++) {
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n, e0 = Math.PI / 32 * j, e1 = Math.PI / 32 * (j + 1);
                float[] q = sky((float) a0, (float) Math.sin(e0) * 0.5f, t, false);
                float lift = open * (j < 0 ? 0.15f : 0.55f + 0.45f * j / 16f);
                quad(p, b, ball(a0, e0), ball(a1, e0), ball(a1, e1), ball(a0, e1), Mth.lerp(lift, q[0], 0.92f), Mth.lerp(lift, q[1], 0.98f), Mth.lerp(lift, q[2], 1f), 1);
            }
            // Its underside, and the hole.
            for (int x = -22; x < 22; x++) for (int z = -22; z < 22; z++) {
                double cx = x + 0.5, cz = z + 0.5, d = Math.hypot(cx - hits.x, cz - hits.z), wide = 15 * open * (0.88 + 0.24 * noise(x, z, 6));
                if (d < wide || cx * cx + cz * cz > 470) continue;
                float edge = (float) Math.exp(-(d - wide) / 1.6) * Math.min(1, open * 4 + (k > 10 ? 0.4f : 0)), m = noise(x, z, 11), m2 = noise(x / 3, z / 3, 12);
                double drop = 0.6 * m + 0.7 * m2 - 1.2 * edge;
                float g = 0.62f + 0.24f * m + 0.22f * m2;
                float r0 = Math.min(1, 0.34f * g + 0.75f * edge), g0 = Math.min(1, 0.46f * g + 0.75f * edge), b0 = Math.min(1, 0.54f * g + 0.7f * edge);
                double y = hits.y - drop;
                quad(p, b, v(x, y, z), v(x + 1.02, y, z), v(x + 1.02, y, z + 1.02), v(x, y, z + 1.02), r0, g0, b0, 1);
                for (int f = 0; f < 4; f++) {
                    Vec3 a = v(x + (f == 1 || f == 2 ? 1 : 0), y, z + (f > 1 ? 1 : 0)), e = v(x + (f == 0 || f == 1 ? 1 : 0), y, z + (f == 1 || f == 2 ? 1 : 0));
                    quad(p, b, a, e, e.add(0, 1.3, 0), a.add(0, 1.3, 0), r0 * 0.86f, g0 * 0.86f, b0 * 0.88f, 1);
                }
            }
        });
        // The sea, and the wave on it.
        ps.pushPose();
        ps.translate(0, -1.55, 0);
        ps.scale(0.8f, 0.10f, 0.8f);
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> sea(p, b, t * 0.5f, 1.6f, false, 1));
        ps.popPose();
        ps.pushPose();
        ps.translate(house.x, -1.5, house.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.atan2(out.x, out.z)));
        float size = 0.08f;
        ps.scale(size, size, size);
        double slope = out.y / Math.hypot(out.x, out.z);
        ps.translate(0, -SEA, 0);
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> waveFace(p, b, t * 0.4f, 18 * (1 - 0.35f * smooth((k - 20) / 46)), 1, 24, k < 1 ? 0 : 5.5f + 0.09f * k, v(0, 1.7 + slope * 24, 0), 48, 0.0015f, true));
        // The house, no more than its shape, and one light.
        c.order(-1).submitCustomGeometry(ps, Glow.SOLID, (p, b) -> {
            brick(p, b, -8, -1, -8, 8, 0, 8, 0.36f, 0.40f, 0.44f);
            brick(p, b, -5, -1, 8, 5, 0, 15, 0.30f, 0.27f, 0.25f);
            for (int x : new int[] {-7, 0, 6}) for (int z : new int[] {-7, 0, 6, 13}) if (z < 13 || x == 0) brick(p, b, x, -6, z, x + 1, -1, z + 1, 0.16f, 0.15f, 0.16f);
            brick(p, b, -7, 0, -7, 7, 4, 7, 0.16f, 0.20f, 0.24f);
            brick(p, b, -8, 4, -8, 8, 5, 8, 0.66f, 0.72f, 0.76f);
            brick(p, b, -6, 5, -6, 6, 6, 6, 0.40f, 0.44f, 0.48f);
            brick(p, b, -6.5, 10, -0.5, 6.5, 12, 0.5, 0.12f, 0.14f, 0.17f);
            for (int x = -6; x <= 6; x += 2) brick(p, b, x - 0.5, 6, -0.5, x + 0.5, 10, 0.5, 0.12f, 0.14f, 0.17f);
        });
        ps.popPose();
        // The thread.
        Vec3 from = v(house.x, -1.5 + (1.6 - SEA) * size, house.z).add(out.x * 1.2, 0, out.z * 1.2);
        float len = 22 * Mth.clamp((k + 6) / 12, 0, 1), wide = 0.030f + 0.05f * smooth(k / 20) + 0.9f * smooth((k - 34) / 32) * smooth((k - 34) / 32);
        Vector3f[] q = new Vector3f[20];
        Vec3 dir = out;
        for (int i = 0; i < 20; i++) q[i] = from.add(dir.scale(len * i / 19)).toVector3f();
        Vector3f no = new Vector3f();
        Glow.strip(c, ps, q, wide * 12, POWER[0], POWER[1], POWER[2], 0.22f, no);
        Glow.strip(c, ps, q, wide * 4, POWER[0], POWER[1], POWER[2], 0.65f, no);
        Glow.strip(c, ps, q, wide * 1.7f, 1, 1, 1, 1, no);
        Glow.strip(c, ps, q, wide * 1.2f, 1, 1, 1, 1, no);
        Quaternionf face = new Quaternionf(FACE);
        ps.pushPose();
        ps.translate(from.x, from.y, from.z);
        Glow.halo(c, ps, face, 0.55f + 0.05f * Mth.sin(t * 2), POWER[0], POWER[1], POWER[2], 0.9f);
        Glow.halo(c, ps, face, 0.2f, 1, 1, 1, 1);
        ps.popPose();
        if (k > 5) {
            ps.pushPose();
            ps.translate(hits.x, hits.y - 0.3, hits.z);
            Glow.halo(c, ps, face, 2 + 9 * open, 0.75f, 0.95f, 1f, 0.75f);
            for (int i = 0; i < 3; i++) {
                float g = (k - 6 - i * 13) / 26;
                if (g > 0 && g < 1) Glow.ring(c, ps, 1 + 17 * g, 0.7f * (1 - g) + 0.1f, 0.8f, 0.96f, 1f, 0.7f * (1 - g));
            }
            ps.popPose();
        }
        ps.popPose();
    }

    private static Vec3 ball(double a, double e) {
        return v(23 * Math.cos(a) * Math.cos(e), 23 * Math.sin(e), 23 * Math.sin(a) * Math.cos(e));
    }

    private static void brick(PoseStack.Pose p, VertexConsumer b, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float bl) {
        quad(p, b, v(x0, y1, z0), v(x1, y1, z0), v(x1, y1, z1), v(x0, y1, z1), r * 1.2f, g * 1.2f, bl * 1.2f, 1);
        quad(p, b, v(x0, y0, z0), v(x1, y0, z0), v(x1, y1, z0), v(x0, y1, z0), r, g, bl, 1);
        quad(p, b, v(x0, y0, z1), v(x1, y0, z1), v(x1, y1, z1), v(x0, y1, z1), r, g, bl, 1);
        quad(p, b, v(x0, y0, z0), v(x0, y0, z1), v(x0, y1, z1), v(x0, y1, z0), r * 0.8f, g * 0.8f, bl * 0.8f, 1);
        quad(p, b, v(x1, y0, z0), v(x1, y0, z1), v(x1, y1, z1), v(x1, y1, z0), r * 0.8f, g * 0.8f, bl * 0.8f, 1);
    }

    // ---------------------------------------------------------------- tick by tick

    private static void door(ClientLevel level, Stage s, int z, boolean open) {
        for (int y = 0; y < 2; y++) {
            BlockState is = SanctumClient.there(level, s, 0, y, z);
            if (is.hasProperty(DoorBlock.OPEN)) SanctumClient.set(level, s, 0, y, z, is.setValue(DoorBlock.OPEN, open));
        }
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        var rnd = level.getRandom();
        BlockState air = Blocks.AIR.defaultBlockState();
        if (was < 0) {
            // What is drawn better than it is built.
            for (int y = 0; y < 2; y++) SanctumClient.set(level, s, 2, y, 13, air);
            SanctumClient.set(level, s, -4, 0, 0, air);
            // (What grew over the edge of it does not belong out at sea.)
            for (int x = -26; x <= 26; x++) for (int z = -23; z <= 29; z++) for (int y = 0; y < 24; y++) {
                BlockState is = level.getBlockState(BlockPos.containing(s.at(x, y + 0.5, z)));
                if (is.isAir()) continue;
                if (is.is(BlockTags.LEAVES) || is.is(BlockTags.LOGS) && (Math.abs(x) > 8 || y > 6)) SanctumClient.set(level, s, x, y, z, air);
            }
            for (int z = -3; z <= 3; z += 2) SanctumClient.set(level, s, 1, 0, z, air);
        }
        if (at(was, t, DOOR - 10)) door(level, s, -7, true);
        if (at(was, t, OUT - 16)) door(level, s, 7, true);
        if (at(was, t, POMF)) for (int i = 0; i < 7; i++) {
            Vec3 p = s.at(rnd.nextGaussian() * 0.3, 2.5 + rnd.nextGaussian() * 0.12, CHAIR_Z - 0.4 + rnd.nextGaussian() * 0.2);
            Puffs.add(level, ParticleTypes.POOF, p.x, p.y, p.z, rnd.nextGaussian() * 0.07, 0.08 + 0.05 * rnd.nextFloat(), rnd.nextGaussian() * 0.07);
        }
        // The light goes with the neon.
        int[] dark = {FIRST, THROW + 5, THROW + 9};
        for (int i = 0; i < 3; i++) if (at(was, t, dark[i])) for (int x = -3; x <= 3; x += 6) SanctumClient.set(level, s, x, 3, -5 + 4 * i, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 7));
        if (at(was, t, 446)) for (int x = -3; x <= 3; x += 6) for (int z = -1; z <= 1; z += 2) SanctumClient.set(level, s, x, 8, z, air);
        // The pier.
        if (t >= 250 && t < PLANK + 40) for (int z = -20; z <= -9; z++) for (int x = -2; x <= 2; x++) {
            int go = goes(x, z);
            if (!at(was, t, go)) {
                if (at(was, t, go + 28) && !SanctumClient.there(level, s, x, -1, z).isAir()) splash(level, s, x, z, 9);
                continue;
            }
            for (int y : new int[] {-1, 0, 1}) if (!SanctumClient.there(level, s, x, y, z).isAir()) SanctumClient.set(level, s, x, y, z, air);
            if (Math.abs(x) == 2) for (int y = -7; y < -1; y++) {
                BlockState is = SanctumClient.there(level, s, x, y, z);
                if (!is.isAir() && y > -5) SanctumClient.set(level, s, x, y, z, air);
            }
            ScenePieces.play(level, s, x, 0, z, rnd.nextBoolean() ? ModSounds.get("real_wood_break") : ModSounds.get("real_wood_break"), 0.35f + 0.5f * (z + 20) / 11f, 0.6f + 0.3f * rnd.nextFloat());
            for (int i = 0; i < 4; i++) {
                Vec3 p = s.at(x + rnd.nextFloat() - 0.5, -0.4, z + rnd.nextFloat() - 0.5);
                level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_PLANKS.defaultBlockState()), p.x, p.y, p.z, 0, 0.12, 0);
            }
        }
        // The swell, against the piles.
        if (!calm(t) && t < HUSH && t % 9 == 0) splash(level, s, rnd.nextInt(17) - 8, rnd.nextBoolean() ? 15 : -7, 6);
        // Whatever stands there steams.
        if (t >= WHITE + 10 && t < CLEAR + 30 && t % 6 == 0) {
            // (And so does the hair.)
            Vec3 p = s.at(-0.05 + rnd.nextGaussian() * 0.05, 2.05, 14.75);
            Puffs.add(level, ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0.03, 0.01);
        }
        if (t >= WHITE && t < LAST && t % 8 == 0) {
            Vec3 p = s.at(rnd.nextInt(11) - 5, 0.1, 8 + rnd.nextInt(8));
            Puffs.add(level, ParticleTypes.CLOUD, p.x, p.y, p.z, 0, 0.03, 0.01);
        }
        if (at(was, t, SHOT)) {
            long now = level.getGameTime();
            Vec3 a = s.at(MUZZLE), b = s.at(MUZZLE.add(AIM));
            RyuBeams.start(BEAM, new ClientBeam(a, b.subtract(a), 70, 1.15, 5, 10, FAR - SHOT + 4, now, false));
        }
        sounds(level, s, was, t);
    }

    private static void splash(ClientLevel level, Stage s, int x, int z, int n) {
        var rnd = level.getRandom();
        for (int i = 0; i < n; i++) {
            Vec3 p = s.at(x + rnd.nextFloat() - 0.5, SEA + 0.4, z + rnd.nextFloat() - 0.5);
            Puffs.add(level, ParticleTypes.SPLASH, p.x, p.y, p.z, rnd.nextGaussian() * 0.05, 0.15 + rnd.nextFloat() * 0.3, rnd.nextGaussian() * 0.05);
        }
        ScenePieces.play(level, s, x, SEA, z, ModSounds.get("real_splash"), 0.35f, 0.6f + 0.3f * rnd.nextFloat());
    }

    private static void mod(ClientLevel level, Vec3 ear, String name, float volume, float pitch) {
        level.playLocalSound(ear.x, ear.y, ear.z, ModSounds.get(name), net.minecraft.sounds.SoundSource.RECORDS, volume, pitch, false);
    }

    private static void near(ClientLevel level, Vec3 ear, SoundEvent e, float volume, float pitch) {
        level.playLocalSound(ear.x, ear.y, ear.z, e, net.minecraft.sounds.SoundSource.RECORDS, volume, pitch, false);
    }

    /** What the jukebox has left: four chords, over and over, for people who are not coming. */
    private static final int[][] CHORDS = {{5, 9, 12}, {2, 5, 9}, {10, 14, 17}, {0, 4, 7}};

    private void sounds(ClientLevel level, Stage s, int was, int t) {
        Vec3 me = SCRIPT.hero(t), ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        var rnd = level.getRandom();
        // The storm; and then none.
        if (t < HUSH - 4) {
            if (t % 40 == 2) near(level, ear, ModSounds.get("real_rain"), 0.45f, 0.8f);
            for (int at : new int[] {28, 131, 246, 398, 486, 566, 668}) if (at(was, t, at + 9)) near(level, ear, ModSounds.get("real_thunder"), 0.55f, 0.55f + 0.2f * rnd.nextFloat());
        }
        // The hum of it, higher as it gets worse.
        if (t < 440 && t % 34 == 0) near(level, ear, ModSounds.get("real_drone"), 0.55f, Math.min(2, 1.2f + t / 400f));
        if (t < FIRST && t % 23 == 11) ScenePieces.play(level, s, 0, 4, -8, ModSounds.get("real_shimmer"), 0.18f, 1.8f);
        // The tune, from inside; it runs down when the first one goes.
        int beat = t < FIRST ? 12 : 0;
        if (beat > 0 && t % beat == 0) {
            int bar = t / 48 % 4, i = t / 12 % 4;
            float v = 0.10f + 0.16f * Mth.clamp((t - 90) / 130f, 0, 1);
            ScenePieces.note(level, ear, ModSounds.get("real_note_keys"), CHORDS[bar][i % 3] + (i == 3 ? 12 : 0), v);
            if (i == 0) ScenePieces.note(level, ear, ModSounds.get("real_note_bass"), CHORDS[bar][0], v * 1.4f);
        }
        for (int i = 0; i < 6; i++) if (at(was, t, FIRST + 4 + i * (7 + i))) level.playLocalSound(ear.x, ear.y, ear.z, ModSounds.get("real_note_keys"), net.minecraft.sounds.SoundSource.RECORDS, 0.25f - 0.03f * i, 1.0f - 0.13f * i, false);
        // Steps: on wood, on tile, at whatever they are doing.
        int step = t < INSIDE ? 9 : t >= BACK && t < SILL ? 6 : t >= RUN && t < OUT ? 5 : t >= OUT && t < LEFT - 8 ? 9 : t >= TABLE && t < SIT ? 9 : 0;
        if (step > 0 && t % step == 2) ScenePieces.play(level, s, me.x, 0, me.z, Math.abs(me.z) < 7.5 ? ModSounds.get("real_step_stone") : ModSounds.get("real_step_wood"), 0.45f, 0.9f + 0.1f * (t / step % 2));
        if (at(was, t, DOOR - 10)) ScenePieces.play(level, s, 0, 1, -7, ModSounds.get("real_piston"), 0.8f, 1f);
        if (at(was, t, DOOR - 4)) near(level, ear, ModSounds.get("real_note_chime"), 0.35f, 1.6f);
        if (at(was, t, OUT - 16)) ScenePieces.play(level, s, 0, 1, 7, ModSounds.get("real_piston"), 1f, 0.8f);
        // The barber.
        if (at(was, t, CHAIR)) ScenePieces.play(level, s, -4, 0.5, 0, ModSounds.get("real_piston"), 0.8f, 0.8f);
        if (t > CHAIR && t < STILL && t % 5 == 0) near(level, ear, ModSounds.get("real_step_metal"), 0.6f, 0.8f + 0.03f * (t - CHAIR));
        if (at(was, t, SCOOP)) ScenePieces.play(level, s, 0, 0.6, -4.4, ModSounds.get("real_leather"), 1f, 0.7f);
        if (at(was, t, SCOOP + 5)) ScenePieces.play(level, s, 0, 0.9, -3.5, ModSounds.get("real_chain"), 1f, 1.3f);
        if (at(was, t, DRYER)) ScenePieces.play(level, s, 0, 3, CHAIR_Z, ModSounds.get("real_piston"), 0.9f, 0.6f);
        if (at(was, t, DRYER + 8)) ScenePieces.play(level, s, 0, 2, CHAIR_Z, ModSounds.get("real_metal"), 1f, 0.7f);
        if (at(was, t, ZAP)) mod(level, ear, "ryu_granite_charge", 0.7f, 1.4f);
        if (t >= ZAP && t < POMF && t % 4 == 0) near(level, ear, ModSounds.get("real_latch"), 0.7f, 1.2f + 0.3f * rnd.nextFloat());
        if (at(was, t, POMF)) {
            near(level, ear, ModSounds.get("real_hiss"), 1f, 0.8f);
            near(level, ear, ModSounds.get("real_note_chime"), 0.6f, 1.33f);
        }
        if (at(was, t, POMF + 10)) mod(level, ear, "ryu_hair", 0.8f, 1f);
        if (at(was, t, THROW)) ScenePieces.play(level, s, 0, 0.5, CHAIR_Z, ModSounds.get("real_piston"), 1f, 1.1f);
        // Each one that goes.
        int last = -1;
        for (Tube u : tubes) if (!u.last && u.until != last && at(was, t, u.until)) {
            last = u.until;
            Vec3 p = u.along(0.5f);
            float loud = indoors(p.x, 1, p.z) && p.y < 4 ? 0.9f : 0.5f;
            ScenePieces.play(level, s, p.x, p.y, p.z, ModSounds.get("real_glass"), loud, 1.2f + 0.5f * rnd.nextFloat());
            ScenePieces.play(level, s, p.x, p.y, p.z, ModSounds.get("real_bang"), loud * 0.7f, 1.4f + 0.4f * rnd.nextFloat());
        }
        if (at(was, t, PLANK)) ScenePieces.play(level, s, 0, 0, -8, ModSounds.get("real_wood_break"), 0.9f, 0.5f);
        // What stands up out there.
        if (t >= RISE + 30 && t < HUSH - 6 && t % 24 == 0) {
            float k = smooth((t - RISE) / (float) (STANDS - RISE));
            near(level, ear, ModSounds.get("real_wind"), 0.10f + 0.30f * k, 0.5f);
            near(level, ear, ModSounds.get("real_heart"), 0.3f + 0.6f * k, 0.7f);
        }
        if (at(was, t, RUN - 6)) near(level, ear, ModSounds.get("real_roar"), 0.35f, 0.5f);
        if (t >= 474 && t < HUSH - 6 && t % 11 == 0) ScenePieces.play(level, s, me.x, 0, me.z - 1, ModSounds.get("real_shimmer"), 0.4f, 0.6f + 0.8f * (t - 474) / 268f);
        if (at(was, t, LEFT)) ScenePieces.play(level, s, 0, 0, 14.2, ModSounds.get("real_wood_fall"), 1f, 0.7f);
        if (at(was, t, RIGHT)) {
            ScenePieces.play(level, s, 0, 0, 14.2, ModSounds.get("real_wood_fall"), 1f, 0.6f);
            mod(level, ear, "ryu_granite_charge", 0.7f, 0.8f);
        }
        if (at(was, t, HAND + 26)) mod(level, ear, "ryu_invited_charge", 0.7f, 0.9f);
        if (at(was, t, RAISE)) mod(level, ear, "ryu_ult_start", 0.8f, 1f);
        // (From HUSH to SHOT there is not a sound.)
        if (at(was, t, HUSH - 3)) Minecraft.getInstance().getSoundManager().stop(null, net.minecraft.sounds.SoundSource.RECORDS);
        if (at(was, t, SHOT)) {
            mod(level, ear, "ryu_ult_fire", 1.3f, 1f);
            mod(level, ear, "ryu_granite_fire_hard", 1.2f, 0.7f);
            near(level, ear, ModSounds.get("real_boom"), 1f, 0.5f);
        }
        if (at(was, t, SHOT + 5)) near(level, ear, ModSounds.get("real_splash"), 1f, 0.5f);
        if (at(was, t, FAR + 8)) near(level, ear, ModSounds.get("real_thunder"), 1f, 0.5f);
        if (at(was, t, FAR + 34)) mod(level, ear, "ryu_ult_hit", 0.9f, 0.6f);
        // Morning.
        if (t >= CLEAR && t % 60 == 30) near(level, ear, ModSounds.get("real_splash"), 0.05f, 0.5f);
        if (t >= WHITE + 20 && t < CLEAR + 50 && t % 40 == 0) near(level, ear, ModSounds.get("real_rain"), 0.14f, 1.5f);
        if (at(was, t, CLEAR + 20)) near(level, ear, ModSounds.get("real_hiss"), 0.25f, 0.7f);
        if (t >= LAST && t < LAST + 26 && t % 7 == 0) ScenePieces.play(level, s, -4, 2.5, 14, ModSounds.get("real_shimmer"), 0.4f, 1.9f);
        if (t >= LAST + 24 && t < END - 8 && (t - LAST - 24) % 14 == 0) {
            int i = (t - LAST - 24) / 14, bar = i / 3 % 4;
            ScenePieces.note(level, ear, ModSounds.get("real_note_keys"), CHORDS[bar][i % 3] + 12 * (i % 6 == 5 ? 1 : 0), 0.24f);
            if (i % 3 == 0) ScenePieces.note(level, ear, ModSounds.get("real_note_bass"), CHORDS[bar][0], 0.3f);
        }
        if (at(was, t, TOUCH)) ScenePieces.play(level, s, 2, 1.3, 13, ModSounds.get("real_metal"), 0.7f, 1.2f);
        for (int i = 0; i < 4; i++) if (at(was, t, TOUCH + 3 + i * 4)) ScenePieces.play(level, s, 2, 1.3, 13, ModSounds.get("real_step_metal"), 0.9f, 0.8f + 0.12f * i);
        if (at(was, t, TURNED + 2)) ScenePieces.play(level, s, 2, 1.3, 13, ModSounds.get("real_glass_tap"), 0.6f, 1.6f);
        if (at(was, t, OFF)) ScenePieces.play(level, s, 2.3, 0.9, 13, ModSounds.get("real_metal"), 0.6f, 1.1f);
        if (at(was, t, HELD)) {
            mod(level, ear, "ryu_comb", 0.8f, 1f);
            for (int n : new int[] {5, 12, 17, 21}) ScenePieces.note(level, ear, ModSounds.get("real_note_chime"), n, 0.28f);
        }
        if (at(was, t, COMB + 14)) mod(level, ear, "ryu_hair", 0.7f, 1f);
        if (at(was, t, COMB + 31)) mod(level, ear, "ryu_hair", 0.7f, 1.06f);
    }

    // ---------------------------------------------------------------- the shots

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // From the sea, low: all of it lit up, and one person coming along to it. Them. And what stands on the table.
        cut.to(78, 60, k -> cut.f(v(18.5 - 1.5 * k, -2.7 + 0.2 * Math.sin(k * 5), -11.5 + 1.5 * k), v(0, 0.9, -8.6)));
        cut.to(136, 42, k -> cut.f(cut.me().add(1.15 - 0.25 * k, 1.32, 3.1 - 0.3 * k), cut.me().add(-0.1, 1.5, 0)));
        cut.to(DOOR + 4, 46, k -> cut.f(v(1.6 - 0.1 * k, 1.34, 14.8 - 0.2 * k), v(1.72, 1.36, 8)));
        // In.
        cut.to(SCOOP + 4, 54, k -> cut.f(v(-1.5 + 0.2 * k, 1.75, 0.6 - 0.6 * k), v(0.15, 1.75, -6)));
        // The barber will see them now.
        cut.to(POMF - 1, 56, k -> cut.f(v(1.5 - 0.5 * k, 1.5, 3.4 - 1.0 * k), v(0, 1.3 + 0.1 * k, -1.2 + 0.5 * k)));
        cut.to(THROW + 2, 40, k -> cut.f(v(1.45 - 0.3 * k, 1.78, 1.05 + 0.1 * k), v(0, 1.78, -0.48)));
        cut.to(BACK + 2, 58, k -> cut.f(v(-1.7, 1.55, 3.0), v(-0.4, 1.1, 0)));
        // The way back.
        cut.to(376, 56, k -> cut.f(cut.me().add(-0.75, 1.85, 2.3), cut.me().add(0.15, 1.1, -5)));
        cut.to(PLANK - 24, 56, k -> cut.f(v(-1.2 + 0.3 * k, 1.75 - 0.2 * k, -15.2 + 2.2 * k), v(0.1, 1.15, -6.6)));
        cut.to(PLANK + 12, 54, k -> cut.f(v(-0.42, 0.25, -9.0 - 0.15 * k), v(-0.02, 1.0, -6.1)));
        // The other way.
        cut.to(OUT - 4, 62, k -> cut.f(v(-1.2, 1.7, -6.3 + 3.2 * ease(k)), v(0.2, 2.0 + 0.8 * k, 9)));
        cut.to(LEFT - 14, 70, k -> cut.f(v(-2.4, 0.6 + 0.1 * k, 7.7 + 1.9 * k), v(1.9 - 0.4 * k, 3.0 + 2.4 * k, 15.5)));
        // Feet. A hand. And that.
        cut.to(HAND - 14, 44, k -> cut.f(v(1.15, 0.22, 12.55 + 0.1 * k), v(-0.05, 0.38, 14.3)));
        cut.to(RAISE + 2, 50, k -> cut.f(v(-1.12 + 0.1 * k, 1.42, 14.95), v(0.12, 1.40, 14.55)));
        cut.to(HUSH + 2, 68, k -> cut.f(v(-1.9 - 0.3 * k, 0.55, 11.2 - 0.5 * k), v(1.9, 5.6, 20)));
        cut.to(SHOT, 40, k -> cut.f(v(-1.75 + 0.15 * k, 1.5, 16.9 - 0.3 * k), v(0.02, 1.66, 14.35)));
        cut.to(FAR, 66, k -> cut.f(v(1.15 + 0.1 * k, 1.75 - 0.1 * k, 10.7 - 0.8 * k), v(-0.1, 3.5, 19)));
        cut.to(WHITE, 58, k -> cut.f(v(0, 60, 0), v(0.6, 61.3 + 0.5 * k, 10)));
        // It is morning.
        cut.to(LAST - 2, 44, k -> cut.f(v(1.9 - 0.3 * k, 1.5, 17.2 - 0.3 * k), v(-0.1, 1.45, 14.1)));
        cut.to(TABLE + 14, 56, k -> cut.f(v(-2.6 + 0.1 * k, 1.9, 8.4), v(-2.75, 2.15, 14.6)));
        cut.to(TOUCH - 4, 46, k -> cut.f(v(4.3 - 0.3 * k, 1.75, 15.0), v(1.6, 1.15, 12.5)));
        cut.to(HELD + 14, 40, k -> cut.f(v(3.35 - 0.15 * k, 1.42, 14.05), v(2.02, 1.34, 12.78)));
        // Behind them, looking out.
        cut.to(END, 50, k -> cut.f(v(0.5 - 0.1 * ease(k), 1.9 + 0.15 * k, 10.1 - 0.9 * ease(k)), v(2.75, 1.7, 16)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(92, 134, "Turn it down a bit, would you?", YOU), new Line(INSIDE - 18, FIRST - 1, "Kitchen still open?", YOU),
                new Line(SCOOP + 5, ZAP - 1, "Hey! I only came for dinner!", YOU), new Line(POMF + 7, THROW + 4, "...Huh. It suits me.", YOU),
                new Line(PLANK + 13, PLANK + 40, "I'll take that as a no.", YOU), new Line(RAISE + 4, HUSH - 6, "Fine. I'll serve myself.", YOU), new Line(COMB + 24, END - 12, "Now that hit the spot.", YOU));
    }

    /** White, when there is no more to see for it. */
    @Override
    void hud(GuiGraphicsExtractor g, Font font, float t, int w, int h) {
        float k = t < SHOT + 6 && t >= SHOT ? 0.45f * (1 - (t - SHOT) / 6) : t >= WHITE - 22 && t < WHITE ? smooth((t - WHITE + 22) / 20) : t >= WHITE && t < CLEAR + 14 ? 1 - smooth((t - WHITE - 14) / 40) : 0;
        if (k > 0.01f) g.fill(0, 0, w, h, (int) (k * 255) << 24 | 0xF4FCFF);
    }

    @Override
    float black(float t) {
        if (t < 8) return 1 - t / 8;
        return Mth.clamp((t - END + 9) / 5, 0, 1);
    }
}
