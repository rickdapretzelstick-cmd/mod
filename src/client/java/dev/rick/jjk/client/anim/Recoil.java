package dev.rick.jjk.client.anim;

import dev.rick.jjk.client.anim.rig.Bone;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a blow does to the body, worked out as it lands instead of played from a clip: springs, knocked by where it came
 * from and how hard it was, laid over the guard (a blocked blow) or the flinch (one that got through).
 *
 * <ul>
 *   <li>Blocked: driven back over planted feet, turned away on the side it landed, that side's arm folded in, the head
 *   tucked. Blows add up when they come faster than the body recovers. A worn guard sinks, opens and trembles.</li>
 *   <li>Not blocked: thrown along the blow's own line (the flinch clips know only four), and hits in front vary: the
 *   head snaps, the gut folds, or a shoulder is spun away. Later hits of a combo throw further.</li>
 *   <li>Walking with the guard up, the feet step in the direction walked, instead of sliding.</li>
 * </ul>
 * The legs are re-solved under the moved hips every frame, so the feet stay where the clip has them.
 */
public final class Recoil {
    /** One damped spring; {@code kick} sets it moving so that it peaks at about the amount given. */
    private static final class Spring {
        final float w, z, max;
        float x, v;

        Spring(float w, float z, float max) {
            this.w = w;
            this.z = z;
            this.max = max;
        }

        void kick(float amount) {
            v += amount * w * 1.75f;
        }

        void step(float dt) {
            v += (-w * w * x - 2 * z * w * v) * dt;
            x += v * dt;
            if (Math.abs(x) > max) {
                x = Math.signum(x) * max;
                if (x * v > 0) v = 0;
            }
        }
    }

    /** A blow waiting for the next frame: the way it travelled (world, horizontal), its strength (1: an ordinary one). */
    private record Blow(Vec3 dir, float strength, boolean blocked) {}

    private static final class Body {
        /** Pixels: right, forward, down. The stagger recovers slower than the jolt. */
        final Spring right = new Spring(0.42f, 0.62f, 4.5f), ahead = new Spring(0.42f, 0.62f, 5f), down = new Spring(0.6f, 0.55f, 3.2f);
        /** Degrees: chest pitch, turn and tip; head nod and turn; each arm driven in (guard) or thrown out (hit). */
        final Spring lean = new Spring(0.72f, 0.5f, 26), turn = new Spring(0.66f, 0.5f, 34), tip = new Spring(0.7f, 0.5f, 18),
                nod = new Spring(0.9f, 0.42f, 34), look = new Spring(0.85f, 0.42f, 34),
                armR = new Spring(0.8f, 0.5f, 34), armL = new Spring(0.8f, 0.5f, 34), flail = new Spring(0.6f, 0.5f, 40);
        final Spring[] all = {right, ahead, down, lean, turn, tip, nod, look, armR, armL, flail};
        final List<Blow> blows = new java.util.ArrayList<>();
        float last = Float.NaN, on, wear, wearShown, stride, moving, goRight, goAhead;
        int count;
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();
    /** A worn guard mends this much per tick (one hit of six every 30 ticks, like the server's). */
    private static final float MEND = 1f / 180;
    /** How far a foot reaches from its place while stepping (px); a whole cycle covers four of these. */
    private static final float STEP = 2.4f;
    private static final float THIGH = 6, SHIN = 4;
    private static final float DEG = Mth.DEG_TO_RAD;

    private Recoil() {}

    /** A blow met by the guard: {@code dir} is the way it travelled, its length how hard it was; {@code wear} 0..1. */
    public static void guarded(int id, Vec3 dir, float wear) {
        Body b = BODIES.computeIfAbsent(id, k -> new Body());
        b.wear = Mth.clamp(wear, 0, 1);
        double s = dir.horizontalDistance();
        if (s > 1e-3 && b.blows.size() < 4) b.blows.add(new Blow(dir.scale(1 / s), (float) Math.min(2, s), true));
    }

    /** A blow that got through, and its hitstun in ticks. */
    public static void struck(int id, Vec3 dir, float stun) {
        double s = dir.horizontalDistance();
        if (s < 1e-3) return;
        Body b = BODIES.computeIfAbsent(id, k -> new Body());
        if (b.blows.size() < 4) b.blows.add(new Blow(dir.scale(1 / s), Mth.clamp(stun / 14f, 0.45f, 1.6f), false));
    }

    public static void clear() {
        BODIES.clear();
    }

    public static void forget(int id) {
        BODIES.remove(id);
    }

    /** How far the body is thrown right now, in pixels and degrees together (tests). */
    public static float amount(int id) {
        Body b = BODIES.get(id);
        if (b == null) return 0;
        float s = 0;
        for (Spring p : b.all) s += Math.abs(p.x);
        return s;
    }

    /** The chest's turn (degrees, right is positive) and the push to the right (px), for tests. */
    public static float[] state(int id) {
        Body b = BODIES.get(id);
        return b == null ? new float[4] : new float[] {b.turn.x, b.right.x, b.ahead.x, b.wear};
    }

    /** Whether this clip is a guard (or the parry out of one). */
    private static boolean guard(@Nullable String clip) {
        return clip != null && (clip.startsWith("guard") || clip.startsWith("yuta_guard_katana") || clip.equals("miwa_guard") || clip.startsWith("miwa_guard_parry"));
    }

    static void apply(LivingEntity e, AnimPlayer p, PoseFrame f, float now) {
        int id = e.getId();
        AnimPlayer.Instance top = p.top();
        String clip = top == null || top.stopping ? null : top.clip.name;
        boolean guard = guard(clip) && p.reactionName == null;
        Body b = BODIES.get(id);
        if (b == null) {
            if (!guard) return;
            BODIES.put(id, b = new Body());
        }
        String r = p.reactionName;
        boolean hit = r != null && (r.startsWith("reaction_hit") && !r.equals("reaction_hit_launched") || r.equals("reaction_guard_broken"));
        // Gojo's Infinity takes it for him, and he is off the ground: he only drifts with it.
        boolean floats = guard && clip.startsWith("guard_gojo");
        boolean sword = guard && (clip.startsWith("yuta_guard_katana") || clip.startsWith("miwa_guard"));

        float yaw = e.yBodyRot * DEG;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        for (Blow w : b.blows) {
            float ahead = (float) (w.dir.x * fx + w.dir.z * fz), right = (float) (w.dir.x * -fz + w.dir.z * fx);
            if (w.blocked) block(b, ahead, right, w.strength * (floats ? 0.4f : 1), id);
            else take(b, ahead, right, w.strength, id);
        }
        b.blows.clear();

        float dt = Float.isNaN(b.last) ? 0 : Mth.clamp(now - b.last, 0, 5);
        b.last = Float.isNaN(b.last) ? now : Math.max(b.last, now);
        for (float left = dt; left > 0; left -= 0.25f) for (Spring s : b.all) s.step(Math.min(0.25f, left));
        b.on = guard || hit ? 1 : Math.max(0, b.on - dt * 0.2f);
        b.wear = Math.max(0, b.wear - dt * MEND);
        b.wearShown += ((guard && !floats ? b.wear : 0) - b.wearShown) * Math.min(1, dt * 0.35f);
        walk(e, b, guard && !floats && e.onGround(), fx, fz, dt);
        if (b.on <= 0) {
            if (!guard && amount(id) < 0.5f && b.wear <= 0) BODIES.remove(id);
            return;
        }

        float k = b.on, tired = b.wearShown;
        // A guard about to go shakes.
        float shake = tired > 0.45f ? (tired - 0.45f) * 1.8f : 0, q = Mth.sin(now * 5.1f) * shake, q2 = Mth.sin(now * 3.7f + 1) * shake;
        Quaternionf hips0 = rot(f, Bone.HIPS);
        turn(f, Bone.HIPS, b.lean.x * 0.25f * k, b.turn.x * 0.3f * k, b.tip.x * 0.2f * k);
        turn(f, Bone.CHEST, (b.lean.x * 0.75f + tired * 11 + q * 0.8f) * k, (b.turn.x * 0.7f + q2) * k, (b.tip.x * 0.8f + q) * k);
        // (The head carries on where it was looking while the chest is turned under it, then whips after it.)
        turn(f, Bone.HEAD, (b.nod.x - b.lean.x * 0.4f - tired * 5) * k, (b.look.x - b.turn.x * 0.5f) * k, -b.tip.x * 0.4f * k);
        if (guard && !sword) {
            // Driven in: the elbow folds and the arm gives toward the body. (Two hands on a hilt move only with the chest.)
            float r1 = Math.max(-8, b.armR.x), l1 = Math.max(-8, b.armL.x), drop = tired * 21;
            turn(f, Bone.RIGHT_ARM, (r1 * 0.75f + drop + q * 1.6f) * k, 0, tired * 5 * k);
            turn(f, Bone.LEFT_ARM, (l1 * 0.75f + drop + q2 * 1.6f) * k, 0, -tired * 5 * k);
            turn(f, Bone.RIGHT_FOREARM, -r1 * 0.55f * k, 0, 0);
            turn(f, Bone.LEFT_FOREARM, -l1 * 0.55f * k, 0, 0);
        } else if (hit) {
            turn(f, Bone.RIGHT_ARM, -b.flail.x * 0.35f * k, 0, b.flail.x * k);
            turn(f, Bone.LEFT_ARM, -b.flail.x * 0.35f * k, 0, -b.flail.x * k);
        }
        float[] root = f.value[Clip.POS][Bone.ROOT.ordinal()];
        float dr = b.right.x * k, du = -(Math.max(-0.6f, b.down.x) + tired * 2.1f) * k, da = b.ahead.x * k;
        if (f.weight[Clip.POS][Bone.ROOT.ordinal()] > 0) {
            root[0] += dr;
            root[1] += du;
            root[2] += da;
            if (!floats) {
                Quaternionf hips1 = rot(f, Bone.HIPS);
                // (Pixels from right/up/forward to the model's own axes: all three point the other way.)
                Vector3f moved = new Vector3f(-dr, -du, -da);
                plant(f, hips0, hips1, moved, b, Bone.RIGHT_THIGH, Bone.RIGHT_SHIN, Bone.RIGHT_FOOT, -1.9f, 0, k);
                plant(f, hips0, hips1, moved, b, Bone.LEFT_THIGH, Bone.LEFT_SHIN, Bone.LEFT_FOOT, 1.9f, 0.5f, k);
            }
        }
    }

    /** A blow on the guard. {@code ahead}/{@code right}: the way it drives them. */
    private static void block(Body b, float ahead, float right, float s, int id) {
        float vary = 0.88f + 0.24f * hash(id, ++b.count), alt = b.count % 2 == 0 ? 1 : -1;
        s *= vary * 1.4f;
        b.ahead.kick(ahead * 2.4f * s);
        b.right.kick(right * 2.3f * s);
        b.down.kick(1.15f * s);
        b.lean.kick(ahead * 8.5f * s);
        b.nod.kick((3 - ahead * 5) * s);
        // The side it lands on is driven back, and turns the rest; square in front, one shoulder then the other.
        b.turn.kick((-right * 17 + alt * 5 * Math.abs(ahead)) * s);
        b.tip.kick(-right * 8 * s);
        b.look.kick(-right * 6 * s);
        // Pushed to their right: it came from the left, so the left arm took it.
        b.armL.kick((0.45f + 0.55f * right + (right > -0.4f && right < 0.4f && alt < 0 ? 0.3f : 0)) * 20 * s);
        b.armR.kick((0.45f - 0.55f * right + (right > -0.4f && right < 0.4f && alt > 0 ? 0.3f : 0)) * 20 * s);
    }

    /** A blow that got through. */
    private static void take(Body b, float ahead, float right, float s, int id) {
        b.count++;
        // What is still moving from the last ones carries into this one.
        s *= 0.9f + 0.2f * hash(id, b.count) + Math.min(0.35f, Math.abs(b.lean.x) * 0.012f + Math.abs(b.turn.x) * 0.008f);
        int where = ahead < -0.4f ? b.count % 3 : -1;
        float side = hash(id, b.count + 7) < 0.5f ? 1 : -1;
        float head = where == 0 ? 1.7f : where == 1 ? 0.3f : 1, spin = where == 2 ? 15 * side : 4 * side;
        b.ahead.kick(ahead * 2.6f * Math.min(1.2f, s));
        b.right.kick(right * 2.6f * s);
        b.down.kick((where == 1 ? 2 : 0.7f) * s);
        b.lean.kick(s > 1.2f ? ahead * 3 : (where == 1 ? 13 : ahead * 6) * s);
        // (The heavy flinches throw the head back themselves.)
        b.nod.kick(ahead * 11 * head * (s > 1.2f ? 0.25f : s));
        b.turn.kick((-right * 14 + spin * Math.abs(ahead)) * s);
        b.look.kick((-right * 12 + (where == 0 ? 14 * side : 0)) * s);
        b.tip.kick(-right * 9 * s);
        b.flail.kick((where == 1 ? 6 : 13) * s);
    }

    /** Which way they are walking with the guard up, and how far through a pair of steps they are. */
    private static void walk(LivingEntity e, Body b, boolean guard, double fx, double fz, float dt) {
        double dx = e.getX() - e.xo, dz = e.getZ() - e.zo, v = Math.sqrt(dx * dx + dz * dz);
        boolean go = guard && v > 0.012 && v < 0.5;
        float ease = Math.min(1, dt * 0.4f);
        b.moving += ((go ? 1 : 0) - b.moving) * ease;
        if (!go) return;
        b.goAhead += ((float) ((dx * fx + dz * fz) / v) - b.goAhead) * ease;
        b.goRight += ((float) ((dx * -fz + dz * fx) / v) - b.goRight) * ease;
        b.stride += dt * (float) v / (4 * STEP / 16);
    }

    /**
     * Puts a foot back where the clip had it after the hips moved ({@code moved}, model axes) and turned, plus its step if
     * they are walking. Thigh and shin are solved as two bones; the foot keeps its own pitch.
     */
    private static void plant(PoseFrame f, Quaternionf hips0, Quaternionf hips1, Vector3f moved, Body b, Bone thigh, Bone shin, Bone foot,
                              float side, float phase, float k) {
        if (f.weight[Clip.ROT][thigh.ordinal()] < 0.6f || f.weight[Clip.ROT][shin.ordinal()] < 0.6f) return;
        Quaternionf t = rot(f, thigh);
        float bend = f.value[Clip.ROT][shin.ordinal()][0];
        Vector3f ankle = t.transform(new Vector3f(0, THIGH + SHIN * Mth.cos(bend), SHIN * Mth.sin(bend)));
        Vector3f want = hips0.transform(new Vector3f(ankle).add(side, 0, 0)).sub(moved);
        if (b.moving > 0.02f) {
            float u = b.stride + phase;
            u -= Mth.floor(u);
            float off, lift = 0;
            if (u < 0.5f) off = STEP * (1 - 4 * u);
            else {
                float w = (u - 0.5f) * 2;
                off = STEP * (2 * w * w * (3 - 2 * w) - 1);
                lift = 1.3f * Mth.sin(Mth.PI * w);
            }
            float m = b.moving * k;
            want.add(-b.goRight * off * m, -lift * m, -b.goAhead * off * m);
        }
        new Quaternionf(hips1).conjugate().transform(want).sub(side, 0, 0);
        float d = Mth.clamp(want.length(), 3, THIGH + SHIN - 0.02f);
        float bend1 = (float) Math.acos(Mth.clamp((d * d - THIGH * THIGH - SHIN * SHIN) / (2 * THIGH * SHIN), -1, 1));
        float in0 = (float) Mth.atan2(SHIN * Mth.sin(bend), THIGH + SHIN * Mth.cos(bend)), in1 = (float) Mth.atan2(SHIN * Mth.sin(bend1), THIGH + SHIN * Mth.cos(bend1));
        Quaternionf t1 = new Quaternionf().rotationTo(ankle, want).mul(t).rotateX(in0 - in1);
        set(f, thigh, t1);
        f.value[Clip.ROT][shin.ordinal()][0] = bend1;
        float pitched = (float) (Mth.atan2(want.z, want.y) - Mth.atan2(ankle.z, ankle.y)) + (bend1 - bend) - (in1 - in0);
        float hip = f.value[Clip.ROT][Bone.HIPS.ordinal()][0] - hips0.getEulerAnglesZYX(new Vector3f()).x;
        f.value[Clip.ROT][foot.ordinal()][0] -= pitched + hip;
    }

    private static Quaternionf rot(PoseFrame f, Bone b) {
        float[] v = f.value[Clip.ROT][b.ordinal()];
        return new Quaternionf().rotationZYX(v[2], v[1], v[0]);
    }

    private static void set(PoseFrame f, Bone b, Quaternionf q) {
        Vector3f e = q.getEulerAnglesZYX(new Vector3f());
        float[] v = f.value[Clip.ROT][b.ordinal()];
        v[0] = e.x;
        v[1] = e.y;
        v[2] = e.z;
    }

    /** Turns a bone further (degrees), about the axes of the bone that carries it. */
    private static void turn(PoseFrame f, Bone b, float x, float y, float z) {
        if (f.weight[Clip.ROT][b.ordinal()] <= 0 || (x == 0 && y == 0 && z == 0)) return;
        // (An elbow only folds: its own hinge.)
        if (y == 0 && z == 0 && (b == Bone.RIGHT_FOREARM || b == Bone.LEFT_FOREARM)) {
            f.value[Clip.ROT][b.ordinal()][0] = Math.max(-150 * DEG, f.value[Clip.ROT][b.ordinal()][0] + x * DEG);
            return;
        }
        set(f, b, new Quaternionf().rotationZYX(z * DEG, y * DEG, x * DEG).mul(rot(f, b)));
    }

    private static float hash(int a, int b) {
        int h = a * 0x9E3779B1 ^ b * 0x85EBCA77;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        return ((h ^ h >>> 13) & 0xFFFF) / 65536f;
    }

}
