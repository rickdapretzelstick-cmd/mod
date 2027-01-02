package dev.rick.jjk.client.curse;

import dev.rick.jjk.client.bearer.Alive;
import dev.rick.jjk.client.model.BbModel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * Ko-Guy's body: what he weighs, and what that does to him. {@link KoPoses} says how he means to hold himself; nothing of him is ever simply
 * there. His hands and his feet are weights on springs; every joint of him is one that turns; and whatever he does as a whole (a leap, a
 * landing, a turn) pulls at all of them the other way, and so does the air he goes through, and so does down, wherever that is for him just
 * now. His feet stay where he put them, on floor, wall or ceiling, till he has to take a step, and his knees bend for it.
 *
 * <p>All of it in his model's pixels and in his own axes (x to his left, y up from what he stands on, -z ahead); ticks.
 */
final class KoBody implements KoWounds.Stands {
    /** A head taller than the Finger Bearer, bent over as he is. */
    static final float SCALE = Alive.SCALE * 1.18f;
    static final String[] SIDE = {"left", "right"}, ARM = {"_left", "_right", "_low_left", "_low_right"};
    private static final float HIP = 14.5f, LEG = 16.35f, SOLE = 1.55f, TOES = 2.8f, MIDDLE = 1.25f;
    /** How hard down pulls (pixels a tick, a tick). */
    private static final float DOWN = 0.9f;

    /** How he means to hold himself: put to rights every frame, and then changed by whatever he is at. */
    static final class Goal {
        /** His hips, from where they are when he stands: to the side, up, back; and how they are turned (degrees). */
        final float[] hip = new float[3], body = new float[3], torso = new float[3], neck = new float[3], head = new float[3];
        /** How much his head minds where you are. */
        float looks = 1;
        /** Each hand from its shoulder: out to its side, up, ahead; where its elbow goes; how closed it is (degrees); how it is turned. */
        final float[][] hand = new float[4][3], elbow = new float[4][3], wrist = new float[4][3];
        final float[] curl = new float[4], grip = new float[4];
        /** Feet: how far apart, how far one is ahead of the other (left +), and out of step with the ground altogether (in the air). */
        float wide, ahead;
        boolean air;
        final float[][] foot = new float[2][3];
        final float[] sole = new float[2];
        /** Wings: how far out (0 folded, 1 as he carries them, 2 flat out), how far up, and how hard they beat (degrees). */
        float open, lift, beat;
        /** Tail: every ring of it, back and up (-) or down (+), and over to one side; the sting; how long it is; how far it is held to where it is stuck. */
        float tail, tailRoot, tailSide, sting, pin, tailLong = 1;
        float jaw, tongue, feel;
        /** How quickly he does as he means to: of everything, and of his trunk; 1 as a rule. */
        float snap, trunk;
        /** What is under him: how far his middle is from it (blocks); which way his up is, and how hard he turns to it. */
        float off;
        final Vector3f up = new Vector3f(), ahead3 = new Vector3f();
        float turn;

        void hand(int i, float out, float up, float ahead) {
            hand[i][0] = out;
            hand[i][1] = up;
            hand[i][2] = ahead;
        }

        void hands(int from, float out, float up, float ahead) {
            hand(from, out, up, ahead);
            hand(from + 1, out, up, ahead);
        }

        void elbow(int i, float out, float up, float ahead) {
            elbow[i][0] = out;
            elbow[i][1] = up;
            elbow[i][2] = ahead;
        }

        void elbows(int from, float out, float up, float ahead) {
            elbow(from, out, up, ahead);
            elbow(from + 1, out, up, ahead);
        }

        void feet(float out, float up, float ahead) {
            for (float[] f : foot) {
                f[0] = out;
                f[1] = up;
                f[2] = ahead;
            }
        }
    }

    /** A joint: three ways it turns, each a weight on a spring. */
    static final class Joint {
        final float[] x = new float[3], v = new float[3], to = new float[3];
        final float stiff, damp, loose;
        /** Whether his trunk is what this is part of. */
        final boolean trunk;
        /** From where it turns to the middle of what hangs on it, in the axes of what it is on (pixels), and how far that is. */
        final Vector3f arm = new Vector3f();
        float reach = 1;

        Joint(float stiff, float damp, float loose, boolean trunk) {
            this.stiff = stiff;
            this.damp = damp;
            this.loose = loose;
            this.trunk = trunk;
        }

        void to(float a, float b, float c) {
            to[0] = a;
            to[1] = b;
            to[2] = c;
        }

        void tick(float h, float quick) {
            float s = stiff * quick, d = damp * Mth.sqrt(quick);
            for (int i = 0; i < 3; i++) {
                v[i] += ((to[i] - x[i]) * s - v[i] * d) * h;
                x[i] += v[i] * h;
            }
        }

        /** Something pulls at it that way. */
        void pull(Vector3f force, float k) {
            float s = k * loose * 57.3f / Math.max(2, reach);
            Vector3f t = new Vector3f(arm).normalize().cross(force).mul(s);
            v[0] += t.x;
            v[1] += t.y;
            v[2] += t.z;
        }
    }

    private static final class Foot {
        /** In the world: where it is, and, in the air, where from and to; and which way its toes are. */
        Vec3 at = Vec3.ZERO, from = Vec3.ZERO, to = Vec3.ZERO;
        float yaw, fromYaw, toYaw, pitch, fromPitch, t, len, high, since;
        boolean up;
        /** In his own axes, when he isn't standing on anything. */
        final Vector3f hangs = new Vector3f(), goes = new Vector3f();
    }

    final RandomSource random;
    final Map<String, Joint> joints = new HashMap<>();
    private final List<String> order = new ArrayList<>();
    private final Foot[] feet = {new Foot(), new Foot()};
    private final Vector3f[] hands = new Vector3f[4], handV = new Vector3f[4];
    private final float[][] curl = new float[4][6], curlV = new float[4][6], tip = new float[4][6];
    /** His hips: where, and how fast. */
    final Vector3f hip = new Vector3f(), hipV = new Vector3f();
    final Goal goal = new Goal();
    final Map<String, float[]> rot = new HashMap<>(), pos = new HashMap<>(), scale = new HashMap<>();
    private final Map<String, Vector3f[]> bones = new HashMap<>();
    private final BbModel model;

    /** Where he is turned, and how he is turning (radians a tick, in the world). */
    final Quaternionf q = new Quaternionf();
    private final Vector3f spin = new Vector3f();
    /** Under his feet (the world), and his middle; how fast that goes (blocks a tick). */
    Vec3 root = Vec3.ZERO, middle = Vec3.ZERO, speed = Vec3.ZERO;
    private float off = MIDDLE, pin;
    private boolean air;
    /** On the floor, and where that is, for a place near him; which way it faces is {@link #ground}. */
    BiFunction<Vec3, Vec3, Vec3> floor = (v, n) -> v;
    BiConsumer<Vec3, Float> step = (v, k) -> {};
    Vec3 ground = new Vec3(0, 1, 0);
    @Nullable Vec3 look, stuck;
    float clock, breath, effort, flap, stretch = 1, legs;
    private float stretchV;
    private float last = Float.NaN;
    boolean tailed = true;
    /** How many ticks he is in the air this time. */
    float flight = 8;
    /** How much nearer the floor than his feet would have him (blocks): he is lying on it. One finger is out: of his left hand (1), or his right (-1). */
    float sink, point;
    private float sunk;

    /** Which of his legs is ahead: his left (+1), or his right (-1). */
    float stride() {
        return Mth.clamp((here(feet[1].at).z - here(feet[0].at).z) / 13, -1.2f, 1.2f);
    }

    KoBody(BbModel model, long seed) {
        this.model = model;
        random = RandomSource.create(seed);
        joint("body", 0.20f, 0.66f, 0.15f, true);
        joint("torso", 0.17f, 0.58f, 0.32f, true);
        joint("neck", 0.30f, 0.80f, 0.30f, true);
        joint("head", 0.36f, 0.84f, 0.26f, true);
        joint("hood", 0.16f, 0.36f, 0.35f, false);
        joint("jaw", 0.42f, 0.78f, 0.25f, false);
        joint("tongue", 0.14f, 0.26f, 0.5f, false);
        for (String s : SIDE) {
            for (int i = 1; i <= 3; i++) joint("feeler_" + s + "_" + i, 0.16f - 0.03f * i, 0.20f, 0.16f + 0.05f * i, false);
            for (String w : new String[] {"wing", "wing_low"}) {
                joint(w + "_" + s, 0.30f, 0.60f, 0.25f, false);
                joint(w + "_tip_" + s, 0.22f, 0.34f, 0.30f, false);
            }
        }
        for (String a : ARM) joint("hand" + a, 0.26f, 0.52f, 0.30f, false);
        // (The further down it, the later it hears of anything, and the longer it goes on about it.)
        for (int i = 1; i <= 5; i++) joint("tail_" + i, 0.13f - 0.014f * i, 0.34f - 0.03f * i, 0.20f + 0.05f * i, false);
        joint("stinger", 0.09f, 0.20f, 0.4f, false);
        for (int i = 0; i < 4; i++) {
            hands[i] = new Vector3f();
            handV[i] = new Vector3f();
        }
    }

    private void joint(String bone, float stiff, float damp, float loose, boolean trunk) {
        var g = model.bones.get(bone);
        if (g == null) return;
        Joint j = new Joint(stiff, damp, loose, trunk);
        Vector3f sum = new Vector3f();
        int[] n = new int[1];
        centre(g, sum, n);
        if (n[0] > 0) sum.div(n[0]).sub(g.origin);
        else sum.set(0, -1, 0);
        sum.rotate(new Quaternionf().rotationZYX(g.rot.z, g.rot.y, g.rot.x));
        j.arm.set(sum);
        if (sum.lengthSquared() < 0.01f) j.arm.set(0, -0.1f, 0);
        j.reach = Math.max(1, sum.length() * 2);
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

    Joint j(String bone) {
        return joints.get(bone);
    }

    Vector3f[] bone(String name) {
        return bones.computeIfAbsent(name, n -> {
            Vector3f[] b = model.bone(n);
            return b != null ? b : new Vector3f[] {new Vector3f(), new Vector3f()};
        });
    }

    float some(float a, float b) {
        return a + (b - a) * random.nextFloat();
    }

    static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Never the same twice: three waves that don't fit one another. */
    float drift(float rate, float seed) {
        float t = clock * rate;
        return (Mth.sin(t + seed) + Mth.sin(t * 0.618f + seed * 2.3f) + Mth.sin(t * 1.73f + seed * 4.1f) * 0.5f) / 2.5f;
    }

    /** A direction in the world, in his own axes. */
    Vector3f in(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z).rotate(new Quaternionf(q).conjugate());
    }

    Vec3 out(Vector3f v) {
        Vector3f o = new Vector3f(v).rotate(q);
        return new Vec3(o.x, o.y, o.z);
    }

    /** A place in the world, in his own (pixels), and back. */
    Vector3f here(Vec3 v) {
        return in(v.subtract(root)).div(SCALE);
    }

    Vec3 there(Vector3f v) {
        return root.add(out(new Vector3f(v).mul(SCALE)));
    }

    static Quaternionf turned(Vector3f ahead, Vector3f up) {
        Vector3f u = new Vector3f(up).normalize(), f = new Vector3f(ahead).sub(new Vector3f(u).mul(ahead.dot(u)));
        if (f.lengthSquared() < 1e-4f) f.set(Math.abs(u.y) > 0.9f ? new Vector3f(0, 0, 1) : new Vector3f(0, -1, 0)).sub(new Vector3f(u).mul(Math.abs(u.y) > 0.9f ? u.z : -u.y));
        f.normalize();
        Vector3f x = new Vector3f(f).cross(u);
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, u, new Vector3f(f).negate()));
    }

    // ---------------------------------------------------------------- from one frame to the next

    /** {@code at}: where the game has him, now ({@code now}: his own ticks). {@link #goal} says the rest. */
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
        // What has just been done to the whole of him, every part of him hears of: it would rather have stayed as it was.
        Vector3f jolt = in(speed.subtract(sped)).div(SCALE);
        if (jolt.length() > 14) jolt.normalize(14);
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
        q.set(turned(goal.ahead3, goal.up));
        spin.zero();
        off = goal.off;
        root = middle.subtract(out(new Vector3f(0, off, 0)));
        air = goal.air;
        hip.set(goal.hip);
        hipV.zero();
        goals();
        for (String b : order) {
            Joint j = joints.get(b);
            System.arraycopy(j.to, 0, j.x, 0, 3);
        }
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i];
            f.at = floor.apply(home(i, root), ground);
            f.yaw = (i == 0 ? 1 : -1) * 20;
            f.up = false;
            f.hangs.set(here(f.at));
        }
        Matrix4f torso = trunk();
        for (int i = 0; i < 4; i++) hands[i].set(meant(i, torso));
        pose();
    }

    private void jolted(Vector3f jolt) {
        Vector3f back = new Vector3f(jolt).negate();
        for (String b : order) joints.get(b).pull(back, goal.air ? 0.10f : 0.16f);
        for (int i = 0; i < 4; i++) handV[i].add(new Vector3f(back).mul(0.24f));
        hipV.add(back.x * 0.10f, Mth.clamp(back.y * 0.22f, -3, 2), back.z * 0.10f);
        for (Foot f : feet) f.goes.add(new Vector3f(back).mul(0.2f));
    }

    /** He has been struck: there, that way ({@code power} 0 to 1). What was hit goes with it, and the rest of him after that. */
    void struck(Vec3 at, Vec3 dir, float power) {
        Vector3f p = here(at), d = in(dir).normalize(), f = new Vector3f(d).mul(0.5f + 1.3f * power);
        for (String b : new String[] {"body", "torso", "neck", "head", "hood", "jaw"}) {
            Joint j = joints.get(b);
            Matrix4f m = model.frame(b, posing());
            if (m == null) continue;
            Vector3f o = m.transformPosition(new Vector3f(bone(b)[0])), r = new Vector3f(p).sub(o);
            // (Below where it turns it is the rest of him that goes.)
            float near = Mth.clamp(1.4f - Math.max(0, r.length() - j.reach) / 9, 0, 1.4f);
            Vector3f t = r.length() > 9 ? r.normalize(9).cross(f) : r.cross(f);
            float k = near * (b.equals("body") ? 1.1f : b.equals("torso") ? 2.1f : 2.9f);
            j.v[0] += Mth.clamp(t.x * k, -34, 34);
            j.v[1] += Mth.clamp(t.y * k, -34, 34);
            j.v[2] += Mth.clamp(t.z * k, -34, 34);
        }
        hipV.add(d.x * (1 + 2.6f * power), -0.5f - 1.5f * power, d.z * (1 + 2.6f * power));
        for (int i = 0; i < 4; i++) {
            float near = Mth.clamp(1.3f - hands[i].distance(p) / 16, 0.3f, 1.3f);
            handV[i].add(new Vector3f(d).mul((2 + 5 * power) * near)).add(some(-1, 1), some(0, 2) * power, some(-1, 1));
            for (int n = 1; n <= 5; n++) curlV[i][n] -= some(4, 14) * power;
        }
        for (int i = 1; i <= 5; i++) joints.get("tail_" + i).pull(new Vector3f(d).mul(5 * power), -0.3f);
        for (String s : SIDE) for (int i = 1; i <= 3; i++) joints.get("feeler_" + s + "_" + i).pull(new Vector3f(d).mul(5 * power), -0.3f);
    }

    /** The further he is through with one thing... (A landing: he goes down into his knees by as much as he came.) */
    void lands(float hard) {
        hipV.y -= 2.2f + 3.4f * hard;
        joints.get("torso").v[0] -= 5 + 7 * hard;
        joints.get("head").v[0] -= 6 * hard;
        for (int i = 0; i < 4; i++) handV[i].y -= 2 + 3 * hard;
        for (int i = 1; i <= 5; i++) joints.get("tail_" + i).v[0] += (6 + 7 * hard) * (i < 3 ? 1 : 0.6f);
        for (String s : SIDE) for (String w : new String[] {"wing_", "wing_low_"}) joints.get(w + s).v[2] -= (s.equals("left") ? 1 : -1) * (7 + 9 * hard);
    }

    // ---------------------------------------------------------------- a quarter of a tick

    private void tick(float h) {
        clock += h;
        // ---- All of him: turned the way he means to be; he has to get going, and to stop.
        Quaternionf to = turned(goal.ahead3, goal.up), d = new Quaternionf(to).mul(new Quaternionf(q).conjugate());
        if (d.w < 0) d.set(-d.x, -d.y, -d.z, -d.w);
        float a = 2 * (float) Math.acos(Mth.clamp(d.w, -1, 1)), s = Mth.sqrt(Math.max(1e-9f, 1 - d.w * d.w));
        Vector3f err = a < 1e-3f ? new Vector3f() : new Vector3f(d.x, d.y, d.z).mul(a / s), was = new Vector3f(spin);
        spin.add(new Vector3f(err).mul(0.20f * goal.turn * h)).sub(new Vector3f(spin).mul(0.74f * Mth.sqrt(goal.turn) * h));
        float w = spin.length() * h;
        if (w > 1e-5f) q.premul(new Quaternionf().rotateAxis(w, new Vector3f(spin).normalize())).normalize();
        // (And what hangs on him is left behind as he turns.)
        Vector3f turns = new Vector3f(spin).sub(was).rotate(new Quaternionf(q).conjugate()).mul(57.3f), still = new Vector3f(spin).rotate(new Quaternionf(q).conjugate()).mul(-h * 0.55f);
        off += (goal.off - off) * Math.min(1, h * 0.55f);
        sunk += (sink - sunk) * Math.min(1, h * 0.7f);
        root = middle.subtract(out(new Vector3f(0, off, 0))).subtract(0, sunk, 0);

        breath += h * Mth.lerp(effort, 1 / 46f, 1 / 13f);
        effort += (Mth.clamp((float) speed.length() * 1.6f + goal.beat / 60, 0, 1) - effort) * h * 0.02f;
        flap += h * Mth.lerp(Mth.clamp(goal.beat / 50, 0, 1), 3.4f, 2.35f);

        goals();
        Vector3f wind = in(speed).div(SCALE).negate(), g = in(new Vec3(0, -DOWN, 0));
        g.y += goal.air ? 0 : DOWN;
        for (String b : order) {
            Joint j = joints.get(b);
            // (The air, and down, if down isn't where it mostly is.)
            j.pull(wind, 0.030f * h * (b.startsWith("feeler") ? 3 : b.startsWith("tail") || b.startsWith("sting") ? 1.5f : j.trunk ? 0 : 1));
            if (!j.trunk) j.pull(g, 0.16f * h);
            if (!j.trunk) for (int i = 0; i < 3; i++) j.v[i] -= turns.get(i) * 0.35f * j.loose;
            j.tick(h, j.trunk ? goal.trunk * goal.snap : b.equals("jaw") || b.startsWith("wing") || b.startsWith("tail") || b.startsWith("sting") ? goal.snap : 1);
        }
        bounded();
        feet(h);
        hips(h);
        arms(h, still, g, wind);
        float long_ = goal.pin > 0.5f ? stretch : goal.tailLong;
        stretchV += ((long_ - stretch) * 0.5f - stretchV * 0.7f) * h;
        if (goal.pin <= 0.5f) stretch = Mth.clamp(stretch + stretchV * h, 0.8f, 4);
        pin += ((goal.pin > 0.5f ? 1 : 0) - pin) * Math.min(1, h * (goal.pin > 0.5f ? 1.3f : 0.35f));
    }

    /** No joint goes further than it does. */
    private void bounded() {
        cap("torso", 75, 62, 40);
        cap("neck", 48, 60, 34);
        cap("head", 62, 70, 48);
        Joint j = joints.get("jaw");
        if (j.x[0] > 5) {
            j.x[0] = 5;
            j.v[0] *= -0.35f;
        }
        if (j.x[0] < -52) j.x[0] = -52;
        for (int i = 1; i <= 5; i++) cap("tail_" + i, i == 1 ? 170 : 62, 60, 44);
        for (String s : SIDE) for (int i = 1; i <= 3; i++) cap("feeler_" + s + "_" + i, 46, 30, 42);
        for (String a : ARM) cap("hand" + a, 78, 60, 60);
    }

    private void cap(String b, float x, float y, float z) {
        Joint j = joints.get(b);
        float[] most = {x, y, z};
        for (int i = 0; i < 3; i++) if (Math.abs(j.x[i]) > most[i]) {
            j.x[i] = Math.copySign(most[i], j.x[i]);
            j.v[i] *= -0.2f;
        }
    }

    private void goals() {
        float b = breathing(), deep = 0.5f + effort;
        joints.get("body").to(goal.body[0], goal.body[1], goal.body[2]);
        joints.get("torso").to(goal.torso[0] + 1.5f * b * deep, goal.torso[1], goal.torso[2]);
        // Where you are, for the head that is on all that.
        float yaw = 0, pitch = 0;
        if (look != null) {
            Vector3f d = here(look).sub(new Vector3f(0, 30 + hip.y, -3));
            yaw = (float) Math.atan2(-d.x, -d.z) * Mth.RAD_TO_DEG;
            pitch = (float) Math.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG;
            // (Right behind him: over the nearer shoulder.)
            if (Math.abs(yaw) > 135) yaw = Math.copySign(125, yaw);
            Joint t = joints.get("torso"), o = joints.get("body");
            yaw = Mth.clamp(yaw - t.x[1] - o.x[1], -112, 112) * goal.looks;
            pitch = Mth.clamp(pitch - t.x[0] - o.x[0], -75, 82) * goal.looks;
        }
        joints.get("neck").to(goal.neck[0] + pitch * 0.42f - 0.7f * b, goal.neck[1] + yaw * 0.42f, goal.neck[2]);
        joints.get("head").to(goal.head[0] + pitch * 0.58f, goal.head[1] + yaw * 0.58f, goal.head[2]);
        joints.get("hood").to(1.5f * b - goal.torso[0] * 0.1f, 0, 0);
        joints.get("jaw").to(-goal.jaw - 1.5f * (1 + b), 0, 0);
        joints.get("tongue").to(goal.tongue + 4 * Mth.sin(clock * 0.4f), 5 * Mth.sin(clock * 0.27f), 0);
        for (int i = 0; i < 2; i++) {
            float m = i == 0 ? 1 : -1;
            for (int n = 1; n <= 3; n++) joints.get("feeler_" + SIDE[i] + "_" + n).to(goal.feel * (n == 1 ? 1 : 0.5f) + n * 2.5f * drift(0.10f, i * 5 - n * 0.7f), 0, m * n * 3 * drift(0.08f, 9 + i * 7 - n * 0.6f));
            // (The front pair and the back pair go against one another; the far half of each comes after.)
            float up = Mth.sin(flap) * goal.beat, low = Mth.sin(flap + 2.3f) * goal.beat, lateU = Mth.sin(flap - 1.1f) * goal.beat, lateL = Mth.sin(flap + 1.2f) * goal.beat, o = goal.open - 1;
            joints.get("wing_" + SIDE[i]).to((o < 0 ? 34 * o : 20 * o) + 2 * b, m * (o < 0 ? 0 : 8 * o), m * ((o < 0 ? 84 * o : -8 * o) + goal.lift + 3 * drift(0.06f, i)));
            joints.get("wing_low_" + SIDE[i]).to((o < 0 ? 22 * o : 22 * o) - 2 * b, m * (o < 0 ? 0 : 14 * o), m * ((o < 0 ? 62 * o : 2 * o) + goal.lift * 0.8f + 3 * drift(0.06f, 3 + i)));
            beats[i][0] = m * up;
            beats[i][1] = m * lateU * 0.35f;
            beats[i][2] = m * low * 0.9f;
            beats[i][3] = m * lateL * 0.35f;
            joints.get("wing_tip_" + SIDE[i]).to(0, 0, 0);
            joints.get("wing_low_tip_" + SIDE[i]).to(0, 0, 0);
        }
        for (int i = 1; i <= 5; i++) joints.get("tail_" + i).to((i == 1 ? goal.tailRoot : goal.tail) + 2.4f * drift(0.07f, -i * 0.5f), 0, goal.tailSide * (i == 1 ? 0.6f : 1) + 4.5f * drift(0.05f, 4 - i * 0.65f));
        joints.get("stinger").to(goal.sting + 4 * drift(0.1f, 2), 0, 0);
        for (int i = 0; i < 4; i++) {
            float m = i % 2 == 0 ? 1 : -1;
            // (A hand trails after the arm.)
            joints.get("hand" + ARM[i]).to(goal.wrist[i][0] + Mth.clamp(handV[i].z * 5 + handV[i].y * 3, -46, 46), m * goal.wrist[i][1], m * goal.wrist[i][2] + Mth.clamp(-handV[i].x * 4, -30, 30));
        }
    }

    /** What the beating of his wings comes to just now, straight on top: that is too quick for any spring. */
    private final float[][] beats = new float[2][4];

    float breathing() {
        double k = breath % 1;
        return k < 0.36 ? smooth((float) (k / 0.36)) * 2 - 1 : k < 0.84 ? 1 - 2 * smooth((float) ((k - 0.36) / 0.48)) : -1;
    }

    // ---- His hands.

    private Matrix4f trunk() {
        put("body");
        pos.put("body", new float[] {-hip.x, hip.y, hip.z});
        put("torso");
        return model.frame("torso", posing());
    }

    private Vector3f shoulder(int i, Matrix4f torso) {
        return torso.transformPosition(new Vector3f(bone("arm" + ARM[i])[0]));
    }

    private Vector3f meant(int i, Matrix4f torso) {
        float m = i % 2 == 0 ? 1 : -1;
        float[] o = goal.hand[i];
        return shoulder(i, torso).add(new Vector3f(m * o[0], o[1], -o[2]).rotateY((joints.get("torso").x[1] + joints.get("body").x[1]) * Mth.DEG_TO_RAD));
    }

    private void arms(float h, Vector3f still, Vector3f g, Vector3f wind) {
        Matrix4f torso = trunk();
        for (int i = 0; i < 4; i++) {
            Vector3f p = hands[i], v = handV[i], to = meant(i, torso), s = shoulder(i, torso);
            if (still.lengthSquared() > 1e-8f) p.add(new Vector3f(still).cross(new Vector3f(p).sub(0, HIP, 0)));
            float k = (i < 2 ? 0.24f : 0.28f) * goal.snap * goal.grip[i], d = 0.62f * Mth.sqrt(Math.max(0.2f, goal.snap * goal.grip[i]));
            v.add(to.sub(p).mul(k * h)).sub(new Vector3f(v).mul(Math.min(0.9f / h, d) * h)).add(new Vector3f(g).mul(0.10f * h)).add(new Vector3f(wind).mul(0.006f * h));
            p.add(new Vector3f(v).mul(h));
            // No further than it is long, and never into himself.
            float most = (i < 2 ? 13.3f : 11.8f);
            Vector3f r = new Vector3f(p).sub(s);
            if (r.length() > most) {
                r.normalize();
                float outward = v.dot(r);
                if (outward > 0) v.sub(new Vector3f(r).mul(outward));
                p.set(s).add(r.mul(most));
            }
            for (int n = 1; n <= 5; n++) {
                boolean out = n == 1 && (i == 0 && point > 0.5f || i == 1 && point < -0.5f);
                float want = out ? -26 : goal.curl[i] * (n == 5 ? 0.6f : 1 + 0.05f * n) + 5 * drift(0.12f, i * 3 - n * 0.8f);
                curlV[i][n] += ((want - curl[i][n]) * (0.5f - 0.04f * n) - curlV[i][n] * 0.85f) * h;
                curl[i][n] = Mth.clamp(curl[i][n] + curlV[i][n] * h, -46, 72);
                tip[i][n] += (curl[i][n] * 1.1f - tip[i][n]) * Math.min(1, h * 0.5f);
            }
        }
    }

    /** From his shoulder to where his hand has got to, with the elbow out of the way. */
    private void arm(int i, Matrix4f torso) {
        String n = ARM[i];
        float m = i % 2 == 0 ? 1 : -1;
        Vector3f[] A = bone("arm" + n), E = bone("forearm" + n), H = bone("hand" + n);
        Matrix4f back = new Matrix4f(torso).invert();
        Vector3f to = back.transformPosition(new Vector3f(hands[i])).sub(A[0]);
        float a = A[0].distance(E[0]), b = E[0].distance(H[0]), len = Mth.clamp(to.length(), Math.abs(a - b) + 1.5f, (a + b) * 0.992f);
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
        Vector3f r = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z)).getEulerAnglesZYX(new Vector3f());
        float elbow = Mth.PI - (float) Math.acos(Mth.clamp((a * a + b * b - len * len) / (2 * a * b), -1, 1));
        rot.put("arm" + n, new float[] {A[1].x - r.x, A[1].y - r.y, r.z - A[1].z});
        rot.put("forearm" + n, new float[] {E[1].x - elbow, E[1].y, -E[1].z});
        put("hand" + n);
        for (int f = 1; f <= 5; f++) {
            rot.put("finger" + n + "_" + f, new float[] {-curl[i][f] * Mth.DEG_TO_RAD, 0, m * (f == 5 ? 0 : (f - 2.5f) * -Math.max(0, -curl[i][f]) * 0.3f) * Mth.DEG_TO_RAD});
            rot.put("claw" + n + "_" + f, new float[] {-tip[i][f] * Mth.DEG_TO_RAD, 0, 0});
        }
    }

    // ---- His feet, and what is over them.

    private Vec3 home(int i, Vec3 at) {
        float m = i == 0 ? 1 : -1;
        return at.add(out(new Vector3f(m * goal.wide + hip.x * 0.3f, 0, -1.2f - m * goal.ahead).mul(SCALE)));
    }

    private void feet(float h) {
        if (goal.air != air) {
            air = goal.air;
            for (Foot f : feet) {
                if (air) {
                    // (They stay where they pushed off till his legs are out of length.)
                    f.hangs.set(here(f.at));
                    f.goes.set(in(speed).div(SCALE)).negate();
                } else {
                    f.at = there(f.hangs);
                    f.from = f.at;
                    f.to = floor.apply(home(f == feet[0] ? 0 : 1, root), ground);
                    f.up = true;
                    f.t = 0;
                    f.len = 1.6f;
                    f.high = 0;
                    f.fromYaw = f.yaw;
                    f.toYaw = (f == feet[0] ? 1 : -1) * 22;
                    f.fromPitch = f.pitch;
                }
            }
        }
        legs += ((air ? 1 : 0) - legs) * Math.min(1, h * 0.6f);
        if (air) {
            for (int i = 0; i < 2; i++) {
                Foot f = feet[i];
                float m = i == 0 ? 1 : -1;
                Vector3f to = new Vector3f(m * goal.foot[i][0], goal.foot[i][1], -goal.foot[i][2]).add(0, HIP + hip.y, 0);
                f.goes.add(to.sub(f.hangs).mul(0.26f * goal.snap * h)).sub(new Vector3f(f.goes).mul(0.56f * Mth.sqrt(goal.snap) * h));
                f.hangs.add(new Vector3f(f.goes).mul(h));
                f.at = there(f.hangs);
                f.pitch += (goal.sole[i] - f.pitch) * Math.min(1, h * 0.4f);
                f.yaw += (m * 8 - f.yaw) * Math.min(1, h * 0.3f);
            }
            return;
        }
        Vector3f v = in(speed).div(SCALE);
        v.y = 0;
        float fast = v.length(), hurry = Mth.clamp(fast / 4.2f, 0, 1), flat = Mth.clamp(fast / 7.5f, 0, 1);
        boolean stands = fast < 0.12f;
        float half = stands ? 2.0f : Mth.clamp(2.4f + fast * 1.55f, 2.4f, 10.4f), airs = Mth.lerp(flat, Mth.lerp(hurry, 7, 5.2f), 3.3f), reach = Mth.lerp(hurry, 0.9f, 0.62f), leave = Mth.lerp(hurry, 0.9f, 1.1f);
        Vec3 dir = stands ? Vec3.ZERO : out(new Vector3f(v).normalize());
        Vec3 up = out(new Vector3f(0, 1, 0));
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i], o = feet[1 - i];
            float m = i == 0 ? 1 : -1, toe = m * Mth.lerp(hurry, 22, 6);
            f.since += h;
            if (f.up) {
                f.t += h;
                float k = Math.min(1, f.t / f.len);
                if (k < 0.75f) {
                    Vec3 want = home(i, root.add(speed.scale(f.len - f.t))).add(dir.scale(stands ? 0 : half * reach * SCALE));
                    f.to = floor.apply(want, ground);
                    f.toYaw = toe;
                }
                float e = smooth(Mth.clamp((k - 0.05f) / 0.9f, 0, 1));
                f.at = f.from.lerp(f.to, e).add(up.scale(f.high * SCALE * Math.pow(Mth.sin(Mth.PI * Math.min(1, k * 0.94f + 0.03f)), 1.2)));
                f.yaw = f.fromYaw + (f.toYaw - f.fromYaw) * e;
                f.pitch = k < 0.35f ? Mth.lerp(smooth(k / 0.35f), f.fromPitch, 34 + 46 * hurry) : Mth.lerp(smooth((k - 0.35f) / 0.6f), 34 + 46 * hurry, Mth.lerp(hurry, -6, 8));
                if (k >= 1) {
                    f.up = false;
                    f.at = f.to;
                    f.since = 0;
                    hipV.y -= 0.35f + 0.9f * hurry;
                    step.accept(f.at, Mth.clamp(0.2f + hurry, 0, 1));
                }
                continue;
            }
            Vec3 want = home(i, root), d = f.at.subtract(want);
            float behind = (float) (-d.dot(dir) / SCALE), away = (float) (d.subtract(up.scale(d.dot(up))).length() / SCALE), turn = Math.abs(f.yaw - toe);
            f.yaw -= (float) (new Vector3f(spin).rotate(new Quaternionf(q).conjugate()).y * -57.3 * h);
            float heel = stands ? 0 : 50 * smooth((behind / half - 0.2f) / 0.9f);
            f.pitch += (heel - f.pitch) * Math.min(1, h * 0.7f);
            boolean free = !o.up || hurry > 0.35f && o.t / o.len > Mth.lerp(hurry, 1, 0.62f);
            boolean late = stands ? away > half || turn > 30 || away > 0.9f && f.since > 22 : behind > half * leave || away > half * 1.45f || turn > 38;
            float others = (float) (-o.at.subtract(home(1 - i, root)).dot(dir) / SCALE);
            boolean turnOf = stands ? o.since > 2 : o.up || behind >= others;
            float over = Math.abs((float) (d.dot(up) / SCALE));
            if (over > 4) away = Math.max(away, 16);
            if (away > 15 || late && free && turnOf && f.since > 0.8f) {
                f.up = true;
                f.t = 0;
                f.len = stands ? some(4, 5.5f) : airs;
                if (away > 15) f.len = 2;
                f.from = f.at;
                f.fromYaw = f.yaw;
                f.fromPitch = f.pitch;
                f.high = stands ? 1 + 0.25f * Math.min(4, away) : Mth.lerp(hurry, 2.0f, 5.5f) * some(0.92f, 1.08f);
            }
        }
    }

    private void hips(float h) {
        float room = 99;
        if (!air) for (int i = 0; i < 2; i++) {
            Foot f = feet[i];
            if (f.up) continue;
            Vector3f d = here(f.at);
            float x = d.x - hip.x - (i == 0 ? 1.8f : -1.8f), z = d.z - hip.z, raise = TOES * Mth.sin(Math.max(0, f.pitch) * Mth.DEG_TO_RAD);
            room = Math.min(room, SOLE + d.y + raise + Mth.sqrt(Math.max(16, LEG * LEG - x * x - z * z)) - HIP);
        }
        float q = goal.trunk * goal.snap, k = 0.19f * q, c = 0.60f * Mth.sqrt(q);
        Vector3f v = in(speed).div(SCALE);
        float run = air ? 0 : Mth.clamp((float) Math.hypot(v.x, v.z) / 5, 0, 1);
        boolean both = feet[0].up && feet[1].up;
        // (As he runs his hips are carried from one leg to the other, and drop at each of them.)
        float side = air || feet[0].up == feet[1].up ? 0 : feet[0].up ? -1 : 1;
        hipV.x += ((goal.hip[0] + side * (0.9f - 0.4f * run) - hip.x) * k - hipV.x * c) * h;
        hipV.z += ((goal.hip[2] - hip.z) * k - hipV.z * c) * h;
        float want = goal.hip[1] - 1.6f * run + (both && !air ? 2.2f * run : 0);
        hipV.y += ((Math.min(want, room) - hip.y) * (k + 0.05f) - hipV.y * c) * h;
        hip.add(new Vector3f(hipV).mul(h));
        // His knees are as far up as they go, and his legs are as long as they are.
        if (hip.y < -11.5f && !air) {
            hip.y = -11.5f;
            hipV.y = Math.max(0, hipV.y);
        }
        if (hip.y > room) {
            hip.y = Mth.lerp(Math.min(1, h * 1.5f), hip.y, room);
            hipV.y = Math.min(hipV.y, 0);
        }
    }

    /** A leg from its hip to where its foot is. */
    private void leg(int i, Quaternionf hips) {
        float m = i == 0 ? 1 : -1;
        String s = SIDE[i];
        Foot f = feet[i];
        Vector3f[] B = bone("body"), T = bone("leg_" + s), S = bone("shin_" + s), F = bone("foot_" + s);
        float a = Math.max(0, f.pitch) * Mth.DEG_TO_RAD, yaw = f.yaw * Mth.DEG_TO_RAD;
        Vector3f toe = new Vector3f(Mth.sin(yaw), 0, -Mth.cos(yaw)), want = here(f.at);
        want.add(0, SOLE + TOES * Mth.sin(a), 0).add(toe.x * TOES * (1 - Mth.cos(a)), 0, toe.z * TOES * (1 - Mth.cos(a)));
        Vector3f d = want.sub(B[0].x + hip.x, B[0].y + hip.y, B[0].z + hip.z).rotate(new Quaternionf(hips).conjugate()).sub(new Vector3f(T[0]).sub(B[0]));
        Vector3f k = new Vector3f(S[0]).sub(T[0]), c = new Vector3f(F[0]).sub(S[0]);
        float far = d.length(), lo = -2.62f, hi = -0.04f;
        for (int n = 0; n < 16; n++) {
            float mid = (lo + hi) / 2;
            if (new Vector3f(c).rotateX(mid).add(k).length() < far) lo = mid;
            else hi = mid;
        }
        float knee = (lo + hi) / 2;
        Vector3f v = new Vector3f(c).rotateX(knee).add(k);
        d.mul(v.length() / Math.max(0.01f, far));
        // (His knees go out to the side, the more so the lower he is: he is what he is.)
        float y = -m * (20 + 26 * Mth.clamp(-hip.y / 9, 0, 1) * (1 - legs * 0.6f)) * Mth.DEG_TO_RAD, cb = Mth.cos(y), sb = Mth.sin(y);
        float uz = (d.z + sb * v.x) / cb, r = (float) Math.hypot(v.y, v.z), phi = (float) Math.atan2(v.y, v.z), p = (float) Math.acos(Mth.clamp(uz / r, -1, 1));
        float x1 = phi + p, x2 = phi - p, y1 = v.y * Mth.cos(x1) - v.z * Mth.sin(x1), y2 = v.y * Mth.cos(x2) - v.z * Mth.sin(x2), x = y1 < y2 ? x1 : x2, uy = Math.min(y1, y2);
        x = Mth.wrapDegrees(x * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        float ux = cb * v.x + sb * uz;
        float z = Mth.wrapDegrees((float) (Math.atan2(d.y, d.x) - Math.atan2(uy, ux)) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        rot.put("leg_" + s, new float[] {T[1].x - x, T[1].y - y, z - T[1].z});
        rot.put("shin_" + s, new float[] {S[1].x - knee, S[1].y, -S[1].z});
        // The foot: as it stands, whatever the leg does.
        Quaternionf above = new Quaternionf(hips).mul(new Quaternionf().rotationZYX(z, y, x)).mul(new Quaternionf().rotationX(knee));
        Quaternionf there = new Quaternionf().rotationZYX(0, -yaw, -f.pitch * Mth.DEG_TO_RAD);
        Vector3f e = above.conjugate().mul(there).getEulerAnglesZYX(new Vector3f());
        rot.put("foot_" + s, new float[] {F[1].x - e.x, F[1].y - e.y, e.z - F[1].z});
    }

    // ---------------------------------------------------------------- how that leaves him

    private void put(String bone) {
        Joint j = joints.get(bone);
        rot.put(bone, new float[] {-j.x[0] * Mth.DEG_TO_RAD, -j.x[1] * Mth.DEG_TO_RAD, j.x[2] * Mth.DEG_TO_RAD});
    }

    private void pose() {
        for (String b : order) put(b);
        Matrix4f torso = trunk();
        for (int i = 0; i < 4; i++) arm(i, torso);
        Joint o = joints.get("body");
        Quaternionf hips = new Quaternionf().rotationZYX(o.x[2] * Mth.DEG_TO_RAD, o.x[1] * Mth.DEG_TO_RAD, o.x[0] * Mth.DEG_TO_RAD);
        for (int i = 0; i < 2; i++) {
            leg(i, hips);
            String s = SIDE[i];
            rot.get("wing_" + s)[2] += beats[i][0] * Mth.DEG_TO_RAD;
            rot.get("wing_tip_" + s)[2] += beats[i][1] * Mth.DEG_TO_RAD;
            rot.get("wing_low_" + s)[2] += beats[i][2] * Mth.DEG_TO_RAD;
            rot.get("wing_low_tip_" + s)[2] += beats[i][3] * Mth.DEG_TO_RAD;
            // (They turn over at the end of each stroke.)
            rot.get("wing_" + s)[0] += Mth.cos(flap) * goal.beat * 0.45f * Mth.DEG_TO_RAD;
            rot.get("wing_low_" + s)[0] += Mth.cos(flap + 2.3f) * goal.beat * 0.45f * Mth.DEG_TO_RAD;
        }
        float in = 1 + 0.012f * (breathing() + 1) * (0.8f + effort);
        scale.put("torso", new float[] {in, 1, 1 + (in - 1) * 1.7f});
        tail(hips);
    }

    /** It is a good deal longer than it looks; and when it is stuck it is stuck. */
    private void tail(Quaternionf hips) {
        scale.remove("tail_1");
        if (!tailed) {
            scale.put("tail_3", new float[] {0, 0, 0});
            return;
        }
        scale.remove("tail_3");
        float k = smooth(pin);
        if (stuck != null && k > 0.01f) {
            Vector3f[] B = bone("body"), T = bone("tail_1");
            Vector3f d = here(stuck).sub(B[0].x + hip.x, B[0].y + hip.y, B[0].z + hip.z).rotate(new Quaternionf(hips).conjugate()).sub(new Vector3f(T[0]).sub(B[0]));
            float len = Math.max(4, d.length());
            if (goal.pin > 0.5f) stretch = Mth.clamp(len / 19.6f, 1, 4.2f);
            float x = (float) Math.acos(Mth.clamp(-d.y / len, -1, 1)), y = (float) Math.atan2(-d.x, -d.z);
            float[] r = rot.get("tail_1");
            r[0] = Mth.lerp(k, r[0], T[1].x - x);
            r[1] = Mth.lerp(k, r[1], T[1].y - y);
            r[2] = Mth.lerp(k, r[2], -T[1].z);
            for (int i = 2; i <= 5; i++) straight("tail_" + i, k);
            straight("stinger", k);
        }
        if (Math.abs(stretch - 1) > 0.01f) scale.put("tail_1", new float[] {1 / Mth.sqrt(Mth.sqrt(stretch)), stretch, 1 / Mth.sqrt(Mth.sqrt(stretch))});
    }

    private void straight(String b, float k) {
        float[] r = rot.get(b);
        r[0] = Mth.lerp(k, r[0], bone(b)[1].x + r[0] * 0.12f);
        r[2] *= 1 - 0.85f * k;
    }

    BbModel.Posing posing() {
        return new Held(rot, pos, scale);
    }

    /** As he is now, to be kept. */
    BbModel.Posing kept() {
        return new Held(Map.copyOf(rot), Map.copyOf(pos), Map.copyOf(scale));
    }

    record Held(Map<String, float[]> r, Map<String, float[]> p, Map<String, float[]> s) implements BbModel.Posing {
        @Override
        public float @Nullable [] rot(String bone) {
            return r.get(bone);
        }

        @Override
        public float @Nullable [] pos(String bone) {
            return p.get(bone);
        }

        @Override
        public float @Nullable [] scale(String bone) {
            return s.get(bone);
        }
    }

    /** From his own pixels to the world, about {@code about}. */
    @Override
    public Matrix4f place(Vec3 about) {
        return new Matrix4f().translate((float) (root.x - about.x), (float) (root.y - about.y), (float) (root.z - about.z)).rotate(q).scale(SCALE);
    }

    @Override
    public Vec3 middle() {
        return middle;
    }

    /** Where that bone turns, in the world. */
    Vec3 at(String bone, float x, float y, float z) {
        Vector3f p = model.locate(bone, posing(), new Vector3f(x, y, z));
        return p == null ? middle : there(p);
    }
}
