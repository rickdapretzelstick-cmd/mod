package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.model.BbModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ko-Guy drawn, and smeared the way it is done by hand: whatever of him goes too fast for the eye is for that moment as long as the way it
 * went. Every part of him remembers where it was a moment ago; its front is where it is now, and its back is drawn out behind it along
 * the very way it came (round, if it came round), ragged, and thinner the further back. A foot in a run, a fist, a tail, all of him in a
 * leap: each by what it does itself; what stands still is as sharp as ever. His wings, when they beat, are everywhere they have just been at once.
 */
final class KoSmear {
    /** How long the eye keeps its shutter open (ticks). */
    private static final float OPEN = 1.25f;
    /** How far a part has to go in that to be smeared at all, and for all it is worth; and no longer than so much (pixels). */
    private static final float LEAST = 2.6f, FULL = 8f, MOST = 23f;

    private record Was(float t, Vec3 root, Map<String, Matrix4f> bones) {}

    /** One frame of it, to be drawn: every part's place now, a little before, and before that, about where he stands. */
    record Look(Map<String, Matrix4f> now, Map<String, Matrix4f> mid, Map<String, Matrix4f> before, int seed, Vector3f eye, boolean beats, float bulk) {}

    private final Deque<Was> was = new ArrayDeque<>();

    /** As he is at {@code t}, about {@code about}; what he is mostly made of (not his limbs) smears only {@code bulk} times as much. */
    Look look(BbModel model, BbModel.Posing pose, Quaternionf q, Vec3 root, boolean beats, float bulk, Vec3 about, Vec3 eye, float t) {
        Map<String, Matrix4f> in = new HashMap<>();
        Matrix4f base = new Matrix4f().rotate(q).scale(KoBody.SCALE);
        for (BbModel.Group g : model.roots) walk(g, base, pose, in);
        if (!was.isEmpty() && (t < was.getLast().t || t - was.getLast().t > 6 || root.distanceTo(was.getLast().root) > 5)) was.clear();
        if (was.isEmpty() || t - was.getLast().t > 0.05f) was.add(new Was(t, root, in));
        while (was.size() > 2 && t - was.getFirst().t > OPEN + 1.5f) was.removeFirst();
        Map<String, Matrix4f> now = new HashMap<>();
        in.forEach((n, m) -> now.put(n, moved(m, root.subtract(about))));
        return new Look(now, at(t - OPEN / 2, about, now), at(t - OPEN, about, now), (int) (t * 1.3f), eye.subtract(about).toVector3f(), beats, bulk);
    }

    private static Matrix4f moved(Matrix4f m, Vec3 by) {
        return new Matrix4f().translation((float) by.x, (float) by.y, (float) by.z).mul(m);
    }

    private Map<String, Matrix4f> at(float t, Vec3 about, Map<String, Matrix4f> now) {
        Was a = null, b = null;
        for (Iterator<Was> i = was.iterator(); i.hasNext(); ) {
            Was w = i.next();
            if (w.t <= t) a = w;
            else {
                b = w;
                break;
            }
        }
        if (a == null) a = b;
        if (b == null) b = a;
        if (a == null) return now;
        float k = b.t - a.t < 1e-3f ? 0 : Mth.clamp((t - a.t) / (b.t - a.t), 0, 1);
        Map<String, Matrix4f> out = new HashMap<>();
        for (String n : now.keySet()) {
            Matrix4f x = a.bones.get(n), y = b.bones.get(n);
            if (x == null || y == null) continue;
            out.put(n, moved(x, a.root.subtract(about)).lerp(moved(y, b.root.subtract(about)), k));
        }
        return out;
    }

    /** (As {@link BbModel} does it.) */
    private static void walk(BbModel.Group g, Matrix4f parent, BbModel.Posing pose, Map<String, Matrix4f> out) {
        float[] p = pose.pos(g.name), r = pose.rot(g.name), s = pose.scale(g.name);
        if (s != null && Math.abs(s[0]) + Math.abs(s[1]) + Math.abs(s[2]) < 0.03f) return;
        Matrix4f m = new Matrix4f(parent).translate(g.origin.x + (p == null ? 0 : -p[0]), g.origin.y + (p == null ? 0 : p[1]), g.origin.z + (p == null ? 0 : p[2]));
        m.rotate(new Quaternionf().rotationZYX(g.rot.z + (r == null ? 0 : r[2]), g.rot.y - (r == null ? 0 : r[1]), g.rot.x - (r == null ? 0 : r[0])));
        if (s != null) m.scale(s[0], s[1], s[2]);
        m.translate(-g.origin.x, -g.origin.y, -g.origin.z);
        out.put(g.name, m);
        for (BbModel.Group c : g.children) walk(c, m, pose, out);
    }

    // ---------------------------------------------------------------- drawing

    private record Box(Vector3f min, Vector3f max, Vector3f mid) {}

    private static final Map<BbModel.Group, Box> BOXES = new HashMap<>();

    private static Box box(BbModel.Group g) {
        if (BOXES.size() > 400) BOXES.clear();
        return BOXES.computeIfAbsent(g, k -> {
            Vector3f a = new Vector3f(1e6f), b = new Vector3f(-1e6f);
            for (var c : k.cubes) {
                a.min(c.from());
                b.max(c.to());
            }
            return new Box(a, b, new Vector3f(a).add(b).mul(0.5f));
        });
    }

    private static boolean limb(String n) {
        return n.startsWith("arm") || n.startsWith("forearm") || n.startsWith("hand") || n.startsWith("finger") || n.startsWith("claw") || n.startsWith("leg")
                || n.startsWith("shin") || n.startsWith("shank") || n.startsWith("foot") || n.startsWith("wing") || n.startsWith("tail");
    }

    private static float hash(int a, int b, int c) {
        int h = (a * 73856093 ^ b * 19349663 ^ c * 83492791) * 1274126177;
        return ((h ^ h >>> 15) >>> 7 & 1023) / 1023f;
    }

    static void draw(PoseStack.Pose base, VertexConsumer buf, BbModel model, Look look, Map<String, BitSet> gone, int light, int argb) {
        for (BbModel.Group g : model.roots) draw(base, buf, g, look, gone, light, argb);
    }

    /** That part of him, and what hangs on it, by itself. */
    static void piece(PoseStack.Pose base, VertexConsumer buf, BbModel.@Nullable Group g, Look look, int light) {
        if (g != null) draw(base, buf, g, look, Map.of(), light, -1);
    }

    private static void draw(PoseStack.Pose base, VertexConsumer buf, BbModel.Group g, Look look, Map<String, BitSet> gone, int light, int argb) {
        Matrix4f m = look.now.get(g.name);
        if (m == null) return;
        if (!g.cubes.isEmpty()) {
            // (A wing that beats is a whole fan of itself.)
            int times = look.beats && g.name.startsWith("wing") ? 3 : 1;
            for (int i = 0; i < times; i++) part(base, buf, g, m, look.mid.get(g.name), look.before.get(g.name), look, i, gone.get(g.name), light, argb);
        }
        for (BbModel.Group c : g.children) draw(base, buf, c, look, gone, light, argb);
    }

    /** A part's faces, flat: four corners each, x y z u v; and, cube by cube, where its faces begin and where its middle is. */
    private record Flat(float[] v, int[] from, float[] mid) {}

    private static final Map<BbModel.Group, Flat> FLAT = new HashMap<>();

    private static Flat flat(BbModel.Group g) {
        if (FLAT.size() > 400) FLAT.clear();
        return FLAT.computeIfAbsent(g, k -> {
            int n = 0;
            for (var c : k.cubes) for (float[] uv : c.uv()) if (uv != null) n++;
            float[] v = new float[n * 20], mid = new float[k.cubes.size() * 3];
            int[] from = new int[k.cubes.size() + 1];
            int at = 0;
            for (int i = 0; i < k.cubes.size(); i++) {
                BbModel.Cube q = k.cubes.get(i);
                from[i] = at / 20;
                for (int j = 0; j < 3; j++) mid[i * 3 + j] = (q.from().get(j) + q.to().get(j)) / 2;
                for (int f = 0; f < 6; f++) {
                    float[] uv = q.uv()[f];
                    if (uv == null) continue;
                    int turns = Math.floorMod(Math.round(uv[4] / 90f), 4);
                    for (int c = 0; c < 4; c++) {
                        int e = BbModel.CORNERS[f][c], t = (c + turns) % 4;
                        v[at++] = (e & 1) != 0 ? q.to().x : q.from().x;
                        v[at++] = (e & 2) != 0 ? q.to().y : q.from().y;
                        v[at++] = (e & 4) != 0 ? q.to().z : q.from().z;
                        v[at++] = uv[t == 1 || t == 2 ? 2 : 0];
                        v[at++] = uv[t > 1 ? 3 : 1];
                    }
                }
            }
            from[k.cubes.size()] = at / 20;
            return new Flat(v, from, mid);
        });
    }

    private static void part(PoseStack.Pose base, VertexConsumer buf, BbModel.Group g, Matrix4f here, @Nullable Matrix4f hereMid, @Nullable Matrix4f hereBefore, Look look, int time, @Nullable BitSet gone, int light, int argb) {
        Box box = box(g);
        boolean wing = g.name.startsWith("wing") && look.beats, smears = false;
        float much = 0, k = 1, from = 0, long_ = 1, dx = 0, dy = 0, dz = 0;
        int u = 0, w = 1;
        if (hereMid != null && hereBefore != null) {
            // How far the furthest corner of it came.
            Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
            float far = 0;
            for (int i = 0; i < 9; i++) {
                if (i == 8) a.set(box.mid);
                else a.set((i & 1) != 0 ? box.max.x : box.min.x, (i & 2) != 0 ? box.max.y : box.min.y, (i & 4) != 0 ? box.max.z : box.min.z);
                far = Math.max(far, here.transformPosition(a, b).distance(hereBefore.transformPosition(a, c)) / KoBody.SCALE);
            }
            much = KoBody.smooth((far - LEAST) / (FULL - LEAST)) * (g.name.startsWith("feeler") ? 0.35f : limb(g.name) ? 1 : look.bulk);
            k = Math.min(1, MOST / Math.max(1, far));
            if (much > 0.01f) {
                smears = true;
                // Which way that is, to it.
                Vector3f dir = here.transformPosition(box.mid, new Vector3f()).sub(hereBefore.transformPosition(box.mid, new Vector3f()));
                if (dir.lengthSquared() < 1e-6f) dir.set(0, 0, 1);
                new Matrix4f(here).invert().transformDirection(dir).normalize();
                dx = dir.x;
                dy = dir.y;
                dz = dir.z;
                float x = Math.abs(dx), y = Math.abs(dy), z = Math.abs(dz);
                int most = x > y && x > z ? 0 : y > z ? 1 : 2;
                u = (most + 1) % 3;
                w = (most + 2) % 3;
                long_ = Math.max(0.3f, x * (box.max.x - box.min.x) + y * (box.max.y - box.min.y) + z * (box.max.z - box.min.z));
                from = dir.dot(box.mid) - long_ / 2;
            }
        }
        if (time > 0 && much < 0.25f) return;
        Flat flat = flat(g);
        float[] v = flat.v, o = new float[12];
        Matrix4f m = new Matrix4f(base.pose()).mul(here), m1 = smears ? new Matrix4f(base.pose()).mul(hereMid) : m, m2 = smears ? new Matrix4f(base.pose()).mul(hereBefore) : m;
        Vector3f eye = base.pose().transformPosition(new Vector3f(look.eye)), c0 = m.transformPosition(new Vector3f(box.mid)), c1 = m1.transformPosition(new Vector3f(box.mid)), c2 = m2.transformPosition(new Vector3f(box.mid));
        float a00 = m.m00(), a01 = m.m01(), a02 = m.m02(), a10 = m.m10(), a11 = m.m11(), a12 = m.m12(), a20 = m.m20(), a21 = m.m21(), a22 = m.m22(), a30 = m.m30(), a31 = m.m31(), a32 = m.m32();
        float b00 = m1.m00(), b01 = m1.m01(), b02 = m1.m02(), b10 = m1.m10(), b11 = m1.m11(), b12 = m1.m12(), b20 = m1.m20(), b21 = m1.m21(), b22 = m1.m22(), b30 = m1.m30(), b31 = m1.m31(), b32 = m1.m32();
        float d00 = m2.m00(), d01 = m2.m01(), d02 = m2.m02(), d10 = m2.m10(), d11 = m2.m11(), d12 = m2.m12(), d20 = m2.m20(), d21 = m2.m21(), d22 = m2.m22(), d30 = m2.m30(), d31 = m2.m31(), d32 = m2.m32();
        float all = much * k;
        int cubes = flat.from.length - 1;
        for (int i = 0; i < cubes; i++) {
            if (gone != null && gone.get(i)) continue;
            float ragged = 0;
            if (smears) {
                // (Strands of it, side by side, that don't all hang back as far; and a wing's are all through its stroke.)
                float mx = flat.mid[i * 3], my = flat.mid[i * 3 + 1];
                ragged = wing ? Mth.clamp((time + hash(Mth.floor(mx / 0.55f), time, look.seed)) / 3 + 0.05f * hash(Mth.floor(mx / 0.55f), Mth.floor(my / 3), look.seed), 0, 1)
                        : 0.30f + 0.70f * hash(Mth.floor(flat.mid[i * 3 + u] / 0.8f), Mth.floor(flat.mid[i * 3 + w] / 0.8f), look.seed);
            }
            for (int f = flat.from[i], end = flat.from[i + 1]; f < end; f++) {
                boolean near = false;
                for (int n = 0, p = f * 20; n < 4; n++, p += 5) {
                    float x = v[p], y = v[p + 1], z = v[p + 2];
                    float px = a00 * x + a10 * y + a20 * z + a30, py = a01 * x + a11 * y + a21 * z + a31, pz = a02 * x + a12 * y + a22 * z + a32;
                    if (smears) {
                        float along = (dx * x + dy * y + dz * z - from) / long_, s;
                        if (wing) s = Mth.clamp(ragged * 0.84f + (1 - Mth.clamp(along, 0, 1)) * 0.16f, 0, 1) * all;
                        else {
                            float back = Math.min(1, (0.72f - along) / 0.72f);
                            s = back <= 0 ? 0 : back * Mth.sqrt(back) * ragged * all;
                        }
                        if (s > 0.004f) {
                            // (Through all three of the places it was in.)
                            float h0 = (1 - s) * (1 - 2 * s), h1 = 4 * s * (1 - s), h2 = s * (2 * s - 1), thin = wing ? 1 : 1 - 0.5f * s;
                            float ox = h0 * c0.x + h1 * c1.x + h2 * c2.x, oy = h0 * c0.y + h1 * c1.y + h2 * c2.y, oz = h0 * c0.z + h1 * c1.z + h2 * c2.z;
                            px = ox + (h0 * px + h1 * (b00 * x + b10 * y + b20 * z + b30) + h2 * (d00 * x + d10 * y + d20 * z + d30) - ox) * thin;
                            py = oy + (h0 * py + h1 * (b01 * x + b11 * y + b21 * z + b31) + h2 * (d01 * x + d11 * y + d21 * z + d31) - oy) * thin;
                            pz = oz + (h0 * pz + h1 * (b02 * x + b12 * y + b22 * z + b32) + h2 * (d02 * x + d12 * y + d22 * z + d32) - oz) * thin;
                            // (Never a wall in front of somebody's eyes.)
                            float ex = px - eye.x, ey = py - eye.y, ez = pz - eye.z;
                            near |= s > 0.15f && ex * ex + ey * ey + ez * ez < 0.8f;
                        }
                    }
                    o[n * 3] = px;
                    o[n * 3 + 1] = py;
                    o[n * 3 + 2] = pz;
                }
                if (near) continue;
                if (!wing) {
                    // (The far side of him nobody sees: that is half of all of it.)
                    float ax = o[3] - o[0], ay = o[4] - o[1], az = o[5] - o[2], bx = o[6] - o[3], by = o[7] - o[4], bz = o[8] - o[5];
                    if ((ay * bz - az * by) * (o[0] - eye.x) + (az * bx - ax * bz) * (o[1] - eye.y) + (ax * by - ay * bx) * (o[2] - eye.z) <= 0) continue;
                }
                for (int n = 0, p = f * 20; n < 4; n++, p += 5) buf.addVertex(o[n * 3], o[n * 3 + 1], o[n * 3 + 2], argb, v[p + 3], v[p + 4], OverlayTexture.NO_OVERLAY, light, 0, -1, 0);
            }
        }
    }
}
