package dev.rick.jjk.client.bearer;

import dev.rick.jjk.client.anim.Clip;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.model.BbModel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;

/**
 * The Finger Bearer's body, lived in. Nothing here is a loop: it has a place to be and somebody to look at, and the rest follows
 * from that, every frame. Its feet stay where they were put in the world until it has to take a step; its hips are carried by
 * them, over whichever one bears it; its eyes find you first, then its head snaps after them, then its chest, and its feet last;
 * everything loose hangs, lags and swings. It breathes. And now and then it does something with its hands, or stops altogether.
 * <p>Moves that are clips (a blow, a taunt) are laid over this by how much they have hold of it.
 */
public final class Alive {
    /** Its model's pixels to blocks, as big as it was worked out for; and how much of that it is: a head taller than a player. */
    private static final float SIZE = 2.3f / 16, K = 0.471f;
    /** Its model's pixels to blocks. */
    public static final float SCALE = SIZE * K;
    private static final int L = 0, R = 1;
    private static final String[] SIDE = {"left", "right"};
    private static final float LEG = 16.3f, SOLE = 1.2f;
    /** How far its hips go down for its feet to reach; and how far below where they belong they ever swing. */
    private static final float LEGROOM = 6, SINKS = 3.4f;

    /** What it goes by this frame. {@code quiet}: it has dropped the act. */
    public static final class World {
        public Vec3 at = Vec3.ZERO;
        @Nullable public Vec3 look;
        /** Which way it means to face (degrees). */
        public float yaw;
        /** 0 at ease, 1 afraid for its life. */
        public float fear;
        /** 0 to 1: how much it is enjoying this; and how much it has stopped pretending to. */
        public float glee, cold;
        /** It stands dead still: nothing of it moves but its eyes. */
        public boolean still;
        /** It has eyes for nobody else: none of its habits now. */
        public boolean minds;
        /** It faces that way now (degrees), its feet and all, whatever it would rather; if it is a number. */
        public float whirl = Float.NaN;
        /** How fast a clip gets hold of it (a tick). */
        public float grip = 0.45f;
        /** Right over somebody, looking straight down at them. It doesn't bend to anybody. */
        public boolean loom;
        /** Off the ground: its legs hang (0 to 1). */
        public float air;
        /** The ground under a place near its feet. */
        public UnaryOperator<Vec3> ground = v -> v;
        /** A foot came down (where; how hard, 0 to 1). */
        public BiConsumer<Vec3, Float> step = (v, k) -> {};
    }

    /** Something heavy on something springy (ticks). */
    private static final class Spring {
        float x, v;
        final float stiff, damp;

        Spring(float stiff, float damp) {
            this.stiff = stiff;
            this.damp = damp;
        }

        void to(float goal, float h) {
            v += ((goal - x) * stiff - v * damp) * h;
            x += v * h;
        }
    }

    private static final class Foot {
        Vec3 at = Vec3.ZERO, from = Vec3.ZERO, to = Vec3.ZERO;
        float yaw, pitch, fromYaw, toYaw, fromPitch, t, len, high, since;
        boolean up;
    }

    /** A habit of its: for a while, one thing, a little different every time. */
    private enum Habit { DRUM, CLENCH, TICK, SHRUG, NECK, PEER, JAW, FLICK, STILL, GLANCE, GRIN }

    private final RandomSource random;
    /** How much of its model's size it is, and its model's pixels to blocks; whether it has a face that moves like the Finger Bearer's. */
    private final float k;
    public final float scale;
    private final boolean faced;
    /** What else of it there is to turn (radians), for whoever draws it to say. */
    public final Map<String, float[]> more = new HashMap<>();
    private float air;
    private final Foot[] feet = {new Foot(), new Foot()};
    /** Where the clip last said each of them is; and whether it says anything. */
    private final float[][] told = new float[2][];
    private boolean planted;
    private final Map<String, float[]> rot = new HashMap<>(), pos = new HashMap<>(), grow = new HashMap<>();
    private final Map<String, Vector3f[]> bones = new HashMap<>();

    private float last = Float.NaN, clock, facing, over;
    private Vec3 was = Vec3.ZERO, speed = Vec3.ZERO, push = Vec3.ZERO;
    private boolean turning, whirling;
    private float waited;

    private final Spring hipX = new Spring(0.16f, 0.62f), hipY = new Spring(0.22f, 0.60f), hipZ = new Spring(0.16f, 0.62f);
    private final Spring lean = new Spring(0.10f, 0.50f), sway = new Spring(0.10f, 0.46f), twist = new Spring(0.14f, 0.55f), roll = new Spring(0.12f, 0.52f);
    private final Spring headY = new Spring(0.34f, 0.88f), headX = new Spring(0.34f, 0.88f), headZ = new Spring(0.16f, 0.62f), chestY = new Spring(0.06f, 0.42f);
    /** How it holds itself: chest out (degrees back), and its chin stays where it was. */
    private static final float PROUD = 6;
    private final Spring jaw = new Spring(0.30f, 0.80f);
    private final Spring[] armX = pair(0.09f, 0.34f), armZ = pair(0.08f, 0.34f), fore = pair(0.10f, 0.36f), wristX = pair(0.12f, 0.26f), wristZ = pair(0.11f, 0.26f), shoulder = pair(0.16f, 0.60f);
    private final Spring cloth = new Spring(0.07f, 0.20f), clothTip = new Spring(0.09f, 0.20f), back = new Spring(0.07f, 0.20f), backTip = new Spring(0.09f, 0.20f);
    private final float[][] curl = new float[2][6], tip = new float[2][6];

    private final float[][] eye = new float[4][2];
    private final float[] eyeWait = new float[4], stray = new float[4];
    private final float[][] strayTo = new float[4][2];
    private float dartY, dartX, dartNext, headGoalY, headGoalX, headWait, tilt, tiltNext = 30;

    private final Spring[] smile = pair(0.13f, 0.56f);
    private final Spring sneer = new Spring(0.16f, 0.6f), lowLid = new Spring(0.2f, 0.75f);
    private final float[] lid = new float[4];
    private float blink = 99, blinkNext = 50, gleeFor = -1, slyFor, slyNext = 20, sly;
    private int lead;
    private boolean oneEye;

    private float breath, effort;
    /** How far open its mouth is, whoever says so. */
    private float mouth;
    private float weight = 1, weightNext = 60;

    @Nullable private Habit habit;
    private float habitT, habitLen, habitNext = 40, habitK;
    private int habitSide;
    private Habit before = Habit.STILL;
    private float hurtLook, staring;

    public Alive(long seed) {
        this(seed, K, true);
    }

    /** Another one with the same bones (client/disaster), {@code k} of its model's size. */
    public Alive(long seed, float k, boolean faced) {
        this.k = k;
        this.scale = SIZE * k;
        this.faced = faced;
        random = RandomSource.create(seed);
        for (int i = 0; i < 4; i++) eyeWait[i] = i;
    }

    private static Spring[] pair(float a, float b) {
        return new Spring[] {new Spring(a, b), new Spring(a, b)};
    }

    private float some(float a, float b) {
        return a + (b - a) * random.nextFloat();
    }

    public float facing() {
        return facing;
    }

    /** It has been struck: {@code from} there, {@code high} blocks up it, {@code power} 0 to 1. Its body goes with it, and it looks at the place, and then at whoever did that. */
    public void struck(Vec3 dir, float high, float power) {
        Vector3f d = in(dir.scale(1 / Math.max(0.001, dir.length())));
        float upper = Mth.clamp(high / scale / 30, 0.2f, 1), k = 9 + 17 * power;
        // (A push toward its back bends its top half back; to one side, over to that side.)
        lean.v -= d.z * k * (1.5f - upper * 0.4f) * 0.55f;
        sway.v -= d.x * k * 0.55f;
        twist.v += some(-1, 1) * k * 0.5f;
        headX.v += d.z * k * 0.9f;
        headZ.v += -d.x * k * 0.8f;
        jaw.v += 7 + 9 * power;
        hipY.v -= 0.7f + power * 1.6f;
        push = push.add(dir.multiply(1, 0, 1).normalize().scale(0.05 + 0.16 * power));
        for (int i = 0; i < 2; i++) {
            armX[i].v += -k * some(0.4f, 1.1f);
            armZ[i].v += k * some(0.2f, 0.9f);
        }
        habit = null;
        habitNext = 34;
        hurtLook = 15;
        staring = 50;
    }

    /** It is turned that way now, whether it likes it or not. */
    public void turned(float yaw) {
        facing = Mth.wrapDegrees(yaw);
    }

    /** It is here, all at once, having come that way: it has yet to stop. */
    public void arrived(World w, Vec3 way) {
        World here = new World();
        here.at = w.at.scale(1 / k);
        here.yaw = w.yaw;
        here.ground = v -> w.ground.apply(v.scale(k)).scale(1 / k);
        start(here);
        Vector3f d = in(way);
        lean.x = -d.z * 16;
        sway.x = -d.x * 16;
        hipY.x = -3.2f;
        push = way.scale(0.35);
        habit = null;
        habitNext = 30;
        staring = 40;
        headWait = 0;
        for (int i = 0; i < 2; i++) {
            armX[i].x = -d.z * 34;
            armZ[i].x = 16;
        }
        cloth.x = back.x = -d.z * 40;
    }

    /** A direction in the world, in its model's own. */
    private Vector3f in(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z).rotateY(-(180 - facing) * Mth.DEG_TO_RAD);
    }

    private Vec3 out(float x, float y, float z) {
        Vector3f v = new Vector3f(x, y, z).rotateY((180 - facing) * Mth.DEG_TO_RAD);
        return new Vec3(v.x, v.y, v.z);
    }

    private static float yawOf(Vec3 v) {
        return (float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG);
    }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Never the same twice: three waves that don't fit one another. */
    private float drift(float rate, float seed) {
        float t = clock * rate;
        return (Mth.sin(t + seed) + Mth.sin(t * 0.618f + seed * 2.3f) + Mth.sin(t * 1.73f + seed * 4.1f) * 0.5f) / 2.5f;
    }

    // ---------------------------------------------------------------- living

    /** What it looks like now, {@code now} in ticks of its own (never the world's time, which the server puts right now and then); with a clip over it. */
    public BbModel.Posing live(World real, BbModel model, float now, @Nullable PoseFrame clip, boolean acting, boolean whole) {
        // (Everything in here is in its own measure.)
        World w = new World();
        w.at = real.at.scale(1 / k);
        w.look = real.look == null ? null : real.look.scale(1 / k);
        w.yaw = real.yaw;
        w.fear = real.fear;
        w.loom = real.loom;
        w.minds = real.minds;
        w.whirl = real.whirl;
        w.glee = real.glee;
        w.still = real.still;
        w.cold = real.cold;
        air = w.air = real.air;
        w.ground = v -> real.ground.apply(v.scale(k)).scale(1 / k);
        w.step = (v, hard) -> real.step.accept(v.scale(k), hard);
        float dt = now - last;
        // (Not seen for a while, or put somewhere else altogether: it starts again from there.)
        if (Float.isNaN(last) || Math.abs(dt) > 25 || w.at.distanceTo(was) > 5) {
            start(w);
            over = acting ? 1 : 0;
            last = now;
            dt = 0;
        }
        // (Asked twice in no time: the same answer.)
        if (dt > 0.01f) {
            last = now;
            whirls(w, dt);
            Vec3 v = w.at.subtract(was).scale(1 / dt);
            Vec3 from = was, sped = speed;
            was = w.at;
            int n = Math.max(1, (int) Math.ceil(dt / 0.25f));
            float h = dt / n;
            speed = speed.add(v.subtract(speed).scale(Math.min(1, dt * 0.45)));
            Vec3 jolt = speed.subtract(sped).scale(1 / dt);
            for (int i = 1; i <= n; i++) tick(w, from.lerp(w.at, i / (double) n), jolt, h);
        }
        over += ((acting ? 1 : 0) - over) * Mth.clamp(dt * real.grip, 0, 1);
        plants(w, acting ? clip : null, dt);
        if (!planted && w.air <= 0.5f) grounds(w, dt);
        rot.clear();
        pos.clear();
        grow.clear();
        body(w, model);
        if (clip == null || over < 0.01f) return posing();
        return mixed(model, clip, over, whole);
    }

    /** Round it goes, all of it at once, on the balls of its feet: they don't step. Its eyes stay where they are. */
    private void whirls(World w, float dt) {
        if (Float.isNaN(w.whirl)) {
            whirling = false;
            return;
        }
        float by = Mth.wrapDegrees(w.whirl - facing);
        facing = Mth.wrapDegrees(w.whirl);
        for (Foot f : feet) {
            if (f.up) {
                f.up = false;
                f.at = w.ground.apply(f.to);
            }
            Vector3f d = f.at.subtract(w.at).toVector3f().rotateY(-by * Mth.DEG_TO_RAD);
            f.at = w.at.add(d.x, d.y, d.z);
            f.yaw += by;
            f.since = 0;
        }
        float seen = headY.x + chestY.x, left = seen - by, k = Math.abs(seen) < 1 || left * seen < 0 ? 0 : Math.min(1, left / seen);
        if (Math.abs(by) > 2 * dt) {
            headY.x *= k;
            chestY.x *= k;
            headY.v = chestY.v = 0;
        }
        boolean fast = Math.abs(by) > 14 * dt;
        if (fast && !whirling) {
            // Everything that hangs off it flies out.
            for (int i = 0; i < 2; i++) {
                armZ[i].v += 11;
                fore[i].v -= 5;
            }
            cloth.v -= 9;
            back.v += 9;
        }
        if (fast) for (Foot f : feet) f.pitch += (7 - f.pitch) * Math.min(1, dt * 0.8f);
        if (!fast && whirling) {
            // And there it stands.
            hipY.v -= 1.1f;
            for (int i = 0; i < 2; i++) armZ[i].v -= 6;
            w.step.accept(feet[by < 0 ? L : R].at, 0.9f);
        }
        whirling = fast;
    }

    private void start(World w) {
        was = w.at;
        facing = w.yaw;
        speed = Vec3.ZERO;
        for (int i = 0; i < 2; i++) {
            told[i] = null;
            Foot f = feet[i];
            f.at = w.ground.apply(home(i, w.at, 1));
            f.yaw = facing + (i == L ? 1 : -1) * 14;
            f.up = false;
        }
    }

    /** Where a foot belongs, with it standing at a place. */
    private Vec3 home(int i, Vec3 at, float wide) {
        float m = i == L ? 1 : -1;
        // (At ease, the leg that isn't bearing it is out to the side and a little behind.)
        float idle = weight * m > 0 ? 0 : 1;
        return at.add(out(m * (2.4f + 0.3f * idle) * wide * SIZE, 0, (0.4f + 0.9f * idle * (wide > 0.9f ? 1 : 0)) * SIZE));
    }

    private void tick(World w, Vec3 at, Vec3 jolt, float h) {
        clock += h * (w.still ? 0.05f : 1);
        float fast = (float) speed.horizontalDistance(), hurry = Mth.clamp(fast / 0.55f, 0, 1);
        boolean still = w.still || habit == Habit.STILL, moving = fast > 0.02f;

        // ---- Which way: the eyes, the head, the chest; the feet only when it can't be put off.
        float off = Mth.wrapDegrees(w.yaw - facing);
        waited = Math.abs(off) > 14 ? waited + h : 0;
        if (Math.abs(off) > 40 || waited > 26 || moving && Math.abs(off) > 8) turning = true;
        if (Math.abs(off) < 3 || !Float.isNaN(w.whirl)) turning = false;
        if (turning) facing = Mth.wrapDegrees(facing + Mth.clamp(off * 0.16f, -11, 11) * h);

        habits(w, h, moving);
        gaze(w, at, h, still);

        // ---- Its weight goes over from one leg to the other, when it feels like it.
        weightNext -= h;
        if (weightNext < 0 && !still) {
            weight = weight > 0 ? -some(0.7f, 1) : some(0.7f, 1);
            weightNext = some(45, 170);
        }
        if (w.air > 0.5f) {
            // (There to come down on.)
            for (int i = 0; i < 2; i++) {
                feet[i].at = home(i, at, 1);
                feet[i].yaw = facing + (i == L ? 1 : -1) * 14;
                feet[i].up = false;
                feet[i].pitch = 0;
            }
        } else if (!planted) walk(w, at, h, fast, hurry);

        // ---- The hips: over what bears them.
        Foot a = feet[L], b = feet[R];
        float side = a.up == b.up ? moving ? 0 : weight : a.up ? -1 : 1;
        float carry = (moving ? 1.0f - 0.6f * hurry : 1.15f) * side;
        Vector3f lie = in(push.scale(1 / SIZE));
        hipX.to(carry + lie.x * 4 + drift(0.045f, 1) * 0.16f, h);
        hipZ.to(-hurry * 0.5f + lie.z * 4 + drift(0.038f, 5) * 0.14f, h);
        push = push.scale(Math.pow(0.86, h));
        // As high as its planted legs reach, and no higher. (Afraid, it draws itself up; it doesn't get any smaller.)
        float low = 0.1f + 0.9f * hurry + (moving ? 0.35f : 0), room = 0;
        Vec3 pelvis = at.add(out(hipX.x * SIZE, 0, hipZ.x * SIZE));
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i];
            if (f.up) continue;
            Vector3f d = in(f.at.subtract(pelvis).scale(1 / SIZE));
            float x = d.x - (i == L ? 1.75f : -1.75f), flat = x * x + d.z * d.z;
            float raise = 2.6f * Mth.sin(Math.max(0, f.pitch) * Mth.DEG_TO_RAD);
            room = Math.max(room, 17.6f - (SOLE + d.y + raise + (float) Math.sqrt(Math.max(20, LEG * LEG - flat))));
        }
        // (Off the ground in a run it is carried on by what it had.)
        float fly = a.up && b.up ? 1.5f * hurry : 0;
        // (Coming down from somewhere it reaches for the ground with its feet, and doesn't go down on its haunches after them: so far, and no further.)
        float down = Math.max(low, Math.min(room, LEGROOM));
        hipY.to(-down + fly, h);
        if (hipY.x < -down - SINKS) {
            hipY.x = -down - SINKS;
            hipY.v = Math.max(0, hipY.v);
        }

        // ---- And what stands on them.
        Vector3f v = in(speed), j = in(jolt);
        boolean swingL = a.up, swingR = b.up;
        lean.to(Mth.clamp(-v.z * 30, -6, 9) - 3 * w.fear + j.z * 60 * -0.4f, h);
        sway.to(Mth.clamp(-v.x * 30, -8, 8) + (moving ? 0 : weight * 2.4f) + j.x * 26, h);
        // (The hip of a leg in the air hangs, and the one it stands on is pushed up.)
        roll.to((swingL == swingR ? moving ? 0 : weight * 3.6f : swingL ? -3.2f : 3.2f) * (1 - 0.3f * hurry), h);
        Vector3f fl = in(a.at.subtract(at).scale(1 / SIZE)), fr = in(b.at.subtract(at).scale(1 / SIZE));
        float stride = Mth.clamp((fr.z - fl.z) / 9f, -1.3f, 1.3f);        // (+1: the left one is ahead)
        twist.to(-stride * (moving ? 9 : 4), h);
        twist.x += (-stride * 11 - twist.x) * Math.min(1, h * 0.6f * hurry * hurry);

        breathe(w, h, hurry, still);
        face(w, h, hurry, still);
        arms(w, h, v, j, stride, moving, hurry, still);

        // ---- The cloth: down is down; it is left behind; a knee lifts it.
        float trail = Mth.clamp(v.z * 95, -62, 40) - lean.x * 0.15f;
        cloth.to(trail - 1, h);
        cloth.v += (j.z * 60 + drift(0.11f, 9) * 0.05f) * h;
        back.to(trail + 1, h);
        back.v += j.z * 60 * h;
        clothTip.to(-cloth.x * 0.5f - cloth.v * 2.2f, h);
        backTip.to(-back.x * 0.5f - back.v * 2.2f, h);
    }

    // ---- Its feet.

    /**
     * A blow says where its feet go: it steps there, and what is down stays down, on the ground as it is there, turning on the ball of
     * it, whatever its hips do above it. Afterwards they are just its feet again, and it walks them home.
     */
    private void plants(World w, @Nullable PoseFrame clip, float dt) {
        planted = false;
        if (w.air > 0.5f) return;
        for (int i = 0; i < 2; i++) {
            float[] to = plant(clip, i, Clip.POS), turn = plant(clip, i, Clip.ROT);
            if (to == null || turn == null) {
                told[i] = null;
                continue;
            }
            Foot f = feet[i];
            Vec3 under = w.at.add(out(to[0] * SIZE, 0, to[2] * SIZE)), flat = w.ground.apply(under);
            // (It doesn't go down on its knees to put a foot in a hole.)
            if (Math.abs(flat.y - w.at.y) > 0.7) flat = under;
            Vec3 want = flat.add(0, to[1] * SIZE, 0);
            float[] before = told[i];
            if (before != null && dt < 0.01f) {
                planted = true;
                continue;
            }
            // (Nothing said about it since: it is where it was put, even if the rest of it has gone on a little.)
            boolean stays = before != null && to[1] < 0.05f && Math.hypot(to[0] - before[0], to[2] - before[2]) < 0.02 + 0.06 * dt && f.at.distanceTo(want) < 0.3;
            boolean down = before != null && before[1] >= 0.05f && to[1] < 0.05f;
            if (!stays) f.at = f.at.lerp(want, Mth.clamp(before == null ? over > 0.6f ? 1 : dt * 0.9f : 0.35f + dt * 0.9f, 0, 1));
            f.yaw += Mth.wrapDegrees(facing + turn[1] * Mth.RAD_TO_DEG - f.yaw) * Mth.clamp(dt * 1.1f, 0, 1);
            f.pitch += (turn[0] * Mth.RAD_TO_DEG - f.pitch) * Mth.clamp(dt * 1.1f, 0, 1);
            f.up = false;
            f.since = 0;
            if (down) w.step.accept(f.at, 0.8f);
            told[i] = to;
            planted = true;
        }
    }

    /** A foot that is down is down on the ground: where it stood in the air it doesn't stay, when the rest of it comes down from there (or goes up). */
    private void grounds(World w, float dt) {
        for (Foot f : feet) {
            if (f.up) continue;
            double y = w.ground.apply(new Vec3(f.at.x, w.at.y, f.at.z)).y, off = y - f.at.y;
            if (Math.abs(off) > 0.02) f.at = f.at.add(0, Math.abs(off) > 1.2 ? off : off * Mth.clamp(dt * 0.8f, 0, 1), 0);
        }
    }

    private void walk(World w, Vec3 at, float h, float fast, float hurry) {
        float half = fast < 0.02f ? 0.26f : Mth.clamp(0.34f + fast * 1.5f, 0.34f, 1.42f), wide = fast < 0.02f ? 1 : Mth.lerp(hurry, 0.86f, 0.5f);
        float airs = Mth.lerp(hurry, 9.5f, 6.0f), reach = Mth.lerp(hurry, 0.92f, 0.62f), leave = Mth.lerp(hurry, 0.9f, 1.15f);
        Vec3 dir = fast < 0.005f ? Vec3.ZERO : speed.multiply(1, 0, 1).scale(1 / fast);
        for (int i = 0; i < 2; i++) {
            Foot f = feet[i], o = feet[1 - i];
            float m = i == L ? 1 : -1, toe = facing + m * Mth.lerp(hurry, 14, 3);
            f.since += h;
            if (f.up) {
                f.t += h;
                // (It has stopped, a stride further on than its feet: they are there at once. It doesn't stand about in a lunge.)
                if (fast < 0.05f && f.from.distanceTo(f.to) > 0.5) f.len = Math.min(f.len, 3.5f);
                float k = Math.min(1, f.t / f.len);
                // (Where it will be by the time the foot gets there, and as far again beyond.)
                if (k < 0.72f) {
                    f.to = home(i, at.add(speed.scale(f.len - f.t)), wide).add(dir.scale(fast < 0.02f ? 0 : half * reach));
                    f.to = w.ground.apply(f.to);
                    f.toYaw = toe;
                }
                // A foot is picked up, hangs a moment, and is put down: fast in the middle.
                float e = smooth(Mth.clamp((k - 0.06f) / 0.88f, 0, 1));
                Vec3 p = f.from.lerp(f.to, e);
                // (Running, the heel goes up behind it first, and then the whole leg swings through low.)
                float soon = Mth.lerp(hurry, 1, 0.72f);
                f.at = new Vec3(p.x, p.y + f.high * Math.pow(Mth.sin(Mth.PI * (float) Math.pow(Math.min(1, k * 0.94f + 0.03f), soon)), 1.25) * (1.12 - 0.3 * k), p.z);
                f.yaw = f.fromYaw + Mth.wrapDegrees(f.toYaw - f.fromYaw) * e;
                float land = fast < 0.03f ? 4 : Mth.lerp(hurry, -13, 2);
                f.pitch = k < 0.35f ? Mth.lerp(smooth(k / 0.35f), f.fromPitch, 30 + 52 * hurry) : Mth.lerp(smooth((k - 0.35f) / 0.6f), 30 + 52 * hurry, land);
                if (k >= 1) {
                    f.up = false;
                    f.at = f.to;
                    f.since = 0;
                    hipY.v -= 0.10f + 0.5f * hurry;
                    w.step.accept(f.at, Mth.clamp(0.25f + hurry, 0, 1));
                }
                continue;
            }
            Vec3 want = home(i, at, wide), d = f.at.subtract(want);
            float behind = (float) -d.multiply(1, 0, 1).dot(dir), away = (float) d.horizontalDistance(), turn = Math.abs(Mth.wrapDegrees(f.yaw - toe));
            // The heel comes up as it is left behind; flat again soon after it lands.
            float heel = fast < 0.02f ? 0 : 44 * smooth((behind / half - 0.25f) / 0.9f);
            f.pitch += (heel - f.pitch) * Math.min(1, h * (f.pitch < 0 ? 0.7f : 0.5f));
            boolean free = !o.up || hurry > 0.35f && o.t / o.len > Mth.lerp(hurry, 1, 0.70f);
            boolean late = fast < 0.02f ? away > half || turn > 24 || away > 0.10f && f.since > 24 : behind > half * leave || away > half * 1.5f || turn > 34;
            // (Standing, the one that bears it stays down unless it must; going, the one further behind goes first.)
            float others = (float) -o.at.subtract(home(1 - i, at, wide)).multiply(1, 0, 1).dot(dir);
            boolean turnOf = fast < 0.02f ? o.since > 3 : o.up || behind >= others;
            boolean left = fast < 0.05f && away > 0.5f;
            if (left || late && free && turnOf && f.since > 1) {
                f.up = true;
                f.t = 0;
                f.len = left ? 3.5f : airs * (fast < 0.02f ? some(0.9f, 1.25f) : 1);
                f.from = f.at;
                f.fromYaw = f.yaw;
                f.fromPitch = f.pitch;
                f.high = fast < 0.02f ? 0.10f + 0.12f * Math.min(1, away) : Mth.lerp(hurry, 0.26f, 1.05f) * some(0.95f, 1.05f);
            }
        }
    }

    /** What a clip says about a foot, when it is mostly that clip that is playing. */
    private static float @Nullable [] plant(@Nullable PoseFrame clip, int i, int channel) {
        float[][] b = clip == null ? null : clip.named.get("plant_" + SIDE[i]);
        return b == null || b[channel] == null || b[channel][3] < 0.5f ? null : b[channel].clone();
    }

    // ---- Its eyes, and its head after them.

    private void gaze(World w, Vec3 at, float h, boolean still) {
        float gy = 0, gx = 6;
        staring -= h;
        hurtLook -= h;
        boolean glance = habit == Habit.GLANCE;
        if (hurtLook > 0 && hurtLook < 12) {
            // (Down at itself: what was that?)
            gy = 10 * habitSide;
            gx = 46;
        } else if (glance) {
            gy = (habitSide == 0 ? 1 : -1) * 62 * habitK;
            gx = -8 + 22 * (habitK - 0.8f);
        } else if (w.look != null) {
            Vec3 d = w.look.subtract(at.add(0, (30 + hipY.x) * SIZE, 0));
            gy = Mth.wrapDegrees(yawOf(d) - facing);
            gx = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
            // (Right behind it, it looks back over the nearer shoulder; it can turn its head further than it should.)
            if (Math.abs(gy) > 128) gy = Math.copySign(Math.abs(gy) > 158 ? 20 : 112, gy);
        }
        gy = Mth.clamp(gy, -112, 112);
        gx = Mth.clamp(gx, -38, 58);

        // Small darts: over you, and back to your eyes.
        dartNext -= h;
        if (dartNext < 0) {
            boolean back = random.nextFloat() < 0.45f;
            dartY = back ? 0 : some(-7, 7);
            dartX = back ? 0 : some(-3, 7);
            dartNext = still || staring > 0 ? some(30, 60) : some(5, 26);
        }
        float seenY = headY.x + chestY.x, seenX = headX.x;
        for (int i = 0; i < 4; i++) {
            // One of them, now and then, goes off on its own.
            stray[i] -= h;
            if (stray[i] < -some(60, 900) && !still) {
                stray[i] = some(8, 26);
                strayTo[i][0] = some(-15, 15);
                strayTo[i][1] = some(-9, 9);
            }
            float ty = stray[i] > 0 ? strayTo[i][0] : Mth.clamp((gy + dartY - seenY) * 0.62f + sly, -17, 17), tx = stray[i] > 0 ? strayTo[i][1] : Mth.clamp((gx + dartX - seenX) * 0.5f, -10, 10);
            // (An eye doesn't glide: it waits, and is there.)
            if (Math.hypot(ty - eye[i][0], tx - eye[i][1]) > 2.5) eyeWait[i] -= h;
            else eyeWait[i] = i * 0.45f + 0.3f;
            if (eyeWait[i] < 0) {
                eye[i][0] += (ty - eye[i][0]) * Math.min(1, 1.3f * h);
                eye[i][1] += (tx - eye[i][1]) * Math.min(1, 1.3f * h);
            }
        }
        // The head lets the eyes do it, till it is worth the trouble; then it is there in an instant, and as still as before.
        float miss = Math.max(Math.abs(gy - headGoalY), Math.abs(gx - headGoalX) * 1.4f);
        headWait = miss > 9 ? headWait + h : Math.max(0, headWait - h);
        if (headWait > (miss > 30 ? 2.5f : 6) || miss > 55) {
            headGoalY = gy;
            headGoalX = gx;
            headWait = 0;
        }
        chestY.to(Mth.clamp(headGoalY * 0.34f, -34, 34), h);
        headY.to(headGoalY - chestY.x, h);
        // (Down at you it looks with its eyes first: its chin stays up.)
        headX.to((headGoalX > 0 && !w.loom && hurtLook <= 0 ? headGoalX * 0.72f : headGoalX) - lean.x * 0.75f + (float) breathing() * -0.9f, h);
        tiltNext -= h;
        if (tiltNext < 0 && !still) {
            // (Over on one side to have a look at you; the more afraid it is, the straighter it holds it.)
            tilt = random.nextFloat() < 0.3f ? some(-4, 4) : (random.nextBoolean() ? 1 : -1) * some(9, 27) * (1 - 0.7f * w.fear);
            tiltNext = some(28, 150);
            if (random.nextFloat() < 0.4f) headZ.v += Math.signum(tilt - headZ.x) * 5;
        }
        float own = habit == Habit.NECK ? (habitT / habitLen < 0.45f ? -36 : habitT / habitLen < 0.9f ? 36 : 0) * habitK * (habitSide == 0 ? 1 : -1) : staring > 0 && hurtLook <= 0 ? 0 : tilt;
        if (habit == Habit.TICK) own += (habitT < 2.2f || habitT > 4.5f && habitT < 6 ? 17 : 0) * (habitSide == 0 ? 1 : -1) * habitK;
        headZ.to(own, h * (habit == Habit.TICK ? 1.8f : 1));
    }

    // ---- Its breath, and its jaw.

    private double breathing() {
        // (In quicker than out, and a rest at the bottom.)
        double k = breath % 1;
        return k < 0.36 ? smooth((float) (k / 0.36)) * 2 - 1 : k < 0.84 ? 1 - 2 * smooth((float) ((k - 0.36) / 0.48)) : -1;
    }

    private void breathe(World w, float h, float hurry, boolean still) {
        effort += (Math.max(hurry, w.fear * 0.8f) - effort) * h * (hurry > effort ? 0.05f : 0.012f);
        // (Stock still, it doesn't.)
        if (!still) breath += h * Mth.lerp(effort, 1 / 62f, 1 / 19f) * (1 + 0.25f * drift(0.02f, 3));
        float open = 2.5f + 3 * effort * (1 + (float) breathing()) + 1.4f * Math.max(0, drift(0.06f, 12));
        if (habit == Habit.JAW) {
            float k = habitT / habitLen;
            open = k < 0.62f ? 27 * habitK * smooth(k / 0.62f) : k < 0.78f ? 27 * habitK : 0;
        }
        if (w.loom) open = Math.max(open, 9 + 5 * (float) breathing());
        if (hurry > 0.5f) open = 30 * hurry;
        if (still) open = jaw.x;
        jaw.to(open, h);
        if (jaw.x < 0) {
            jaw.x = 0;
            jaw.v *= -0.3f;
        }
    }

    // ---- What it thinks of you: its mouth, and its eyes with it.

    private void face(World w, float h, float hurry, boolean still) {
        boolean glad = w.glee > 0.4f;
        if (glad && gleeFor < 0) {
            gleeFor = 0;
            lead = random.nextInt(2);
        }
        gleeFor = glad ? gleeFor + h : -1;
        boolean hurt = hurtLook > 0, grins = habit == Habit.GRIN;
        float k = habitLen <= 0 ? 0 : Mth.clamp(habitT / habitLen, 0, 1), own = grins ? smooth(k / 0.45f) * smooth((1 - k) / 0.12f) * habitK : 0;
        // (A laugh pulls at it every time its jaw goes.)
        float laugh = Mth.clamp(mouth - 4, 0, 14) * 0.022f, wide = Mth.clamp((mouth - 20) / 25, 0, 1);
        for (int i = 0; i < 2; i++) {
            // One corner goes first, slowly; then the other thinks of it too. It is never quite the same on both sides.
            boolean first = glad ? i == lead : habitSide == i;
            float to = 0.10f + 0.20f * drift(0.021f, 40 + i * 5);
            if (glad) to = Mth.lerp(smooth((gleeFor - (first ? 0 : 8)) / 11), to, (first ? 1.12f : 0.90f) * w.glee + laugh + 0.06f * drift(0.09f, 44 + i * 3));
            if (grins) to += own * (first ? 0.95f : 0.28f);
            to = Mth.lerp(w.cold, to, -0.35f);
            if (hurt) to = -0.95f;
            else if (staring > 0 && !glad) to = -0.45f;
            to = Mth.lerp(Mth.clamp(w.fear * 1.1f, 0, 1), to, -1) - 0.35f * wide;
            if (still && !glad && w.cold < 0.5f) to = smile[i].x;
            smile[i].to(to, h);
        }
        sneer.to(0.35f * (glad ? w.glee : 0) + 0.5f * own + 0.9f * wide + 0.15f * w.fear, h);

        // It looks away as if you weren't worth it, and back out of the corner of its eye.
        slyNext -= h;
        if (slyFor > 0) slyFor -= h;
        else if (slyNext < 0 && (glad || grins)) {
            slyFor = some(7, 13);
            slyNext = slyFor + some(16, 40);
            sly = (random.nextBoolean() ? 1 : -1) * some(13, 20);
        }
        if (slyFor <= 0) sly = 0;
        // Lids: half down when it is pleased, right up when it isn't.
        float open = Mth.clamp(0.07f * drift(0.03f, 60) + (glad ? 0.36f * w.glee : 0) + 0.36f * own + (sly != 0 ? 0.14f : 0), -0.2f, 0.7f);
        open = Mth.lerp(w.cold, open, -0.34f);
        if (hurtLook > 11) open = 0.95f;
        else if (staring > 0 && !glad) open = -0.38f;
        open = Mth.lerp(w.fear, open, -0.48f);
        blinkNext -= h;
        blink += h;
        if (blinkNext < 0 && !still && staring <= 0 && w.cold < 0.5f) {
            blink = 0;
            oneEye = random.nextInt(5) == 0;
            blinkNext = random.nextInt(5) == 0 ? some(5, 8) : some(38, 170) * (1 + w.fear);
        }
        for (int i = 0; i < 4; i++) {
            lid[i] += (open + (i % 2 == lead ? 0.10f : 0) * (glad ? 1 : 0) - lid[i]) * Math.min(1, h * (hurtLook > 11 ? 1.2f : 0.30f));
        }
        lowLid.to(Mth.clamp(0.5f * (smile[0].x + smile[1].x) * 0.7f, -0.15f, 0.8f) + (hurtLook > 11 ? 0.5f : 0), h);
    }

    /** Down quicker than up; the lower two a moment after the others, and now and then only one side of them. */
    private float shut(int eye) {
        float t = blink - (eye > 1 ? 0.7f : 0);
        if (oneEye && eye % 2 != lead || t < 0 || t > 4.4f) return 0;
        return t < 1.4f ? smooth(t / 1.4f) : 1 - smooth((t - 1.7f) / 2.7f);
    }

    // ---- Its arms, which mostly just hang there.

    private void arms(World w, float h, Vector3f v, Vector3f j, float stride, boolean moving, float hurry, boolean still) {
        for (int i = 0; i < 2; i++) {
            float m = i == L ? 1 : -1, slack = weight * m > 0 ? 0 : 1;
            boolean mine = habitSide == i;
            // An arm goes with the other side's leg, and the harder it goes the more it is bent.
            float x = 3 + 3 * slack + stride * m * (moving ? 21 + 20 * hurry : 5) - lean.x * 0.55f, z = 5 + 4 * slack + 7 * hurry + 3 * w.fear;
            float e = -15 - 7 * slack - 62 * hurry - 8 * w.fear + Math.min(0, -stride * m * 14) * (moving ? 1 : 0), up = (float) breathing() * (0.16f + 0.3f * effort) + 0.5f * w.fear;
            float wx = 6 - 12 * w.fear, wz = 0;
            if (w.loom) {
                x += 4;
                z += 3;
            }
            float k = habitLen <= 0 ? 0 : Mth.clamp(habitT / habitLen, 0, 1), hump = Mth.sin(Mth.PI * k) * habitK;
            if (habit == Habit.SHRUG) {
                float a = Mth.clamp(k * 1.3f - (mine ? 0 : 0.3f), 0, 1), r = Mth.sin(Mth.PI * a) * habitK;
                up += 1.3f * r;
                x += 15 * Mth.sin(2 * Mth.PI * a) * habitK;
                z += 7 * r;
            }
            if (mine && (habit == Habit.CLENCH || habit == Habit.DRUM)) {
                // (Up where it can see what its hand is doing.)
                e -= (habit == Habit.CLENCH ? 44 : 20) * smooth(hump * 1.6f);
                x -= 9 * smooth(hump * 1.6f);
                wx -= 16 * smooth(hump * 1.6f);
            }
            if (mine && habit == Habit.FLICK) {
                e -= 30 * smooth(hump * 2);
                if (k > 0.3f && k < 0.75f) wristX[i].v += Mth.sin(habitT * 2.1f) * 9 * h * habitK;
            }
            float ax = armX[i].x, fx = fore[i].x;
            armX[i].v += (j.z * 62 - twist.v * m * 0.02f) * h;
            armZ[i].v += (j.x * 50 * m + Math.abs(facingRate()) * 0.03f) * h;
            armX[i].to(x + drift(0.05f, 20 + i) * 1.5f, h);
            // (Running, an arm is swung, not left to hang: it keeps time with the other side's leg.)
            armX[i].x += (x - armX[i].x) * Math.min(1, h * 0.75f * hurry * hurry);
            armZ[i].to(Math.max(z, -2), h);
            fore[i].to(Math.min(-4, e + drift(0.06f, 24 + i) * 2), h);
            fore[i].x = Math.min(2, fore[i].x);
            shoulder[i].to(up, h);
            // What is at the end of it hears last, and swings on.
            float pulled = (armX[i].x - ax + (fore[i].x - fx)) / h;
            wristX[i].to(Mth.clamp(wx - pulled * 3.6f, -48, 52), h);
            wristZ[i].to(Mth.clamp(wz - armZ[i].v * 3, -24, 24), h);
            for (int n = 1; n <= 5; n++) {
                float rest = 15 + 3.5f * n + 7 * drift(0.07f, 30 + n * 0.55f + i * 7) + 13 * slack * (n > 2 && n < 5 ? 1 : 0.4f) + 26 * hurry + 16 * w.fear;
                if (n == 5) rest *= 0.55f;
                if (w.loom) rest = 7 + 20 * slack + 6 * drift(0.13f, 30 + n * 0.8f + i * 7);
                if (mine && habit == Habit.DRUM) rest += 46 * (float) Math.pow(Math.max(0, Mth.sin(habitT * 0.62f - n * 0.85f)), 2) * Math.min(1, hump * 3) * (n < 5 ? 1 : 0);
                // (Closing, one after the other from the little one in; and then it opens them again, slower.)
                if (mine && habit == Habit.CLENCH) rest = Mth.lerp(smooth(hump * 2.2f - (n < 5 ? 4 - n : 3.4f) * 0.16f), rest, n == 5 ? 46 : 82);
                rest -= wristX[i].v * 1.2f;
                if (still) rest = curl[i][n];
                curl[i][n] += (Mth.clamp(rest, -8, 88) - curl[i][n]) * Math.min(1, h * (0.42f - 0.03f * n));
                tip[i][n] += (curl[i][n] * (n == 5 ? 0.9f : 1.12f) - tip[i][n]) * Math.min(1, h * 0.38f);
            }
        }
    }

    private float facingWas;

    private float facingRate() {
        float d = Mth.wrapDegrees(facing - facingWas);
        facingWas = facing;
        return d;
    }

    // ---- What it does when there is nothing to do.

    private void habits(World w, float h, boolean moving) {
        if (w.still || w.minds) {
            habit = null;
            habitLen = 0;
            habitNext = Math.max(habitNext, 12);
            return;
        }
        if (habit != null) {
            habitT += h;
            if (habitT > habitLen || moving && (habit == Habit.PEER || habit == Habit.STILL)) {
                before = habit;
                habit = null;
                habitLen = 0;
                habitNext = some(10, 80) * (1 + w.fear);
            }
            return;
        }
        habitNext -= h;
        if (habitNext > 0) return;
        Habit[] all = Habit.values();
        Habit n = all[random.nextInt(all.length)];
        // (Frightened, it has no time for most of this; and nothing twice running.)
        if (n == before || w.fear > 0.5f && n != Habit.TICK && n != Habit.CLENCH || moving && (n == Habit.PEER || n == Habit.STILL || n == Habit.NECK) || w.loom && n == Habit.GLANCE) {
            habitNext = 4;
            return;
        }
        habit = n;
        habitT = 0;
        habitSide = random.nextInt(2);
        habitK = some(0.7f, 1.15f);
        habitLen = switch (n) {
            case DRUM -> some(26, 64);
            case CLENCH -> some(34, 60);
            case TICK -> some(7, 9);
            case SHRUG -> some(20, 32);
            case NECK -> some(34, 48);
            case PEER -> some(40, 80);
            case JAW -> some(22, 40);
            case FLICK -> some(14, 22);
            case STILL -> some(30, 85);
            case GLANCE -> some(12, 28);
            case GRIN -> some(38, 80);
        };
    }

    // ---------------------------------------------------------------- its joints

    private void rot(String bone, float x, float y, float z) {
        rot.put(bone, new float[] {x * Mth.DEG_TO_RAD, y * Mth.DEG_TO_RAD, z * Mth.DEG_TO_RAD});
    }

    private Vector3f[] bone(BbModel m, String name) {
        return bones.computeIfAbsent(name, n -> {
            Vector3f[] b = m.bone(n);
            return b != null ? b : new Vector3f[] {new Vector3f(), new Vector3f()};
        });
    }

    private void body(World w, BbModel model) {
        float b = (float) breathing(), deep = 0.5f + effort;
        float peer = habit == Habit.PEER ? smooth(Mth.sin(Mth.PI * Mth.clamp(habitT / habitLen, 0, 1)) * 2) * habitK : 0;
        float pitch = lean.x * 0.45f, yaw = twist.x, tip = roll.x;
        pos.put("body", new float[] {-hipX.x, hipY.x, hipZ.x});
        rot("body", pitch, yaw, tip);
        rot("torso", lean.x * 0.55f - PROUD - 5 * peer + 1.0f * b * deep, chestY.x - yaw * 2.1f, sway.x - tip * 1.7f);
        // (The ribs open: it is the one thing about it that never quite stops.)
        float in = 1 + 0.011f * (b + 1) * (0.8f + deep);
        grow.put("torso", new float[] {in, 1 + (in - 1) * 0.3f, 1 + (in - 1) * 1.9f});
        float hx = headX.x + PROUD + 5 * peer, hy = headY.x + yaw * 1.1f, hz = headZ.x - sway.x * 0.5f + tip * 0.4f;
        rot("neck", hx * 0.4f, hy * 0.42f, hz * 0.38f);
        rot("head", hx * 0.6f, hy * 0.58f, hz * 0.62f);
        rot("jaw", jaw.x, 0, 0);
        for (int i = 0; i < 4; i++) rot(i == 0 ? "eye" : "eye_" + (i + 1), eye[i][1], eye[i][0], 0);
        for (int i = 0; i < 2; i++) {
            float m = i == L ? 1 : -1;
            String s = SIDE[i];
            pos.put("arm_" + s, new float[] {0, shoulder[i].x, 0});
            rot("arm_" + s, armX[i].x, 0, m * armZ[i].x);
            rot("forearm_" + s, fore[i].x, 0, 0);
            rot("wrist_" + s, wristX[i].x, 0, m * wristZ[i].x);
            for (int n = 1; n <= 5; n++) {
                rot("finger_" + s + "_" + n, -curl[i][n], 0, n < 5 ? 0 : m * 6);
                rot("claw_" + s + "_" + n, -this.tip[i][n], 0, 0);
            }
        }
        stands(model);
    }

    /** What is under its hips, wherever those are: its legs, down to its feet, and the cloth. */
    private void stands(BbModel model) {
        float[] r = rot.get("body");
        float pitch = r[0] * Mth.RAD_TO_DEG, tip = r[2] * Mth.RAD_TO_DEG;
        Quaternionf hips = new Quaternionf().rotationZYX(r[2], -r[1], -r[0]);
        float kneeL = leg(model, L, hips), kneeR = leg(model, R, hips);
        float front = Math.min(kneeL, kneeR) * 0.9f, rear = Math.max(kneeL, kneeR) * 0.8f;
        // (It lies on whichever thigh is in its way.)
        if (cloth.x > front) {
            cloth.x = front;
            cloth.v = Math.min(0, cloth.v);
        }
        if (back.x < rear) {
            back.x = rear;
            back.v = Math.max(0, back.v);
        }
        rot("cloth", cloth.x - pitch, 0, -tip);
        rot("cloth_tip", Mth.clamp(clothTip.x, -50, 50), 0, 0);
        rot("cloth_back", back.x - pitch, 0, -tip);
        rot("cloth_back_tip", Mth.clamp(backTip.x, -50, 50), 0, 0);
        if (air <= 0) return;
        // Nothing under them: they trail, one a little further than the other, and are never quite still.
        float trail = Mth.clamp(in(speed).z * -70, -30, 48);
        for (int i = 0; i < 2; i++) {
            String n = SIDE[i];
            float m = i == L ? 1 : -1, o = drift(0.07f, 50 + i * 3) * 6;
            float[][] to = {{-16 + 9 * i + trail * 0.6f + o, 0, m * 5}, {38 + 16 * i + trail * 0.5f - o, 0, 0}, {-44 - o, 0, 0}};
            String[] at = {"leg_" + n, "shin_" + n, "foot_" + n};
            for (int b = 0; b < 3; b++) for (int a = 0; a < 3; a++) rot.get(at[b])[a] = Mth.lerp(smooth(air), rot.get(at[b])[a], to[b][a] * Mth.DEG_TO_RAD);
        }
    }

    /** A leg from its hip to where its foot is; how far forward the thigh is (degrees, forward negative). */
    private float leg(BbModel model, int i, Quaternionf hips) {
        float m = i == L ? 1 : -1, deg = Mth.RAD_TO_DEG;
        String s = SIDE[i];
        Foot f = feet[i];
        Vector3f[] B = bone(model, "body"), T = bone(model, "leg_" + s), S = bone(model, "shin_" + s), F = bone(model, "foot_" + s);
        Vector3f goal = in(f.at.subtract(was).scale(1 / SIZE));
        float a = Math.max(0, f.pitch) * Mth.DEG_TO_RAD;
        Vector3f toe = in(new Vec3(-Mth.sin(f.yaw * Mth.DEG_TO_RAD), 0, Mth.cos(f.yaw * Mth.DEG_TO_RAD)));
        // (Up on its toes the ankle is higher, and further on.)
        goal.add(0, SOLE + 2.6f * Mth.sin(a), 0).add(toe.x * 2.6f * (1 - Mth.cos(a)), 0, toe.z * 2.6f * (1 - Mth.cos(a)));
        // From the hip joint, as the pelvis is turned.
        float[] p = pos.get("body");
        Vector3f d = goal.sub(B[0].x - p[0], B[0].y + p[1], B[0].z + p[2], new Vector3f()).rotate(new Quaternionf(hips).conjugate()).sub(new Vector3f(T[0]).sub(B[0]));
        Vector3f k = new Vector3f(S[0]).sub(T[0]), c = new Vector3f(F[0]).sub(S[0]);
        // The knee: as bent as it takes.
        float want = d.length(), lo = -2.4f, hi = -0.03f;
        for (int n = 0; n < 18; n++) {
            float mid = (lo + hi) / 2;
            if (new Vector3f(c).rotateX(mid).add(k).length() < want) lo = mid;
            else hi = mid;
        }
        float knee = (lo + hi) / 2;
        Vector3f v = new Vector3f(c).rotateX(knee).add(k);
        d.mul(v.length() / Math.max(0.01f, want));
        // The thigh: turned out with the foot, some; forward; and then to the side.
        float out = Mth.clamp(Mth.wrapDegrees(f.yaw - facing), -50, 50) * 0.55f;
        float y = -out * Mth.DEG_TO_RAD, cb = Mth.cos(y), sb = Mth.sin(y);
        float uz = (d.z + sb * v.x) / cb, r = (float) Math.hypot(v.y, v.z), phi = (float) Math.atan2(v.y, v.z), q = (float) Math.acos(Mth.clamp(uz / r, -1, 1));
        float x1 = phi + q, x2 = phi - q;
        float y1 = v.y * Mth.cos(x1) - v.z * Mth.sin(x1), y2 = v.y * Mth.cos(x2) - v.z * Mth.sin(x2), x = y1 < y2 ? x1 : x2, uy = Math.min(y1, y2);
        x = Mth.wrapDegrees(x * deg) * Mth.DEG_TO_RAD;
        float ux = cb * v.x + sb * uz;
        float z = Mth.wrapDegrees((float) (Math.atan2(d.y, d.x) - Math.atan2(uy, ux)) * deg) * Mth.DEG_TO_RAD;
        rot.put("leg_" + s, new float[] {T[1].x - x, T[1].y - y, z - T[1].z});
        rot.put("shin_" + s, new float[] {S[1].x - knee, S[1].y, -S[1].z});
        // The foot: as it is in the world, whatever the leg does.
        Quaternionf above = new Quaternionf(hips).mul(new Quaternionf().rotationZYX(z, y, x)).mul(new Quaternionf().rotationX(knee));
        Quaternionf there = new Quaternionf().rotationZYX(0, -Mth.wrapDegrees(f.yaw - facing) * Mth.DEG_TO_RAD, -f.pitch * Mth.DEG_TO_RAD);
        Vector3f e = above.conjugate().mul(there).getEulerAnglesZYX(new Vector3f());
        rot.put("foot_" + s, new float[] {F[1].x - e.x, F[1].y - e.y, e.z - F[1].z});
        return -x * deg - 3;
    }

    // ---------------------------------------------------------------- the whole of it

    private BbModel.Posing posing() {
        rot.putAll(more);
        Map<String, float[]> r = Map.copyOf(rot), p = Map.copyOf(pos), s = Map.copyOf(grow);
        mouth = rot.containsKey("jaw") ? rot.get("jaw")[0] : jaw.x;
        float[] face = new float[Face.ALL];
        face[Face.LEFT] = Mth.clamp(smile[L].x, -1.1f, 1.35f);
        face[Face.RIGHT] = Mth.clamp(smile[R].x, -1.1f, 1.35f);
        face[Face.SNEER] = sneer.x;
        for (int i = 0; i < 4; i++) face[Face.LID + i] = Mth.lerp(shut(i), lid[i], 1.05f);
        face[Face.LOW] = lowLid.x;
        return new BbModel.Posing() {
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

            @Override
            public BbModel.@Nullable Warp warp(String bone) {
                return faced ? Face.of(bone, face) : null;
            }
        };
    }

    /** What a clip has to say, as far as it has hold; its feet stay its own unless the clip is the whole of it. */
    private BbModel.Posing mixed(BbModel model, PoseFrame clip, float k, boolean whole) {
        // (Its hips go with a blow that says where its feet are, and come back from it as the rest of it does.)
        boolean hips = !whole && plant(clip, L, Clip.POS) != null;
        for (String b : java.util.List.copyOf(rot.keySet())) {
            if (!whole && (b.startsWith("leg_") || b.startsWith("shin_") || b.startsWith("foot_") || b.equals("body") && !hips || b.startsWith("cloth"))) continue;
            float[] to = clip.named(b, Clip.ROT), from = rot.get(b);
            // (Its eyes stay on you; its head goes only some of the way.)
            float e = b.startsWith("eye") ? 0 : b.equals("head") || b.equals("neck") ? k * 0.8f : k;
            if (to != null) for (int i = 0; i < 3; i++) from[i] = Mth.lerp(e, from[i], to[i]);
            float[] at = clip.named(b, Clip.POS), here = pos.get(b);
            if (at != null && here != null) for (int i = 0; i < 3; i++) here[i] = Mth.lerp(e, here[i], at[i]);
        }
        for (String s : SIDE) {
            float[] hand = clip.named("hand_" + s, Clip.ROT);
            if (hand != null) rot.put("hand_" + s, new float[] {hand[0] * k, hand[1] * k, hand[2] * k});
            // (To go round somebody's arm it has to be more of a hand.)
            float[] big = clip.named("hand_" + s, Clip.SCALE);
            if (big != null) grow.put("hand_" + s, new float[] {Mth.lerp(k, 1, big[0]), Mth.lerp(k, 1, big[1]), Mth.lerp(k, 1, big[2])});
        }
        if (hips) stands(model);
        return posing();
    }
}
