package dev.rick.jjk.client.render;

import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.yuta.RikaEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rika's hair, which weighs something. Every lock is a chain hung from her skull: it falls, lies against her head, shoulders
 * and back, is left behind when she goes and thrown on when she stops, and comes to rest. Worked out in the model's space
 * (pixels, +y up) as she is posed, and given to the bones as rotations.
 */
final class RikaHair {
    /** How steeply a length of it can ever point upward (1 is straight up). */
    private static final float UP = 0.28f;
    /** How firmly the first lengths are combed down where they grow (1: they go where her head goes); the rest hang. */
    private static final float[] THIN = {1, 0.8f, 0.2f}, MANE = {0.55f, 0.12f};
    /** The furthest any length turns in a tick (radians): heavy hair swings, it doesn't flick. */
    private static final float QUICK = 0.75f;
    /** Pixels a tick, each tick (a Minecraft block falling, near enough, at her size). */
    private static final float FALL = 1.35f, SCALE = 0.85f / 16;
    private static final Map<Integer, RikaHair> ALL = new HashMap<>();

    /** One lock: its bones from the root out, where each starts at rest, and how hard each holds its shape. */
    private static final class Lock {
        final String[] bones;
        final Vector3f[] rest, at, speed;
        /** How each length is turned, from rest: carried on from moment to moment, so it never has to choose a way round. */
        final Quaternionf[] turn;
        final float[] hold;
        final float thick;
        final boolean mane;
        boolean out;

        Lock(String[] bones, Vector3f[] rest, float[] hold, float thick, boolean mane) {
            this.bones = bones;
            this.rest = rest;
            this.hold = hold;
            this.thick = thick;
            this.mane = mane;
            at = new Vector3f[rest.length];
            speed = new Vector3f[rest.length];
            turn = new Quaternionf[bones.length];
            for (int i = 0; i < turn.length; i++) turn[i] = new Quaternionf();
            for (int i = 0; i < rest.length; i++) {
                at[i] = new Vector3f(rest[i]);
                speed[i] = new Vector3f();
            }
        }
    }

    /** What it lies on: a ball fixed to a bone. */
    private record Ball(String bone, Vector3f middle, float r) {}

    private static final Ball[] BODY = {new Ball("head", new Vector3f(0, 51.5f, -6.5f), 6.2f), new Ball("neck", new Vector3f(0, 48, 0), 5.5f), new Ball("chest", new Vector3f(0, 44.5f, 5), 7.2f),
            new Ball("spine", new Vector3f(0, 38, 5.5f), 7.0f), new Ball("chest", new Vector3f(-9, 45, 3), 4.6f), new Ball("chest", new Vector3f(9, 45, 3), 4.6f)};

    private final String model;
    private final List<Lock> locks = new ArrayList<>();
    private final Map<String, float[]> turned = new HashMap<>();
    private float last = Float.NaN, yawWas;
    private Vec3 was = Vec3.ZERO;
    private Vector3f[] ballsWas;
    private Quaternionf skullWas = new Quaternionf();

    private RikaHair(String name, BbModel m) {
        model = name;
        for (String side : new String[] {"right", "left"}) for (int i = 0; i < 5; i++) {
            lock(m, new String[] {side + "_crest_" + i, side + "_strand_" + i + "_1", side + "_strand_" + i + "_2", side + "_strand_" + i + "_3", side + "_strand_" + i + "_4"}, new float[] {0.24f, 0.13f, 0.07f, 0.04f, 0.025f}, 1f, false);
            String n = side + "_mane_" + i;
            lock(m, new String[] {n, n + "_1", n + "_2", n + "_3"}, new float[] {0.13f, 0.08f, 0.07f, 0.07f}, 2f, true);
        }
    }

    private void lock(BbModel m, String[] bones, float[] hold, float thick, boolean mane) {
        int n = bones.length;
        Vector3f[] rest = new Vector3f[n + 1];
        for (int i = 0; i < n; i++) {
            BbModel.Group g = m.bones.get(bones[i]);
            if (g == null) return;
            rest[i] = new Vector3f(g.origin);
        }
        // (The last one ends about as far on as it is long.)
        Vector3f way = new Vector3f(rest[n - 1]).sub(rest[n - 2]);
        rest[n] = new Vector3f(rest[n - 1]).add(mane ? way.mul(1.1f) : new Vector3f(way.x * 0.5f, -8, 0.7f));
        locks.add(new Lock(bones, rest, hold, thick, mane));
    }

    static BbModel.Posing over(RikaEntity e, BbModel.Posing under, float now, float partial) {
        return over(e.getId(), e.getPosition(partial), Mth.rotLerp(partial, e.yRotO, e.getYRot()), SCALE, under, now);
    }

    /** {@code id}: whose hair it is (a scene's own has one of its own); {@code scale}: blocks to a pixel of her. */
    static BbModel.Posing over(int id, Vec3 here, float yaw, float scale, BbModel.Posing under, float now) {
        String name = RikaRenderer.voxel() ? "rika_voxel" : "rika";
        BbModel m = BbModels.get(name);
        if (m == null) return under;
        if (ALL.size() > 32) ALL.clear();
        RikaHair h = ALL.get(id);
        if (h == null || !h.model.equals(name)) ALL.put(id, h = new RikaHair(name, m));
        h.step(here, yaw, scale, m, under, now);
        Map<String, float[]> turned = h.turned;
        return new BbModel.Posing() {
            @Override
            public float @Nullable [] rot(String bone) {
                float[] r = turned.get(bone);
                return r != null ? r : under.rot(bone);
            }

            @Override
            public float @Nullable [] pos(String bone) {
                return under.pos(bone);
            }

            @Override
            public float @Nullable [] scale(String bone) {
                return under.scale(bone);
            }
        };
    }

    private void step(Vec3 here, float yaw, float scale, BbModel m, BbModel.Posing pose, float now) {
        float dt = now - last;
        // (Asked again in the same moment, or for one just gone: as it was. Only a clock that was set back starts it over.)
        if (dt > -3 && dt < 0.02f) return;
        boolean fresh = Float.isNaN(last) || dt < 0 || dt > 20 || here.distanceToSqr(was) > 36;
        // The world stays where it was while she moves: what hung in the air is that much further back, in her own terms.
        Matrix4f back = new Matrix4f().rotateY(-(180 - yaw) * Mth.DEG_TO_RAD);
        if (!fresh) back.translate((float) (was.x - here.x) / scale, (float) (was.y - here.y) / scale, (float) (was.z - here.z) / scale).rotateY((180 - yawWas) * Mth.DEG_TO_RAD);
        Quaternionf veer = new Quaternionf().rotationY((yaw - yawWas) * Mth.DEG_TO_RAD);
        last = now;
        was = here;
        yawWas = yaw;
        Matrix4f head = m.frame("head", pose);
        if (head == null) return;
        Matrix4f unhead = new Matrix4f(head).invert();
        Quaternionf skull = head.getUnnormalizedRotation(new Quaternionf());
        // (Coming out of the ground, all of her is small at first.)
        Vector3f grown = head.getScale(new Vector3f());
        float whole = (grown.x + grown.y + grown.z) / 3;
        Vector3f[] balls = new Vector3f[BODY.length];
        for (int i = 0; i < BODY.length; i++) {
            Matrix4f f = m.frame(BODY[i].bone, pose);
            balls[i] = f == null ? null : f.transformPosition(new Vector3f(BODY[i].middle));
        }
        // What it lies on moves through the moment as well, and so does her head.
        Vector3f[] ballsFrom = new Vector3f[balls.length];
        for (int i = 0; i < balls.length; i++) {
            ballsFrom[i] = fresh || ballsWas == null || ballsWas[i] == null || balls[i] == null ? balls[i] : back.transformPosition(new Vector3f(ballsWas[i]));
        }
        ballsWas = balls;
        Quaternionf skullFrom = fresh ? new Quaternionf(skull) : new Quaternionf(veer).mul(skullWas);
        skullWas = skull;
        float time = fresh ? 30 : dt;
        int n = Math.max(1, Mth.ceil(time / 0.25f));
        float h = time / n;
        for (Lock l : locks) {
            float[] s = pose.scale(l.bones[0]);
            float size = (s == null ? 1 : s[1]) * whole;
            if (size < 0.04f) {
                l.out = false;
                for (String b : l.bones) turned.remove(b);
                continue;
            }
            boolean start = fresh || !l.out;
            l.out = true;
            Vector3f root = head.transformPosition(new Vector3f(l.rest[0]));
            for (int k = 0; k < l.at.length; k++) {
                if (start) {
                    l.at[k].set(l.rest[k]).sub(l.rest[0]).mul(size).add(l.rest[0]);
                    head.transformPosition(l.at[k]);
                    l.speed[k].zero();
                } else {
                    back.transformPosition(l.at[k]);
                    // (Speeds are the world's too.)
                    veer.transform(l.speed[k]);
                }
            }
            for (Quaternionf q : l.turn) {
                if (start) q.set(skull);
                else q.premul(veer);
            }
            Vector3f from = new Vector3f(l.at[0]);
            Vector3f[] lie = new Vector3f[balls.length];
            for (int i = 1; i <= n; i++) {
                float u = i / (float) n;
                for (int b = 0; b < balls.length; b++) lie[b] = balls[b] == null ? null : new Vector3f(ballsFrom[b]).lerp(balls[b], u);
                hang(l, new Vector3f(from).lerp(root, u), new Quaternionf(skullFrom).slerp(skull, u), head, unhead, lie, size, whole, h, now);
            }
            bend(l, skull);
        }
    }

    private static void hang(Lock l, Vector3f root, Quaternionf skull, Matrix4f head, Matrix4f unhead, Vector3f[] balls, float size, float whole, float h, float now) {
        l.at[0].set(root);
        float slow = (float) Math.pow(0.84, h), soft = Math.min(1, 0.5f * h);
        Vector3f behind = skull.transform(new Vector3f(l.rest[0].x * 0.3f, 0, 6));
        behind.y = 0;
        if (behind.lengthSquared() > 1e-4f) behind.normalize();
        for (int k = 1; k < l.at.length; k++) {
            Vector3f rest = new Vector3f(l.rest[k]).sub(l.rest[k - 1]), x = l.at[k], v = l.speed[k], before = new Vector3f(x);
            float len = rest.length() * size;
            rest.normalize();
            // It would lie as the length before it does.
            Quaternionf above = k == 1 ? skull : l.turn[k - 2];
            Vector3f way = above.transform(new Vector3f(rest)), want = new Vector3f(way).mul(len).add(l.at[k - 1]);
            float hold = l.hold[k - 1];
            v.add((want.x - x.x) * hold * h, ((want.y - x.y) * hold - FALL) * h, (want.z - x.z) * hold * h);
            // (A breath of air, no more: it is never dead still.)
            v.x += 0.035f * Mth.sin(now * 0.09f + l.rest[0].x * 1.3f + k * 0.8f) * h;
            v.mul(slow);
            x.add(v.x * h, v.y * h, v.z * h);
            float[] combed = l.mane ? MANE : THIN;
            float comb = k <= combed.length ? combed[k - 1] : 0;
            if (comb > 0) x.lerp(want, 1 - (float) Math.pow(1 - comb, h));
            boolean loose = comb < 0.5f;
            reach(l, k, x, len, way, loose ? behind : null);
            v.set(x).sub(before).mul(1 / h);
            // It lies on her, not in her: put out of her without being thrown, and what slides over her is slowed.
            for (int pass = 0; loose && pass < 2; pass++) {
                for (int b = 0; b < balls.length; b++) {
                    if (balls[b] == null) continue;
                    Vector3f out = new Vector3f(x).sub(balls[b]);
                    float r = (BODY[b].r + l.thick) * whole, d = out.length();
                    if (d >= r || d < 1e-3f) continue;
                    out.mul(1 / d);
                    x.add(new Vector3f(out).mul(r - d));
                    float in = v.dot(out);
                    if (in < 0) v.sub(out.mul(in));
                    v.mul(1 - 0.25f * soft);
                }
                reach(l, k, x, len, way, behind);
            }
            // Nor across her face: drawn aside, not put there.
            if (loose) {
                Vector3f in = unhead.transformPosition(new Vector3f(x));
                float front = l.mane ? -4.5f : -6, high = Mth.clamp((in.y - 32) / 5, 0, 1);
                if (in.z < front && high > 0) {
                    in.z += (front - in.z) * soft * high;
                    x.set(head.transformPosition(in));
                    reach(l, k, x, len, way, behind);
                    v.mul(1 - 0.5f * soft * high);
                }
            }
            // Turned on from how it was by just as much as it has moved; what twist that leaves in it comes out slowly.
            Quaternionf q = l.turn[k - 1];
            Vector3f to = new Vector3f(x).sub(l.at[k - 1]).normalize(), was = q.transform(new Vector3f(rest));
            float far = was.angle(to), most = QUICK * h;
            if (comb < 0.7f && far > most) {
                to = new Quaternionf().slerp(new Quaternionf().rotationTo(was, to), most / far).transform(was).normalize();
                x.set(to).mul(len).add(l.at[k - 1]);
                v.mul(most / far);
            }
            if (v.length() > 14) v.normalize(14);
            q.slerp(new Quaternionf().rotationTo(way, to).mul(above), Math.min(1, 0.06f * h) * (0.5f + 0.5f * way.dot(to)));
            q.premul(new Quaternionf().rotationTo(q.transform(new Vector3f(rest)), to)).normalize();
        }
    }

    /** Puts its end as far from its root as it is long; and thrown up, it fans out: it is too heavy to stand on end. */
    private static void reach(Lock l, int k, Vector3f x, float len, Vector3f way, @Nullable Vector3f behind) {
        Vector3f to = new Vector3f(x).sub(l.at[k - 1]);
        float d = to.length();
        if (d < 1e-3f) to.set(way);
        else to.mul(1 / d);
        if (behind != null && to.y > UP) {
            float over = (to.y - UP) * 0.6f, fx = to.x + behind.x * over, fz = to.z + behind.z * over, flat = Mth.sqrt(fx * fx + fz * fz);
            if (flat > 1e-3f) {
                float w = Mth.sqrt(1 - UP * UP) / flat;
                to.set(fx * w, UP, fz * w);
            }
        }
        x.set(to).mul(len).add(l.at[k - 1]);
    }

    /** Where the lock lies, as its bones' own rotations. */
    private void bend(Lock l, Quaternionf skull) {
        Quaternionf above = skull;
        for (int k = 0; k < l.bones.length; k++) {
            Quaternionf own = new Quaternionf(above).conjugate().mul(l.turn[k]);
            // (By hand: joml's own gives no number at all when a length points straight to the side.)
            Matrix3f m = own.normalize().get(new Matrix3f());
            float flat = Mth.sqrt(m.m12 * m.m12 + m.m22 * m.m22), y = (float) Math.atan2(-m.m02, flat);
            float x = flat < 1e-4f ? 0 : (float) Math.atan2(m.m12, m.m22), z = flat < 1e-4f ? (float) Math.atan2(-m.m10, m.m11) : (float) Math.atan2(m.m01, m.m00);
            turned.put(l.bones[k], new float[] {-x, -y, z});
            above = l.turn[k];
        }
    }
}
