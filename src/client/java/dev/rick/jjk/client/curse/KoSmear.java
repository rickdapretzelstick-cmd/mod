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
    record Look(Map<String, Matrix4f> now, Map<String, Matrix4f> mid, Map<String, Matrix4f> before, int seed, Vector3f eye, boolean beats) {}

    private final Deque<Was> was = new ArrayDeque<>();

    /** As he is at {@code t}, about {@code about}. */
    Look look(BbModel model, BbModel.Posing pose, KoBody b, Vec3 about, Vec3 eye, float t) {
        Map<String, Matrix4f> in = new HashMap<>();
        Matrix4f base = new Matrix4f().rotate(b.q).scale(KoBody.SCALE);
        for (BbModel.Group g : model.roots) walk(g, base, pose, in);
        if (!was.isEmpty() && (t < was.getLast().t || t - was.getLast().t > 6 || b.root.distanceTo(was.getLast().root) > 5)) was.clear();
        if (was.isEmpty() || t - was.getLast().t > 0.05f) was.add(new Was(t, b.root, in));
        while (was.size() > 2 && t - was.getFirst().t > OPEN + 1.5f) was.removeFirst();
        Map<String, Matrix4f> now = new HashMap<>();
        in.forEach((n, m) -> now.put(n, moved(m, b.root.subtract(about))));
        return new Look(now, at(t - OPEN / 2, about, now), at(t - OPEN, about, now), (int) (t * 1.3f), eye.subtract(about).toVector3f(), b.goal.beat > 12);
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

    private static void part(PoseStack.Pose base, VertexConsumer buf, BbModel.Group g, Matrix4f m, @Nullable Matrix4f mid, @Nullable Matrix4f before, Look look, int time, @Nullable BitSet gone, int light, int argb) {
        Box box = box(g);
        boolean wing = g.name.startsWith("wing") && look.beats;
        float much = 0, k = 1;
        Vector3f dir = null, a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
        int u = 0, w = 1;
        float from = 0, long_ = 1;
        if (mid != null && before != null) {
            // How far the furthest corner of it came.
            float far = 0;
            for (int i = 0; i < 9; i++) {
                if (i == 8) a.set(box.mid);
                else a.set((i & 1) != 0 ? box.max.x : box.min.x, (i & 2) != 0 ? box.max.y : box.min.y, (i & 4) != 0 ? box.max.z : box.min.z);
                far = Math.max(far, m.transformPosition(a, b).distance(before.transformPosition(a, c)) / KoBody.SCALE);
            }
            much = KoBody.smooth((far - LEAST) / (FULL - LEAST)) * (g.name.startsWith("feeler") ? 0.35f : 1);
            if (time > 0 && much < 0.25f) return;
            k = Math.min(1, MOST / Math.max(1, far));
            if (much > 0.01f) {
                // Which way that is, to it.
                dir = m.transformPosition(box.mid, new Vector3f()).sub(before.transformPosition(box.mid, new Vector3f()));
                if (dir.lengthSquared() < 1e-6f) dir.set(0, 0, 1);
                new Matrix4f(m).invert().transformDirection(dir).normalize();
                float x = Math.abs(dir.x), y = Math.abs(dir.y), z = Math.abs(dir.z);
                int most = x > y && x > z ? 0 : y > z ? 1 : 2;
                u = (most + 1) % 3;
                w = (most + 2) % 3;
                long_ = Math.max(0.3f, x * (box.max.x - box.min.x) + y * (box.max.y - box.min.y) + z * (box.max.z - box.min.z));
                from = dir.dot(box.mid) - long_ / 2;
            }
        }
        boolean smears = dir != null;
        Vector3f v = new Vector3f(), p0 = new Vector3f(), p1 = new Vector3f(), p2 = new Vector3f(), c0 = smears ? m.transformPosition(box.mid, new Vector3f()) : null,
                c1 = smears ? mid.transformPosition(box.mid, new Vector3f()) : null, c2 = smears ? before.transformPosition(box.mid, new Vector3f()) : null;
        float[][] out = new float[4][3];
        for (int i = 0; i < g.cubes.size(); i++) {
            if (gone != null && gone.get(i)) continue;
            BbModel.Cube q = g.cubes.get(i);
            float ragged = 0;
            if (smears) {
                v.set(q.from()).add(q.to()).mul(0.5f);
                // (Strands of it, side by side, that don't all hang back as far.)
                ragged = wing ? Mth.clamp((time + hash(Mth.floor(v.x / 0.55f), time, look.seed)) / 3 + 0.05f * hash(Mth.floor(v.x / 0.55f), Mth.floor(v.y / 3), look.seed), 0, 1) : 0.30f + 0.70f * hash(Mth.floor(v.get(u) / 0.8f), Mth.floor(v.get(w) / 0.8f), look.seed);
            }
            for (int f = 0; f < 6; f++) {
                float[] uv = q.uv()[f];
                if (uv == null) continue;
                int turns = Math.floorMod(Math.round(uv[4] / 90f), 4);
                boolean near = false;
                for (int n = 0; n < 4; n++) {
                    int e = BbModel.CORNERS[f][n];
                    v.set((e & 1) != 0 ? q.to().x : q.from().x, (e & 2) != 0 ? q.to().y : q.from().y, (e & 4) != 0 ? q.to().z : q.from().z);
                    m.transformPosition(v, p0);
                    if (smears) {
                        float along = Mth.clamp((dir.dot(v) - from) / long_, 0, 1), s;
                        if (wing) s = Mth.clamp(ragged * 0.84f + (1 - along) * 0.16f, 0, 1) * much * k;
                        else {
                            float back = Mth.clamp((0.72f - along) / 0.72f, 0, 1);
                            s = back * Mth.sqrt(back) * ragged * much * k;
                        }
                        if (s > 0.004f) {
                            mid.transformPosition(v, p1);
                            before.transformPosition(v, p2);
                            // (Through all three of the places it was in.)
                            float x = (1 - s) * (1 - 2 * s), y = 4 * s * (1 - s), z = s * (2 * s - 1), thin = wing ? 1 : 1 - 0.5f * s;
                            float ox = x * c0.x + y * c1.x + z * c2.x, oy = x * c0.y + y * c1.y + z * c2.y, oz = x * c0.z + y * c1.z + z * c2.z;
                            p0.set(x * p0.x + y * p1.x + z * p2.x, x * p0.y + y * p1.y + z * p2.y, x * p0.z + y * p1.z + z * p2.z);
                            p0.set(ox + (p0.x - ox) * thin, oy + (p0.y - oy) * thin, oz + (p0.z - oz) * thin);
                            // (Never a wall in front of somebody's eyes.)
                            near |= s > 0.15f && p0.distanceSquared(look.eye) < 0.8f;
                        }
                    }
                    out[n][0] = p0.x;
                    out[n][1] = p0.y;
                    out[n][2] = p0.z;
                }
                if (near) continue;
                for (int n = 0; n < 4; n++) {
                    int t = (n + turns) % 4;
                    buf.addVertex(base, out[n][0], out[n][1], out[n][2]).setColor(argb).setUv(uv[t == 1 || t == 2 ? 2 : 0], uv[t > 1 ? 3 : 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, -1, 0);
                }
            }
        }
    }
}
