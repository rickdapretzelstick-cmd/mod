package dev.rick.jjk.client.curse;

import dev.rick.jjk.client.model.BbModel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;

/**
 * The shaggy curse's body: mostly one great soft weight, carried on two frog's legs. It is slow to get going and slow to stop; it flattens when it
 * comes down and is drawn out when it goes up; its fur, its eyes and its arms are late for everything it does ({@link KoBody} is the same idea for
 * somebody with bones). {@link ShaggyPoses} says how it means to hold itself. Pixels, its own axes (x to its left, y up, -z ahead), ticks, degrees.
 */
final class ShaggyBody implements KoWounds.Stands {
    static final float SCALE = KoBody.SCALE;
    static final String[] SIDE = {"left", "right"};
    static final String[] FUR = {"fringe", "fringe_left", "fringe_right", "beard", "hem_front", "hem_left", "hem_back", "hem_right", "shank_left", "shank_right"};
    /** How high the middle of it is (blocks), which is what it turns about. */
    private static final float MIDDLE = 1.03f, DOWN = 0.9f;
    private static final float SOLE = 1.95f, TOES = 2.4f;

    /** How it means to hold itself. */
    static final class Goal {
        final float[] hip = new float[3], body = new float[3];
        /** Each hand from its shoulder: out to its side, up, ahead; where its elbow goes; how its hand is turned; how closed it is. */
        final float[][] hand = new float[2][3], elbow = new float[2][3], wrist = new float[2][3];
        final float[] curl = new float[2], grip = new float[2];
        float wide, ahead;
        boolean air;
        final float[][] foot = new float[2][3];
        final float[] sole = new float[2];
        /** Its jaw: how far down (pixels). Its lids: how far they are open, upper and lower, of each eye (0 shut, 1 as it mostly is, 2 staring). */
        float jaw;
        final float[] lid = new float[2], lidLow = new float[2];
        /** Its eyes: where they go by themselves, and how much they mind you. */
        final float[] eyeX = new float[2], eyeY = new float[2];
        float looks, stalk;
        /** How much wider than high it makes itself (0: as it is). */
        float squash;
        float snap, trunk, turn;
        final Vector3f up = new Vector3f(), face = new Vector3f();
        /** Rolling: how fast (radians a tick; 0: it doesn't). */
        float roll;
        /** How much nearer the floor it lies than its legs would have it (blocks). */
        float sink;

        void hands(float out, float up, float ahead) {
            hand(0, out, up, ahead);
            hand(1, out, up, ahead);
        }

        void hand(int i, float out, float up, float ahead) {
            hand[i][0] = out;
            hand[i][1] = up;
            hand[i][2] = ahead;
        }

        void elbows(float out, float up, float ahead) {
            for (float[] e : elbow) {
                e[0] = out;
                e[1] = up;
                e[2] = ahead;
            }
        }

        void feet(float out, float up, float ahead) {
            for (float[] f : foot) {
                f[0] = out;
                f[1] = up;
                f[2] = ahead;
            }
        }
    }

    private static final class Foot {
        Vec3 at = Vec3.ZERO, from = Vec3.ZERO, to = Vec3.ZERO;
        float yaw, fromYaw, pitch, fromPitch, t, len, high, since;
        boolean up;
        final Vector3f hangs = new Vector3f(), goes = new Vector3f();
    }

    final RandomSource random;
    private final BbModel model;
    final Map<String, KoBody.Joint> joints = new HashMap<>();
    private final List<String> order = new ArrayList<>();
    private final Map<String, Vector3f[]> bones = new HashMap<>();
    private final Foot[] feet = {new Foot(), new Foot()};
    private final Vector3f[] hands = {new Vector3f(), new Vector3f()}, handV = {new Vector3f(), new Vector3f()};
    private final float[][] curl = new float[2][5], curlV = new float[2][5];
    final Vector3f hip = new Vector3f(), hipV = new Vector3f();
    final Goal goal = new Goal();
    final Map<String, float[]> rot = new HashMap<>(), pos = new HashMap<>(), scale = new HashMap<>();
    final Quaternionf q = new Quaternionf();
    private final Vector3f spin = new Vector3f();
    private float yawed, rolled;
    Vec3 root = Vec3.ZERO, middle = Vec3.ZERO, speed = Vec3.ZERO;
    private boolean air;
    private float sunk, squash, squashV, jaw, jawV;
    private final float[][] eye = new float[2][2];
    private final float[] lid = {1, 1}, lidLow = {1, 1}, blink = {99, 99}, blinkNext = {20, 37}, strayFor = new float[2], eyeWait = new float[2];
    private final float[][] strayTo = new float[2][2];
    UnaryOperator<Vec3> floor = v -> v;
    BiConsumer<Vec3, Float> step = (v, k) -> {};
    @Nullable Vec3 look;
    float clock, breath, effort;
    private float last = Float.NaN;
    boolean armed = true;

    ShaggyBody(BbModel model, long seed) {
        this.model = model;
        random = RandomSource.create(seed);
        joint("body", 0.11f, 0.40f, 0.12f, true);
        joint("crown", 0.30f, 0.50f, 0.10f, false);
        for (String f : FUR) joint(f, f.startsWith("fringe") ? 0.17f : f.startsWith("beard") ? 0.12f : 0.10f, f.startsWith("fringe") ? 0.24f : 0.19f, f.startsWith("fringe") ? 0.30f : 0.42f, false);
        for (String s : SIDE) {
            joint("stalk_" + s, 0.15f, 0.22f, 0.34f, false);
            joint("hand_" + s, 0.24f, 0.50f, 0.25f, false);
        }
    }

    private void joint(String bone, float stiff, float damp, float loose, boolean trunk) {
        var g = model.bones.get(bone);
        if (g == null) return;
        KoBody.Joint j = new KoBody.Joint(stiff, damp, loose, trunk);
        Vector3f sum = new Vector3f();
        int[] n = new int[1];
        centre(g, sum, n);
        if (n[0] > 0) sum.div(n[0]).sub(g.origin);
        else sum.set(0, -1, 0);
        sum.rotate(new Quaternionf().rotationZYX(g.rot.z, g.rot.y, g.rot.x));
        // (An eye stands on its stalk, whatever the stalk is hung by.)
        if (bone.startsWith("stalk")) sum.set(0, 2.4f, 0);
        j.arm.set(sum.lengthSquared() < 0.01f ? new Vector3f(0, -0.1f, 0) : sum);
        j.reach = Math.max(1, j.arm.length() * 2);
        joints.put(bone, j);
        order.add(bone);
    }

    private static void centre(BbModel.Group g, Vector3f sum, int[] n) {
        for (var c : g.cubes) {
            sum.add((c.from().x + c.to().x) / 2, (c.from().y + c.to().y) / 2, (c.from().z + c.to().z) / 2);
            n[0]++;
        }
        for (var k : g.children) centre(k, sum, n);
    }

    private KoBody.Joint j(String b) {
        return joints.get(b);
    }

    private Vector3f[] bone(String name) {
        return bones.computeIfAbsent(name, n -> {
            Vector3f[] b = model.bone(n);
            return b != null ? b : new Vector3f[] {new Vector3f(), new Vector3f()};
        });
    }

    float some(float a, float b) {
        return a + (b - a) * random.nextFloat();
    }

    float drift(float rate, float seed) {
        float t = clock * rate;
        return (Mth.sin(t + seed) + Mth.sin(t * 0.618f + seed * 2.3f) + Mth.sin(t * 1.73f + seed * 4.1f) * 0.5f) / 2.5f;
    }

    float breathing() {
        double k = breath % 1;
        return k < 0.36 ? KoBody.smooth((float) (k / 0.36)) * 2 - 1 : k < 0.84 ? 1 - 2 * KoBody.smooth((float) ((k - 0.36) / 0.48)) : -1;
    }

    Vector3f in(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z).rotate(new Quaternionf(q).conjugate());
    }

    Vec3 out(Vector3f v) {
        Vector3f o = new Vector3f(v).rotate(q);
        return new Vec3(o.x, o.y, o.z);
    }

    Vector3f here(Vec3 v) {
        return in(v.subtract(root)).div(SCALE);
    }

    Vec3 there(Vector3f v) {
        return root.add(out(new Vector3f(v).mul(SCALE)));
    }

    // ---------------------------------------------------------------- from one frame to the next

    void live(Vec3 at, float now) {
        float dt = now - last;
        Vec3 mid = at.add(0, MIDDLE, 0);
        if (Float.isNaN(last) || dt < 0 || dt > 25 || mid.distanceTo(middle) > 6) {
            start(mid);
            last = now;
            return;
        }
        if (dt < 0.01f) return;
        last = now;
        Vec3 v = mid.subtract(middle).scale(1 / dt), from = middle, sped = speed;
        speed = speed.lerp(v, Math.min(1, dt * 0.8));
        Vector3f jolt = in(speed.subtract(sped)).div(SCALE);
        if (jolt.length() > 12) jolt.normalize(12);
        jolted(jolt);
        int n = Math.max(1, Mth.ceil(dt / 0.25f));
        float h = dt / n;
        for (int i = 1; i <= n; i++) {
            middle = from.lerp(mid, i / (double) n);
            tick(h);
        }
        pose();
    }

    private void start(Vec3 mid) {
        middle = mid;
        speed = Vec3.ZERO;
        q.set(KoBody.turned(goal.face, goal.up));
        spin.zero();
        root = middle.subtract(out(new Vector3f(0, MIDDLE, 0)));
        air = goal.air;
        hip.set(goal.hip);
        hipV.zero();
        goals();
        for (KoBody.Joint j : joints.values()) System.arraycopy(j.to, 0, j.x, 0, 3);
        for (int i = 0; i < 2; i++) {
            feet[i].at = floor.apply(home(i, root));
            feet[i].yaw = (i == 0 ? 1 : -1) * 20;
            feet[i].up = false;
            feet[i].hangs.set(here(feet[i].at));
        }
        Matrix4f trunk = trunk();
        for (int i = 0; i < 2; i++) hands[i].set(meant(i, trunk));
        pose();
    }

    private void jolted(Vector3f jolt) {
        Vector3f back = new Vector3f(jolt).negate();
        for (String b : order) joints.get(b).pull(back, b.startsWith("fringe") || b.startsWith("hem") || b.startsWith("beard") || b.startsWith("shank") ? 0.26f : 0.15f);
        for (Vector3f v : handV) v.add(new Vector3f(back).mul(0.24f));
        hipV.add(back.x * 0.10f, Mth.clamp(back.y * 0.20f, -3, 2), back.z * 0.10f);
        // (What is soft is drawn out going up, and flattened when it stops coming down.)
        squashV += Mth.clamp(back.y * -0.020f, -0.14f, 0.20f);
        for (Foot f : feet) f.goes.add(new Vector3f(back).mul(0.2f));
    }

    /** It has been struck: there, that way ({@code power} 0 to 1). A wave goes through it. */
    void struck(Vec3 at, Vec3 dir, float power) {
        Vector3f p = here(at), d = in(dir).normalize(), f = new Vector3f(d).mul(0.5f + 1.3f * power);
        Vector3f r = new Vector3f(p).sub(0, 8, 0), t = r.length() > 10 ? r.normalize(10).cross(f) : r.cross(f);
        KoBody.Joint b = j("body");
        b.v[0] += Mth.clamp(t.x * 0.9f, -18, 18);
        b.v[1] += Mth.clamp(t.y * 1.2f, -22, 22);
        b.v[2] += Mth.clamp(t.z * 0.9f, -18, 18);
        hipV.add(d.x * (1 + 2.2f * power), -0.5f - power, d.z * (1 + 2.2f * power));
        squashV += 0.05f + 0.09f * power;
        for (String n : order) if (!n.equals("body")) joints.get(n).pull(new Vector3f(d).mul(4 * power + 1), -0.5f);
        for (int i = 0; i < 2; i++) {
            handV[i].add(new Vector3f(d).mul(1.5f + 4 * power)).add(0, 2 * power, 0);
            for (int n = 1; n <= 4; n++) curlV[i][n] -= some(4, 14) * power;
            blink[i] = -0.5f * i;
        }
    }

    void lands(float hard) {
        hipV.y -= 2.0f + 3.4f * hard;
        squashV += 0.10f + 0.13f * hard;
        j("body").v[0] -= 4 * hard;
        for (Vector3f v : handV) v.y -= 2 + 3 * hard;
        for (String n : FUR) j(n).v[0] += some(-3, 3) * hard;
        for (String s : SIDE) j("stalk_" + s).v[0] -= 11 * hard;
    }

    // ---------------------------------------------------------------- a quarter of a tick

    private void tick(float h) {
        clock += h;
        Vector3f was = new Vector3f(spin);
        if (goal.roll > 0) {
            // Over and over: about its own side, as far as the ground goes by under it.
            Quaternionf way = KoBody.turned(goal.face, new Vector3f(0, 1, 0));
            rolled += goal.roll * h;
            q.set(way).rotateX(-rolled);
            spin.zero();
        } else {
            rolled = 0;
            Quaternionf to = KoBody.turned(goal.face, goal.up), d = new Quaternionf(to).mul(new Quaternionf(q).conjugate());
            if (d.w < 0) d.set(-d.x, -d.y, -d.z, -d.w);
            float a = 2 * (float) Math.acos(Mth.clamp(d.w, -1, 1)), s = Mth.sqrt(Math.max(1e-9f, 1 - d.w * d.w));
            Vector3f err = a < 1e-3f ? new Vector3f() : new Vector3f(d.x, d.y, d.z).mul(a / s);
            spin.add(new Vector3f(err).mul(0.16f * goal.turn * h)).sub(new Vector3f(spin).mul(0.66f * Mth.sqrt(goal.turn) * h));
            float w = spin.length() * h;
            if (w > 1e-5f) q.premul(new Quaternionf().rotateAxis(w, new Vector3f(spin).normalize())).normalize();
        }
        Vector3f turns = new Vector3f(spin).sub(was).rotate(new Quaternionf(q).conjugate()).mul(57.3f), still = new Vector3f(spin).rotate(new Quaternionf(q).conjugate()).mul(-h * 0.55f);
        if (goal.roll > 0) still.set(goal.roll * h * 0.15f, 0, 0);
        sunk += (goal.sink - sunk) * Math.min(1, h * 0.7f);
        root = middle.subtract(out(new Vector3f(0, MIDDLE, 0))).subtract(0, sunk, 0);
        breath += h * Mth.lerp(effort, 1 / 62f, 1 / 17f);
        effort += (Mth.clamp((float) speed.length() * 1.5f, 0, 1) - effort) * h * 0.02f;
        goals();
        Vector3f wind = in(speed).div(SCALE).negate(), g = in(new Vec3(0, -DOWN, 0));
        if (!goal.air) g.y += DOWN;
        for (String b : order) {
            KoBody.Joint j = joints.get(b);
            if (!j.trunk) {
                j.pull(wind, 0.036f * h);
                j.pull(g, 0.16f * h);
                for (int i = 0; i < 3; i++) j.v[i] -= turns.get(i) * 0.5f * j.loose;
            }
            j.tick(h, j.trunk ? goal.trunk * goal.snap : 1);
            // (Fur doesn't go in where the rest of it is.)
            float most = b.startsWith("hem") || b.startsWith("shank") ? 50 : b.startsWith("stalk") ? 34 : b.startsWith("hand") ? 70 : b.equals("body") ? 60 : 38;
            for (int i = 0; i < 3; i++) if (Math.abs(j.x[i]) > most) {
                j.x[i] = Math.copySign(most, j.x[i]);
                j.v[i] *= -0.2f;
            }
        }
        inward("fringe", -6, true);
        inward("fringe_left", -6, true);
        inward("fringe_right", -6, true);
        inward("beard", -7, true);
        inward("hem_front", -8, true);
        inward("hem_back", 8, false);
        squashV += ((goal.squash - squash) * 0.20f - squashV * 0.26f) * h;
        squash = Mth.clamp(squash + squashV * h, -0.26f, 0.36f);
        jawV += ((goal.jaw - jaw) * 0.42f * goal.snap - jawV * 0.80f * Mth.sqrt(goal.snap)) * h;
        jaw = Math.max(-0.05f, jaw + jawV * h);
        eyes(h);
        feet(h);
        hips(h);
        arms(h, still, g, wind);
    }

    /** What hangs in front swings out freely, and in only so far. (Ahead is +.) */
    private void inward(String b, float most, boolean front) {
        KoBody.Joint j = j(b);
        if (front ? j.x[0] < most : j.x[0] > most) {
            j.x[0] = most;
            j.v[0] *= -0.3f;
        }
    }

    private void goals() {
        float b = breathing(), deep = 0.5f + effort;
        float yaw = 0, pitch = 0;
        if (look != null) {
            Vector3f d = here(look).sub(0, 22 + hip.y, -1);
            yaw = Mth.clamp((float) Math.atan2(-d.x, -d.z) * Mth.RAD_TO_DEG, -50, 50);
            pitch = Mth.clamp((float) Math.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG, -30, 30);
        }
        j("body").to(goal.body[0] + 1.3f * b * deep + pitch * 0.25f * goal.looks, goal.body[1] + yaw * 0.35f * goal.looks, goal.body[2]);
        j("crown").to(0, 0, 0);
        for (String f : FUR) {
            int n = f.length() + f.charAt(f.length() - 1);
            float way = f.equals("hem_back") || f.startsWith("shank") ? -1 : 1;
            j(f).to(way * (f.equals("hem_left") || f.equals("hem_right") ? 0 : 2.2f * b * deep + squash * 60) + 2.2f * drift(0.06f, n), 0, (f.equals("hem_left") ? 1 : f.equals("hem_right") ? -1 : 0) * (2.2f * b * deep + squash * 60) + 1.6f * drift(0.05f, n + 3));
        }
        for (int i = 0; i < 2; i++) {
            float m = i == 0 ? 1 : -1;
            j("stalk_" + SIDE[i]).to(goal.stalk + 2 * drift(0.05f, i * 5), 0, m * (-1.5f * b + 2 * drift(0.04f, 7 + i)));
            j("hand_" + SIDE[i]).to(goal.wrist[i][0] + Mth.clamp(handV[i].z * 5 + handV[i].y * 3, -46, 46), m * goal.wrist[i][1], m * goal.wrist[i][2] + Mth.clamp(-handV[i].x * 4, -30, 30));
        }
    }

    // ---- Its eyes: each goes where it likes, and is there at once; and they shut when they have to.

    private void eyes(float h) {
        for (int i = 0; i < 2; i++) {
            float m = i == 0 ? 1 : -1, yaw = 0, pitch = 0;
            if (look != null) {
                Vector3f d = here(look).sub(m * 7.6f, 22.4f + hip.y, -2.3f);
                KoBody.Joint t = j("body");
                yaw = (float) Math.atan2(-d.x, -d.z) * Mth.RAD_TO_DEG - t.x[1];
                pitch = (float) Math.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG - t.x[0];
            }
            strayFor[i] -= h;
            if (strayFor[i] < -some(30, 400)) {
                strayFor[i] = some(6, 24);
                strayTo[i][0] = some(-36, 36);
                strayTo[i][1] = some(-20, 20);
            }
            boolean off = strayFor[i] > 0 && goal.looks > 0.5f;
            float ty = Mth.clamp((off ? strayTo[i][0] : yaw * goal.looks) + goal.eyeY[i], -46, 46), tx = Mth.clamp((off ? strayTo[i][1] : pitch * goal.looks) + goal.eyeX[i], -32, 32);
            eyeWait[i] = Math.hypot(ty - eye[i][0], tx - eye[i][1]) > 3 ? eyeWait[i] - h : 0.5f + 0.5f * i;
            if (eyeWait[i] < 0) {
                eye[i][0] += (ty - eye[i][0]) * Math.min(1, 1.2f * h);
                eye[i][1] += (tx - eye[i][1]) * Math.min(1, 1.2f * h);
            }
            blink[i] += h;
            if ((blinkNext[i] -= h) < 0) {
                blink[i] = 0;
                blinkNext[i] = some(16, 110);
            }
            lid[i] += (goal.lid[i] + (off ? 0.35f : 0) - lid[i]) * Math.min(1, h * 0.55f);
            lidLow[i] += (goal.lidLow[i] - lidLow[i]) * Math.min(1, h * 0.55f);
        }
    }

    // ---- Its hands.

    private Matrix4f trunk() {
        put("body");
        pos.put("hips", new float[] {-hip.x, hip.y, hip.z});
        float s = Mth.clamp(squash, -0.24f, 0.34f);
        float b = 0.018f * (breathing() + 1) * (0.7f + effort);
        scale.put("body", new float[] {1 + s * 0.55f + b, 1 - s * 0.85f + b * 0.5f, 1 + s * 0.55f + b * 1.3f});
        return model.frame("body", posing());
    }

    private Vector3f shoulder(int i, Matrix4f t) {
        return t.transformPosition(new Vector3f(bone("arm_" + SIDE[i])[0]));
    }

    private Vector3f meant(int i, Matrix4f t) {
        float m = i == 0 ? 1 : -1;
        float[] o = goal.hand[i];
        return shoulder(i, t).add(new Vector3f(m * o[0], o[1], -o[2]).rotateY(j("body").x[1] * Mth.DEG_TO_RAD));
    }

    private void arms(float h, Vector3f still, Vector3f g, Vector3f wind) {
        Matrix4f t = trunk();
        float most = (bone("arm_left")[0].distance(bone("forearm_left")[0]) + bone("forearm_left")[0].distance(bone("hand_left")[0])) * 0.992f;
        for (int i = 0; i < 2; i++) {
            Vector3f p = hands[i], v = handV[i], to = meant(i, t), s = shoulder(i, t);
            p.add(new Vector3f(still).cross(new Vector3f(p).sub(0, 13, 0)));
            float w = goal.snap * goal.grip[i], k = 0.20f * w, d = 0.56f * Mth.sqrt(Math.max(0.2f, w));
            v.add(to.sub(p).mul(k * h)).sub(new Vector3f(v).mul(Math.min(0.9f / h, d) * h)).add(new Vector3f(g).mul(0.10f * h)).add(new Vector3f(wind).mul(0.008f * h));
            p.add(new Vector3f(v).mul(h));
            Vector3f r = new Vector3f(p).sub(s);
            if (r.length() > most) {
                r.normalize();
                float outward = v.dot(r);
                if (outward > 0) v.sub(new Vector3f(r).mul(outward));
                p.set(s).add(r.mul(most));
            }
            for (int n = 1; n <= 4; n++) {
                float want = goal.curl[i] * (n == 4 ? 0.7f : 1) + 6 * drift(0.10f, i * 3 - n * 0.8f);
                curlV[i][n] += ((want - curl[i][n]) * (0.44f - 0.04f * n) - curlV[i][n] * 0.8f) * h;
                curl[i][n] = Mth.clamp(curl[i][n] + curlV[i][n] * h, -44, 74);
            }
        }
    }

    private void arm(int i, Matrix4f t) {
        String n = SIDE[i];
        float m = i == 0 ? 1 : -1;
        Vector3f[] A = bone("arm_" + n), E = bone("forearm_" + n), H = bone("hand_" + n);
        Matrix4f back = new Matrix4f(t).invert();
        Vector3f to = back.transformPosition(new Vector3f(hands[i])).sub(A[0]);
        float a = A[0].distance(E[0]), b = E[0].distance(H[0]), len = Mth.clamp(to.length(), Math.abs(a - b) + 2.2f, (a + b) * 0.992f);
        to.normalize();
        float[] e = goal.elbow[i];
        Vector3f pole = back.transformDirection(new Vector3f(m * e[0], e[1], -e[2])), side = new Vector3f(pole).sub(new Vector3f(to).mul(pole.dot(to)));
        if (side.lengthSquared() < 1e-3f) side.set(m, 0, 0).sub(new Vector3f(to).mul(to.x * m));
        side.normalize();
        float cos = Mth.clamp((a * a + len * len - b * b) / (2 * a * len), -1, 1), sin = Mth.sqrt(1 - cos * cos);
        Vector3f up = new Vector3f(to).mul(cos).add(new Vector3f(side).mul(sin)).normalize(), bend = new Vector3f(to).mul(len).sub(new Vector3f(up).mul(a));
        bend.sub(new Vector3f(up).mul(bend.dot(up)));
        if (bend.lengthSquared() < 1e-5f) bend.set(side).negate();
        bend.normalize();
        Vector3f y = new Vector3f(up).negate(), z = new Vector3f(bend).negate(), x = new Vector3f(y).cross(z);
        Vector3f r = new Quaternionf().setFromNormalized(new Matrix3f(x, y, z)).getEulerAnglesZYX(new Vector3f());
        float elbow = Mth.PI - (float) Math.acos(Mth.clamp((a * a + b * b - len * len) / (2 * a * b), -1, 1));
        rot.put("arm_" + n, new float[] {A[1].x - r.x, A[1].y - r.y, r.z - A[1].z});
        rot.put("forearm_" + n, new float[] {E[1].x - elbow, E[1].y, -E[1].z});
        // (Its palm down, or wherever the pose will have it: from there its own weight turns it.)
        KoBody.Joint j = j("hand_" + n);
        rot.put("hand_" + n, new float[] {H[1].x - j.x[0] * Mth.DEG_TO_RAD, H[1].y - j.x[1] * Mth.DEG_TO_RAD, j.x[2] * Mth.DEG_TO_RAD - H[1].z});
        for (int f = 1; f <= 4; f++) {
            float c = curl[i][f] * Mth.DEG_TO_RAD;
            rot.put("finger_" + n + "_" + f, new float[] {-c, 0, m * (f == 4 ? 0 : (2 - f) * Math.max(0, -curl[i][f]) * 0.5f) * Mth.DEG_TO_RAD});
            rot.put("claw_" + n + "_" + f, new float[] {-c * 0.9f, 0, 0});
        }
    }

    // ---- Its feet, and what is over them.

    private Vec3 home(int i, Vec3 at) {
        float m = i == 0 ? 1 : -1;
        return at.add(out(new Vector3f(m * goal.wide + hip.x * 0.3f, 0, -3.0f - m * goal.ahead).mul(SCALE)));
    }

    private void feet(float h) {
        if (goal.air != air) {
            air = goal.air;
            for (int i = 0; i < 2; i++) {
                Foot f = feet[i];
                if (air) {
                    f.hangs.set(here(f.at));
                    f.goes.set(in(speed).div(SCALE)).negate();
                } else {
                    f.at = f.from = there(f.hangs);
                    f.to = floor.apply(home(i, root));
                    f.up = true;
                    f.t = 0;
                    f.len = 1.6f;
                    f.high = 0;
                    f.fromYaw = f.yaw;
                    f.fromPitch = f.pitch;
                }
            }
        }
        if (air) {
            for (int i = 0; i < 2; i++) {
                Foot f = feet[i];
                float m = i == 0 ? 1 : -1;
                Vector3f to = new Vector3f(m * goal.foot[i][0], goal.foot[i][1], -goal.foot[i][2]).add(0, 7.2f + hip.y, 0);
                f.goes.add(to.sub(f.hangs).mul(0.24f * goal.snap * h)).sub(new Vector3f(f.goes).mul(0.52f * Mth.sqrt(goal.snap) * h));
                f.hangs.add(new Vector3f(f.goes).mul(h));
                f.at = there(f.hangs);
                f.pitch += (goal.sole[i] - f.pitch) * Math.min(1, h * 0.4f);
                f.yaw += (m * 16 - f.yaw) * Math.min(1, h * 0.3f);
            }
            return;
        }
        float turned = new Vector3f(spin).rotate(new Quaternionf(q).conjugate()).y * 57.3f * h, fast = (float) speed.horizontalDistance();
        Vec3 dir = fast < 0.02f ? Vec3.ZERO : speed.multiply(1, 0, 1).scale(1 / fast);
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i], o = feet[1 - i];
            float m = i == 0 ? 1 : -1;
            f.since += h;
            if (f.up) {
                f.t += h;
                float k = Math.min(1, f.t / f.len);
                if (k < 0.75f) f.to = floor.apply(home(i, root.add(speed.scale(f.len - f.t))).add(dir.scale(Math.min(0.35, fast))));
                float e = KoBody.smooth(Mth.clamp((k - 0.05f) / 0.9f, 0, 1));
                f.at = f.from.lerp(f.to, e).add(0, f.high * SCALE * Mth.sin(Mth.PI * k), 0);
                f.yaw = f.fromYaw + (m * 20 - f.fromYaw) * e;
                f.pitch = k < 0.4f ? Mth.lerp(KoBody.smooth(k / 0.4f), f.fromPitch, 26) : Mth.lerp(KoBody.smooth((k - 0.4f) / 0.6f), 26, 0);
                if (k >= 1) {
                    f.up = false;
                    f.at = f.to;
                    f.since = 0;
                    // (Flap.)
                    hipV.y -= 0.5f;
                    squashV += 0.015f;
                    step.accept(f.at, 0.35f);
                }
                continue;
            }
            f.yaw += turned;
            f.pitch += (0 - f.pitch) * Math.min(1, h * 0.7f);
            Vec3 d = f.at.subtract(home(i, root));
            float away = (float) (d.horizontalDistance() / SCALE), over = Math.abs((float) d.y / SCALE);
            if (over > 4) away = 20;
            if (away > 16 || !o.up && f.since > 1 && (away > 3 || Math.abs(f.yaw - m * 20) > 26) && o.since > 1.5f) {
                f.up = true;
                f.t = 0;
                f.len = away > 16 ? 2 : Mth.lerp(Mth.clamp(fast / 0.3f, 0, 1), 5, 3.2f);
                f.from = f.at;
                f.fromYaw = f.yaw;
                f.fromPitch = f.pitch;
                f.high = 1.5f + 0.3f * Math.min(5, away);
            }
        }
    }

    private void hips(float h) {
        float room = 99, thigh = bone("leg_left")[0].distance(bone("shin_left")[0]), shin = bone("shin_left")[0].distance(bone("foot_left")[0]), leg = (thigh + shin) * 0.985f;
        if (!air) for (int i = 0; i < 2; i++) {
            if (feet[i].up) continue;
            Vector3f d = here(feet[i].at);
            float x = d.x - hip.x - (i == 0 ? 4.6f : -4.6f), z = d.z - hip.z;
            room = Math.min(room, SOLE + d.y + Mth.sqrt(Math.max(16, leg * leg - x * x - z * z)) - 7.2f);
        }
        float w = goal.trunk * goal.snap, k = 0.13f * w, c = 0.44f * Mth.sqrt(w);
        float side = air || feet[0].up == feet[1].up ? 0 : feet[0].up ? -1 : 1;
        hipV.x += ((goal.hip[0] + side * 1.3f - hip.x) * k - hipV.x * c) * h;
        hipV.y += ((Math.min(goal.hip[1], room) - hip.y) * (k + 0.04f) - hipV.y * c) * h;
        hipV.z += ((goal.hip[2] - hip.z) * k - hipV.z * c) * h;
        hip.add(new Vector3f(hipV).mul(h));
        // (On its behind is as far down as it goes.)
        if (!air && hip.y < -2.4f) {
            hip.y = -2.4f;
            hipV.y = Math.max(0, hipV.y * -0.2f);
        }
        if (hip.y > room) {
            hip.y = Mth.lerp(Math.min(1, h * 1.5f), hip.y, room);
            hipV.y = Math.min(hipV.y, 0);
        }
    }

    private void leg(int i) {
        float m = i == 0 ? 1 : -1;
        String s = SIDE[i];
        Foot f = feet[i];
        Vector3f[] T = bone("leg_" + s), S = bone("shin_" + s), F = bone("foot_" + s);
        float a = Math.max(0, f.pitch) * Mth.DEG_TO_RAD, yaw = f.yaw * Mth.DEG_TO_RAD;
        Vector3f toe = new Vector3f(Mth.sin(yaw), 0, -Mth.cos(yaw)), want = here(f.at);
        want.add(0, SOLE + TOES * Mth.sin(a), 0).add(toe.x * TOES * (1 - Mth.cos(a)), 0, toe.z * TOES * (1 - Mth.cos(a)));
        Vector3f d = want.sub(new Vector3f(T[0]).add(hip));
        Vector3f k = new Vector3f(S[0]).sub(T[0]), c = new Vector3f(F[0]).sub(S[0]);
        float far = d.length(), lo = -2.75f, hi = -0.04f;
        for (int n = 0; n < 16; n++) {
            float mid = (lo + hi) / 2;
            if (new Vector3f(c).rotateX(mid).add(k).length() < far) lo = mid;
            else hi = mid;
        }
        float knee = (lo + hi) / 2;
        Vector3f v = new Vector3f(c).rotateX(knee).add(k);
        d.mul(v.length() / Math.max(0.01f, far));
        // (A frog's: its knees are out to the side.)
        float y = -m * (air ? 30 : 42) * Mth.DEG_TO_RAD, cb = Mth.cos(y), sb = Mth.sin(y);
        float uz = (d.z + sb * v.x) / cb, r = (float) Math.hypot(v.y, v.z), phi = (float) Math.atan2(v.y, v.z), p = (float) Math.acos(Mth.clamp(uz / r, -1, 1));
        float x1 = phi + p, x2 = phi - p, y1 = v.y * Mth.cos(x1) - v.z * Mth.sin(x1), y2 = v.y * Mth.cos(x2) - v.z * Mth.sin(x2), x = y1 < y2 ? x1 : x2, uy = Math.min(y1, y2);
        x = Mth.wrapDegrees(x * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        float ux = cb * v.x + sb * uz;
        float z = Mth.wrapDegrees((float) (Math.atan2(d.y, d.x) - Math.atan2(uy, ux)) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        rot.put("leg_" + s, new float[] {T[1].x - x, T[1].y - y, z - T[1].z});
        rot.put("shin_" + s, new float[] {S[1].x - knee, S[1].y, -S[1].z});
        Quaternionf above = new Quaternionf().rotationZYX(z, y, x).mul(new Quaternionf().rotationX(knee));
        Vector3f e = above.conjugate().mul(new Quaternionf().rotationZYX(0, -yaw, -f.pitch * Mth.DEG_TO_RAD)).getEulerAnglesZYX(new Vector3f());
        rot.put("foot_" + s, new float[] {F[1].x - e.x, F[1].y - e.y, e.z - F[1].z});
    }

    // ---------------------------------------------------------------- how that leaves it

    private void put(String bone) {
        KoBody.Joint j = joints.get(bone);
        rot.put(bone, new float[] {-j.x[0] * Mth.DEG_TO_RAD, -j.x[1] * Mth.DEG_TO_RAD, j.x[2] * Mth.DEG_TO_RAD});
    }

    private static float shut(float t) {
        return t < 0 || t > 4.4f ? 0 : t < 1.4f ? KoBody.smooth(t / 1.4f) : 1 - KoBody.smooth((t - 1.7f) / 2.7f);
    }

    private void pose() {
        for (String b : order) put(b);
        Matrix4f t = trunk();
        for (int i = 0; i < 2; i++) {
            String s = SIDE[i];
            arm(i, t);
            leg(i);
            if (!armed && i == 1) scale.put("forearm_right", new float[] {0, 0, 0});
            rot.put("eyeball_" + s, new float[] {-eye[i][1] * Mth.DEG_TO_RAD, -eye[i][0] * Mth.DEG_TO_RAD, 0});
            // (1 is how they were made; 0 is shut.)
            float k = shut(blink[i]), up = Mth.lerp(k, lid[i], 0), low = Mth.lerp(k, lidLow[i], 0.1f);
            rot.put("lid_" + s, new float[] {-(up - 1) * (up > 1 ? 34 : 22) * Mth.DEG_TO_RAD, 0, 0});
            rot.put("lid_low_" + s, new float[] {(low - 1) * (low > 1 ? 24 : 27) * Mth.DEG_TO_RAD, 0, 0});
        }
        pos.put("jaw", new float[] {0, -jaw, -Math.min(0.5f, 0.5f * jaw)});
    }

    BbModel.Posing posing() {
        return new KoBody.Held(rot, pos, scale);
    }

    BbModel.Posing kept() {
        return new KoBody.Held(Map.copyOf(rot), Map.copyOf(pos), Map.copyOf(scale));
    }

    @Override
    public Matrix4f place(Vec3 about) {
        return new Matrix4f().translate((float) (root.x - about.x), (float) (root.y - about.y), (float) (root.z - about.z)).rotate(q).scale(SCALE);
    }

    @Override
    public Vec3 middle() {
        return middle;
    }
}
