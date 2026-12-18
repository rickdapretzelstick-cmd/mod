package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.anim.AnimPlayer;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.anim.Priority;
import dev.rick.jjk.client.anim.rig.Bone;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.fx.MotionBlurStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Anime motion blur on fast moves (docs/MOTION_BLUR_PROMPT.md), styled per move by {@link MotionBlurStyle}:
 * <ol>
 *   <li><b>Limb smears.</b> Every drawn frame the fists and feet (and the forearm/shin behind them) are sampled from
 *   the live animated skeleton ({@link HandPos#bones}). While a limb moves fast inside an attack clip, the surface it
 *   swept is drawn: sharp and bright at the limb, tapering to nothing a fraction of a second behind, with thin speed
 *   lines along its outer edge. A finisher's peak adds a stretched "smear frame" of the limb for a couple of frames.</li>
 *   <li><b>Afterimages.</b> On dashes, steps and lunges the body's last poses are left behind as tinted, glowing
 *   silhouettes; a teleport leaves one cracked ghost at its start and a tear to where it lands.</li>
 *   <li><b>Screen streak.</b> A short directional blur on your own dash, lunge, teleport arrival and slam
 *   ({@link #streakEffect}); never during an impact frame.</li>
 *   <li><b>Barrage.</b> Many short fist smears around the front of a barrage and a ring of speed lines behind it.</li>
 * </ol>
 * Everything is timed by game time with the frame's partial tick, sampled per drawn frame, so it looks the same at 30
 * and 144 fps. Off ({@code client.motionBlur 0}) nothing is sampled or kept.
 */
public final class MotionBlur {
    /** Limbs sampled: right fist, left fist, right foot, left foot. */
    private static final int LIMBS = 4;
    private static final Bone[] TIP = {Bone.RIGHT_HAND, Bone.LEFT_HAND, Bone.RIGHT_FOOT, Bone.LEFT_FOOT};
    private static final Bone[] MID = {Bone.RIGHT_FOREARM, Bone.LEFT_FOREARM, Bone.RIGHT_SHIN, Bone.LEFT_SHIN};
    /** Ring size; samples are at least {@link #MIN_GAP} ticks apart, so the ring always covers the longest smear. */
    private static final int RING = 56;
    private static final float MIN_GAP = 0.08f;
    /** How long samples are kept (ticks): the longest smear and the afterimages' reach. */
    private static final float KEEP = 4.2f;
    private static final int SUB = 3;

    /** One sampled frame of a body. Mutable and reused (the ring never allocates once full). */
    private static final class Sample {
        float time;
        final double[] tip = new double[LIMBS * 3], mid = new double[LIMBS * 3];
        final double[] bones = new double[Bone.COUNT * 3];
        double bx, by, bz;
        boolean attacking;
    }

    private static final class Track {
        final Sample[] ring = new Sample[RING];
        int head = -1, count;
        @Nullable MotionBlurStyle style;
        float[] tint = MotionBlurStyle.tint("");
        float smearFrameUntil = -1;
        float lastRush;

        Track() {
            for (int i = 0; i < RING; i++) ring[i] = new Sample();
        }

        Sample at(int back) {
            return ring[Math.floorMod(head - back, RING)];
        }
    }

    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    /** A teleport's ghost: the pose it left, when, and the tear to where it landed. */
    private record Ghost(double[] bones, Vec3 from, Vec3 to, float start, float[] tint) {}

    private static final Ghost[] GHOSTS = new Ghost[16];

    /** Barrage fists: where, which way, when (a fixed pool). */
    private static final int RUSH_POOL = 64;
    private static final double[] RUSH_POS = new double[RUSH_POOL * 3], RUSH_DIR = new double[RUSH_POOL * 3];
    private static final float[] RUSH_START = new float[RUSH_POOL];
    private static final float[][] RUSH_TINT = new float[RUSH_POOL][];
    private static int rushNext;
    private static final Random RND = new Random();

    // ---- the screen streak ----
    private static final Identifier[] STREAK = {
            JJK.id("motion_streak_zoom_a"), JJK.id("motion_streak_zoom_b"),
            JJK.id("motion_streak_h_a"), JJK.id("motion_streak_h_b"),
            JJK.id("motion_streak_v_a"), JJK.id("motion_streak_v_b")};
    private static long streakStart;
    private static int streakKind = -1;
    /** The streak's two beats (ms): strong, then fading. */
    private static final double STREAK_A = 55, STREAK_B = 130;

    private static final long EPOCH = System.nanoTime();
    /** Scratch for an interpolated pose (one afterimage at a time). */
    private static final double[] POSE = new double[Bone.COUNT * 3];
    private static final boolean DEBUG = System.getenv("JJK_MB_DEBUG") != null;

    private MotionBlur() {}

    public static int level() {
        return JJKConfig.get().client.motionBlur;
    }

    public static void clear() {
        TRACKS.clear();
        java.util.Arrays.fill(GHOSTS, null);
        java.util.Arrays.fill(RUSH_START, -1e9f);
        streakKind = -1;
    }

    /** Particle quality as a scale (0 minimal .. 3 extreme). */
    private static float quality() {
        return switch (JJKConfig.get().client.particleQuality) {
            case 0 -> 0.6f;
            case 1 -> 0.8f;
            case 3 -> 1.1f;
            default -> 1f;
        };
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, long now, float partial) {
        int lvl = level();
        Minecraft mc = Minecraft.getInstance();
        if (lvl <= 0 || mc.level == null) {
            if (!TRACKS.isEmpty()) clear();
            return;
        }
        // A real, monotonic clock in ticks (game time + partial can step backwards between frames).
        float time = (System.nanoTime() - EPOCH) / 50_000_000f;
        float q = quality() * (lvl == 1 ? 0.7f : 1f);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > 48 * 48) continue;
            sample(mc, le, time, partial, lvl);
        }
        TRACKS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        ps.pushPose();
        for (Map.Entry<Integer, Track> en : TRACKS.entrySet()) {
            Track t = en.getValue();
            if (t.count < 1 || t.style == null) continue;
            if (t.style.has(MotionBlurStyle.SMEAR)) drawSmears(c, ps, cam, t, time, q);
            if (lvl >= 2 && t.style.has(MotionBlurStyle.AFTERIMAGE)) drawAfterimages(c, ps, cam, t, time, q);
            if (lvl >= 2 && t.style.has(MotionBlurStyle.RUSH)) {
                Entity e = mc.level.getEntity(en.getKey());
                if (e instanceof LivingEntity le) spawnRush(le, t, time, partial);
            }
        }
        if (DEBUG && ghostsDrawn > 0) {
            JJK.LOGGER.info("[mb] silhouettes drawn: {}", ghostsDrawn);
            ghostsDrawn = 0;
        }
        if (lvl >= 2) {
            drawGhosts(c, ps, cam, time, q);
            drawRush(c, ps, cam, time, q);
        }
        ps.popPose();
    }

    // ---- sampling ----

    private static void sample(Minecraft mc, LivingEntity le, float time, float partial, int lvl) {
        AnimPlayer p = ClientAnimations.player(le.getId());
        AnimPlayer.Instance active = null;
        MotionBlurStyle style = null;
        if (p != null) {
            for (AnimPlayer.Instance i : p.ordered()) {
                if (i.stopping) continue;
                MotionBlurStyle s = MotionBlurStyle.of(i.clip.name);
                if (s == null && i.clip.priority == Priority.ATTACK) s = MotionBlurStyle.LIGHT;
                if (s == MotionBlurStyle.NONE) break; // a charge-up, a sprint, a rifle: never blurs
                if (s != null) {
                    active = i;
                    style = s;
                    break;
                }
            }
        }
        if (le == mc.player) localStreak(mc, active, style, time, partial, lvl);
        Track t = TRACKS.get(le.getId());
        Vec3[] bones = HandPos.bones(le, partial);
        if (DEBUG && le == mc.player) {
            StringBuilder sb = new StringBuilder("[mb] t=").append(time).append(" bones=").append(bones != null).append(" style=")
                    .append(style == null ? "-" : style.name()).append(" clips=");
            if (p != null) for (AnimPlayer.Instance i : p.ordered()) sb.append(i.clip.name).append(i.stopping ? "(s)" : "").append(',');
            if (t != null && t.count > 1) sb.append(" speed=").append(String.format("%.3f", Math.sqrt(sq(t.at(0).bx - t.at(1).bx) + sq(t.at(0).bz - t.at(1).bz))
                    / Math.max(0.05f, t.at(0).time - t.at(1).time)));
            JJK.LOGGER.info(sb.toString());
        }
        if (style == null && t == null) return;
        if (bones == null) {
            if (t != null && time - t.at(0).time > KEEP) TRACKS.remove(le.getId());
            return;
        }
        if (t == null) TRACKS.put(le.getId(), t = new Track());
        if (style != null) {
            t.style = style;
            String group = active.clip.group;
            t.tint = "common".equals(group) || "reactions".equals(group) || "poses".equals(group)
                    ? (le == mc.player ? MotionBlurStyle.tintOfCharacter(ClientState.character) : MotionBlurStyle.tint(""))
                    : MotionBlurStyle.tint(group);
        }
        Vec3 body = le.getPosition(partial);
        // A teleport: the body jumped far between two frames. Leave the ghost of where it was.
        if (t.count > 0 && lvl >= 2) {
            Sample last = t.at(0);
            double jump = body.distanceTo(new Vec3(last.bx, last.by, last.bz));
            if (jump > 3.0 && time - last.time < 2f) {
                Vec3 from = new Vec3(last.bones[Bone.CHEST.ordinal() * 3], last.bones[Bone.CHEST.ordinal() * 3 + 1], last.bones[Bone.CHEST.ordinal() * 3 + 2]);
                addGhost(new Ghost(last.bones.clone(), from, bones[Bone.CHEST.ordinal()], time, t.tint));
                t.count = 0; // the smear and afterimages must not stretch across the jump
            }
        }
        if (t.count > 0 && time - t.at(0).time < MIN_GAP) {
            write(t.at(0), bones, body, time, style != null); // replace the newest: always exactly the live pose
        } else {
            t.head = (t.head + 1) % RING;
            t.count = Math.min(RING, t.count + 1);
            write(t.at(0), bones, body, time, style != null);
        }
        if (style == null && time - newestAttack(t) > KEEP) {
            t.style = null;
        }
    }

    // Your own position, frame to frame (the streak needs no skeleton: in first person yours isn't drawn).
    @Nullable private static Vec3 ownPos;
    private static float ownTime;
    @Nullable private static AnimPlayer.Instance ownStreaked;

    /** Your own big move: the screen streak, once per clip, when the body is really moving. */
    private static void localStreak(Minecraft mc, @Nullable AnimPlayer.Instance active, @Nullable MotionBlurStyle style, float time,
                                    float partial, int lvl) {
        Vec3 pos = mc.player.getPosition(partial);
        Vec3 prev = ownPos;
        float dt = time - ownTime;
        ownPos = pos;
        ownTime = time;
        if (prev == null || dt <= 1e-3f || dt > 2f || lvl < 2 || !JJKConfig.get().client.screenBlur) return;
        Vec3 v = pos.subtract(prev).scale(1 / dt);
        if (v.length() > 3.0) {
            startStreak(0); // a teleport: the arrival rushes in
            ownStreaked = active;
            return;
        }
        if (style == null || !style.has(MotionBlurStyle.STREAK) || active == ownStreaked || v.length() < 0.55) return;
        ownStreaked = active;
        Vec3 f = mc.player.getViewVector(partial);
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(f).normalize();
        double vf = Math.abs(v.dot(f)), vr = Math.abs(v.dot(right)), vu = Math.abs(v.dot(up));
        startStreak(vu > vf && vu > vr ? 2 : vr > vf ? 1 : 0);
    }

    private static float newestAttack(Track t) {
        for (int k = 0; k < t.count; k++) if (t.at(k).attacking) return t.at(k).time;
        return -1e9f;
    }

    private static void write(Sample s, Vec3[] bones, Vec3 body, float time, boolean attacking) {
        s.time = time;
        s.attacking = attacking;
        s.bx = body.x;
        s.by = body.y;
        s.bz = body.z;
        for (int b = 0; b < Bone.COUNT; b++) {
            s.bones[b * 3] = bones[b].x;
            s.bones[b * 3 + 1] = bones[b].y;
            s.bones[b * 3 + 2] = bones[b].z;
        }
        for (int l = 0; l < LIMBS; l++) {
            Vec3 tip = bones[TIP[l].ordinal()], mid = bones[MID[l].ordinal()];
            // The fist (or foot) itself: past the wrist (ankle) along the forearm (shin).
            Vec3 d = tip.subtract(mid);
            double len = d.length();
            Vec3 fist = len > 1e-4 ? tip.add(d.scale((l < 2 ? 0.16 : 0.12) / len)) : tip;
            s.tip[l * 3] = fist.x;
            s.tip[l * 3 + 1] = fist.y;
            s.tip[l * 3 + 2] = fist.z;
            s.mid[l * 3] = mid.x + (fist.x - mid.x) * 0.45;
            s.mid[l * 3 + 1] = mid.y + (fist.y - mid.y) * 0.45;
            s.mid[l * 3 + 2] = mid.z + (fist.z - mid.z) * 0.45;
        }
    }

    // ---- layer 1: limb smears ----

    private static void drawSmears(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Track t, float time, float q) {
        MotionBlurStyle st = t.style;
        float life = st.smearTicks() * (0.75f + 0.25f * q);
        // Samples within the smear's life, newest first.
        int n = 0;
        while (n < t.count && time - t.at(n).time <= life) n++;
        if (n < 2) return;
        float[] col = lift(t.tint, 0.65f);
        for (int l = 0; l < LIMBS; l++) {
            // Speed of this limb per sample (blocks a tick); bright only while fast and attacking.
            float[] k = new float[n];
            boolean any = false;
            float peak = 0;
            for (int i = 0; i < n - 1; i++) {
                Sample a = t.at(i), b = t.at(i + 1);
                float dt = Math.max(0.03f, a.time - b.time);
                double dx = a.tip[l * 3] - b.tip[l * 3], dy = a.tip[l * 3 + 1] - b.tip[l * 3 + 1], dz = a.tip[l * 3 + 2] - b.tip[l * 3 + 2];
                double step = Math.sqrt(dx * dx + dy * dy + dz * dz);
                float speed = step > 3 ? 0 : (float) (step / dt);
                float v = a.attacking ? clamp((speed - st.threshold()) / (st.threshold() * 1.2f)) : 0;
                k[i] = v;
                if (i < 2) peak = Math.max(peak, speed);
                any |= v > 0.02f;
            }
            k[n - 1] = k[n - 2] * 0.5f;
            if (!any) continue;
            // Rebuild the arc smoothly between samples (newest first: row 0 is the limb now).
            int rows = (n - 1) * SUB + 1;
            Vector3f[] tip = new Vector3f[rows], mid = new Vector3f[rows];
            float[] band = new float[rows], w = new float[rows], ea = new float[rows];
            for (int r = 0; r < rows; r++) {
                int i = Math.min(n - 2, r / SUB);
                float u = r == rows - 1 ? 1 : (r - i * SUB) / (float) SUB;
                if (r == rows - 1) i = n - 2;
                Sample p0 = t.at(Math.max(0, i - 1)), p1 = t.at(i), p2 = t.at(i + 1), p3 = t.at(Math.min(n - 1, i + 2));
                tip[r] = catmull(p0.tip, p1.tip, p2.tip, p3.tip, l, u, cam);
                mid[r] = catmull(p0.mid, p1.mid, p2.mid, p3.mid, l, u, cam);
                float age = (time - (p1.time + (p2.time - p1.time) * u)) / life;
                float fade = clamp(1 - age);
                float kk = k[i] + (k[i + 1] - k[i]) * u;
                // Sharp core, soft tail: full right at the limb, falling off fast behind it.
                float shape = fade * fade;
                band[r] = 0.8f * kk * shape * q;
                w[r] = (0.09f * st.width()) * (0.35f + 0.65f * fade) * (l < 2 ? 1f : 1.15f);
                ea[r] = Math.min(1f, 0.9f * kk * shape);
            }
            Glow.sweep(c, ps, mid, tip, band, 0.12f, col[0], col[1], col[2]);
            Glow.ribbon(c, ps, tip, w, ea, col[0], col[1], col[2]);
            // Speed lines along the outer edge of the arc (the front two thirds of it).
            if (q >= 0.7f) {
                int lines = st.finisher() ? 3 : 2;
                int len = Math.max(2, rows * 2 / 3);
                for (int s = 0; s < lines; s++) {
                    Vector3f[] lp = new Vector3f[len];
                    float[] lw = new float[len], la = new float[len];
                    float off = (0.06f + 0.06f * s) * st.width();
                    for (int r = 0; r < len; r++) {
                        Vector3f out = new Vector3f(tip[r]).sub(mid[r]);
                        if (out.lengthSquared() > 1e-8f) out.normalize(off);
                        lp[r] = new Vector3f(tip[r]).add(out);
                        lw[r] = 0.006f + 0.004f * (1 - r / (float) len);
                        la[r] = ea[r] * (0.55f - 0.12f * s);
                    }
                    Glow.ribbon(c, ps, lp, lw, la, 1f, 1f, 1f);
                }
            }
            // The smear frame: at a finisher's peak, the limb drawn stretched back along its path for a couple of frames.
            if (st.finisher() && peak > st.threshold() * 3.2f) t.smearFrameUntil = time + 1.4f;
            if (st.finisher() && time < t.smearFrameUntil && rows >= 3) {
                int len = Math.min(rows, SUB * 2 + 1);
                Vector3f[] sp = new Vector3f[len];
                float[] sw = new float[len], sa = new float[len];
                for (int r = 0; r < len; r++) {
                    sp[r] = tip[r];
                    float v = 1 - r / (float) (len - 1);
                    sw[r] = 0.1f * st.width() * (0.4f + 0.6f * v);
                    sa[r] = 0.85f * v;
                }
                Glow.inkBand(c, ps, sp, sw, 0.6f, col[0] * 0.95f, col[1] * 0.95f, col[2] * 0.95f, sa);
            }
        }
    }

    // ---- layer 2: afterimages ----

    private static final Bone[][] CHAINS = {
            {Bone.HIPS, Bone.CHEST, Bone.NECK, Bone.HEAD},
            {Bone.RIGHT_ARM, Bone.RIGHT_FOREARM, Bone.RIGHT_HAND},
            {Bone.LEFT_ARM, Bone.LEFT_FOREARM, Bone.LEFT_HAND},
            {Bone.RIGHT_THIGH, Bone.RIGHT_SHIN, Bone.RIGHT_FOOT},
            {Bone.LEFT_THIGH, Bone.LEFT_SHIN, Bone.LEFT_FOOT}};
    private static final float[] CHAIN_W = {0.2f, 0.085f, 0.085f, 0.1f, 0.1f};

    private static void drawAfterimages(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Track t, float time, float q) {
        if (t.count < 3) return;
        Sample now = t.at(0);
        int ghosts = q >= 1f ? 5 : q >= 0.8f ? 4 : 3;
        float spacing = 0.7f; // ticks between ghosts
        for (int g = 1; g <= ghosts; g++) {
            float want = now.time - g * spacing;
            // The two samples either side of that moment, and the pose between them.
            Sample newer = null, older = null;
            for (int k = 0; k < t.count; k++) {
                Sample x = t.at(k);
                if (x.time <= want) {
                    older = x;
                    newer = k > 0 ? t.at(k - 1) : x;
                    break;
                }
            }
            if (older == null || !older.attacking || want - older.time > 2.5f) continue;
            float u = newer.time - older.time > 1e-4f ? clamp((want - older.time) / (newer.time - older.time)) : 0;
            for (int i = 0; i < POSE.length; i++) POSE[i] = older.bones[i] + (newer.bones[i] - older.bones[i]) * u;
            double ox = older.bx + (newer.bx - older.bx) * u, oy = older.by + (newer.by - older.by) * u, oz = older.bz + (newer.bz - older.bz) * u;
            double moved = Math.sqrt(sq(now.bx - ox) + sq(now.by - oy) + sq(now.bz - oz));
            if (moved < 0.22 + 0.08 * g) continue; // only a body that has really moved leaves itself behind
            float a = 0.7f * (1 - (g - 1) / (float) ghosts) * clamp((float) (moved - 0.2) / 0.5f) * q;
            // Each later ghost a little further from the body's colour toward white.
            float[] col = lift(t.tint, 0.15f + 0.1f * g);
            silhouette(c, ps, cam, POSE, a, col);
        }
    }

    /** A flat, glowing silhouette of a pose (bone joints, world). */
    private static void silhouette(SubmitNodeCollector c, PoseStack ps, Vec3 cam, double[] bones, float alpha, float[] col) {
        if (alpha <= 0.01f) return;
        for (int ch = 0; ch < CHAINS.length; ch++) {
            Bone[] chain = CHAINS[ch];
            int n = chain.length + 1;
            Vector3f[] pts = new Vector3f[n];
            float[] w = new float[n], a = new float[n];
            for (int i = 0; i < chain.length; i++) pts[i] = rel(bones, chain[i].ordinal(), cam);
            // Past the last joint: the head's top, the fist, the toe.
            Vector3f last = pts[chain.length - 1], prev = pts[chain.length - 2];
            Vector3f ext = new Vector3f(last).sub(prev);
            float extLen = ch == 0 ? 0.45f : 0.16f;
            if (ext.lengthSquared() > 1e-8f) ext.normalize(extLen);
            pts[n - 1] = new Vector3f(last).add(ext);
            for (int i = 0; i < n; i++) {
                w[i] = CHAIN_W[ch] * (ch == 0 && i >= chain.length - 1 ? 1.15f : 1f);
                a[i] = alpha;
            }
            // Alpha-blended, not additive: a glow would vanish against a bright sky or floor.
            Glow.inkBand(c, ps, pts, w, 0.45f, col[0], col[1], col[2], a);
        }
        if (DEBUG) ghostsDrawn++;
    }

    private static int ghostsDrawn;

    // ---- teleport ghosts ----

    private static void addGhost(Ghost g) {
        for (int i = 0; i < GHOSTS.length; i++) {
            if (GHOSTS[i] == null) {
                GHOSTS[i] = g;
                return;
            }
        }
        GHOSTS[0] = g;
    }

    private static void drawGhosts(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float time, float q) {
        for (int i = 0; i < GHOSTS.length; i++) {
            Ghost g = GHOSTS[i];
            if (g == null) continue;
            float age = time - g.start;
            if (age > 5f || age < -1f) {
                GHOSTS[i] = null;
                continue;
            }
            float fade = clamp(1 - age / 5f);
            // The ghost left at the start: bright, flickering as it cracks apart.
            float flicker = 0.8f + 0.2f * (float) Math.sin(age * 9.0);
            silhouette(c, ps, cam, g.bones, 0.7f * fade * flicker * q, lift(g.tint, 0.4f));
            // Its cracks: a few jagged white lines through it, spreading as it fades.
            Random r = new Random(Double.doubleToLongBits(g.from.x * 31 + g.from.z));
            Vector3f centre = new Vector3f((float) (g.from.x - cam.x), (float) (g.from.y - cam.y), (float) (g.from.z - cam.z));
            for (int k = 0; k < 4; k++) {
                Vector3f[] pts = new Vector3f[4];
                Vector3f p = new Vector3f(centre).add((r.nextFloat() - 0.5f) * 0.3f, (r.nextFloat() - 0.5f) * 0.8f, (r.nextFloat() - 0.5f) * 0.3f);
                for (int j = 0; j < 4; j++) {
                    pts[j] = new Vector3f(p);
                    p.add((r.nextFloat() - 0.5f) * 0.35f * (0.4f + age / 5f), (r.nextFloat() - 0.5f) * 0.35f, (r.nextFloat() - 0.5f) * 0.35f);
                }
                Glow.ribbon(c, ps, pts, new float[] {0.012f, 0.012f, 0.01f, 0.006f}, new float[] {fade, fade, fade * 0.7f, 0}, 1f, 1f, 1f);
            }
            // The tear between start and end, only in its first instant.
            if (age < 1.6f) {
                float k = 1 - age / 1.6f;
                Vector3f a = new Vector3f((float) (g.from.x - cam.x), (float) (g.from.y - cam.y), (float) (g.from.z - cam.z));
                Vector3f b = new Vector3f((float) (g.to.x - cam.x), (float) (g.to.y - cam.y), (float) (g.to.z - cam.z));
                int seg = 8;
                Vector3f[] pts = new Vector3f[seg + 1];
                float[] w = new float[seg + 1], al = new float[seg + 1];
                for (int s = 0; s <= seg; s++) {
                    float u = s / (float) seg;
                    pts[s] = new Vector3f(a).lerp(b, u);
                    w[s] = 0.05f * (0.3f + 0.7f * u) * k;
                    al[s] = 0.85f * k * (0.25f + 0.75f * u);
                }
                Glow.ribbon(c, ps, pts, w, al, g.tint[0], g.tint[1], g.tint[2]);
                for (int s = 0; s <= seg; s++) w[s] *= 0.35f;
                Glow.ribbon(c, ps, pts, w, al, 1f, 1f, 1f);
            }
        }
    }

    // ---- layer 4: barrages ----

    private static void spawnRush(LivingEntity le, Track t, float time, float partial) {
        if (!t.at(0).attacking || time - t.lastRush < 0.45f) return;
        t.lastRush = time;
        Vec3 f = le.getViewVector(partial);
        Vec3 flat = new Vec3(f.x, 0, f.z);
        if (flat.lengthSqr() < 1e-6) return;
        flat = flat.normalize();
        Vec3 side = new Vec3(-flat.z, 0, flat.x);
        Vec3 chest = le.getPosition(partial).add(0, le.getBbHeight() * 0.62, 0);
        for (int k = 0; k < 2; k++) {
            int i = rushNext;
            rushNext = (rushNext + 1) % RUSH_POOL;
            Vec3 p = chest.add(flat.scale(0.45 + RND.nextDouble() * 0.35)).add(side.scale((RND.nextDouble() - 0.5) * 0.9))
                    .add(0, (RND.nextDouble() - 0.5) * 0.6, 0);
            Vec3 d = flat.add(side.scale((RND.nextDouble() - 0.5) * 0.25)).add(0, (RND.nextDouble() - 0.5) * 0.2, 0).normalize();
            RUSH_POS[i * 3] = p.x;
            RUSH_POS[i * 3 + 1] = p.y;
            RUSH_POS[i * 3 + 2] = p.z;
            RUSH_DIR[i * 3] = d.x;
            RUSH_DIR[i * 3 + 1] = d.y;
            RUSH_DIR[i * 3 + 2] = d.z;
            RUSH_START[i] = time;
            RUSH_TINT[i] = lift(t.tint, 0.6f);
        }
        // The ring of speed lines in front, round where the blows land (each burst a fresh random ring).
        int i = rushNext;
        rushNext = (rushNext + 1) % RUSH_POOL;
        Vec3 centre = chest.add(flat.scale(1.5));
        RUSH_POS[i * 3] = centre.x;
        RUSH_POS[i * 3 + 1] = centre.y;
        RUSH_POS[i * 3 + 2] = centre.z;
        RUSH_DIR[i * 3] = flat.x;
        RUSH_DIR[i * 3 + 1] = 0;
        RUSH_DIR[i * 3 + 2] = flat.z;
        RUSH_START[i] = time;
        RUSH_TINT[i] = null; // marks a ring
    }

    private static void drawRush(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float time, float q) {
        for (int i = 0; i < RUSH_POOL; i++) {
            float age = time - RUSH_START[i];
            if (age < 0 || age > 2f) continue;
            float fade = clamp(1 - age / 2f);
            Vector3f p = new Vector3f((float) (RUSH_POS[i * 3] - cam.x), (float) (RUSH_POS[i * 3 + 1] - cam.y), (float) (RUSH_POS[i * 3 + 2] - cam.z));
            Vector3f d = new Vector3f((float) RUSH_DIR[i * 3], (float) RUSH_DIR[i * 3 + 1], (float) RUSH_DIR[i * 3 + 2]);
            if (RUSH_TINT[i] == null) {
                // A ring of radial speed lines, in the plane facing along the blows, behind the target.
                Vector3f side = new Vector3f(-d.z, 0, d.x);
                Vector3f up = new Vector3f(0, 1, 0);
                Random r = new Random(Float.floatToIntBits(RUSH_START[i]));
                int lines = (int) (10 * q);
                for (int k = 0; k < lines; k++) {
                    double ang = r.nextDouble() * Math.PI * 2;
                    Vector3f dir = new Vector3f(side).mul((float) Math.cos(ang)).add(new Vector3f(up).mul((float) Math.sin(ang)));
                    float r0 = 0.85f + r.nextFloat() * 0.3f, r1 = r0 + 0.5f + r.nextFloat() * 0.5f;
                    Vector3f a = new Vector3f(p).add(new Vector3f(dir).mul(r0)), b = new Vector3f(p).add(new Vector3f(dir).mul(r1));
                    Glow.ribbon(c, ps, new Vector3f[] {a, b}, new float[] {0.004f, 0.016f}, new float[] {0.75f * fade, 0}, 1f, 1f, 1f);
                }
                continue;
            }
            // One fist's smear: a short tapered streak along the blow, the fist at its front.
            float len = 0.55f;
            int n = 5;
            Vector3f[] pts = new Vector3f[n];
            float[] w = new float[n], a = new float[n];
            for (int k = 0; k < n; k++) {
                float u = k / (float) (n - 1);
                pts[k] = new Vector3f(p).sub(new Vector3f(d).mul(len * u));
                w[k] = 0.075f * (1 - 0.7f * u);
                a[k] = 0.7f * fade * (1 - u) * q;
            }
            float[] col = RUSH_TINT[i];
            // Alpha-blended like the silhouettes, so the fists read against a bright background too.
            Glow.inkBand(c, ps, pts, w, 0.45f, col[0], col[1], col[2], a);
        }
    }

    // ---- layer 3: the screen streak (read by ImpactFrames.current) ----

    private static void startStreak(int kind) {
        if (level() < 2 || !JJKConfig.get().client.screenBlur) return;
        streakKind = kind;
        streakStart = System.nanoTime();
    }

    /** The screen streak's post effect this frame, or null. Never while an impact frame plays (the caller checks). */
    @Nullable
    public static Identifier streakEffect() {
        if (streakKind < 0) return null;
        double ms = (System.nanoTime() - streakStart) / 1e6;
        if (ms >= STREAK_B) {
            streakKind = -1;
            return null;
        }
        return STREAK[streakKind * 2 + (ms < STREAK_A ? 0 : 1)];
    }

    /** Tests: start a streak now (0 zoom, 1 horizontal, 2 vertical). */
    public static void streakForTest(int kind) {
        startStreak(kind);
    }

    // ---- helpers ----

    private static float[] lift(float[] c, float toWhite) {
        return new float[] {c[0] + (1 - c[0]) * toWhite, c[1] + (1 - c[1]) * toWhite, c[2] + (1 - c[2]) * toWhite};
    }

    private static Vector3f catmull(double[] p0, double[] p1, double[] p2, double[] p3, int l, float t, Vec3 cam) {
        double t2 = t * t, t3 = t2 * t;
        double a = -0.5 * t3 + t2 - 0.5 * t, b = 1.5 * t3 - 2.5 * t2 + 1, cc = -1.5 * t3 + 2 * t2 + 0.5 * t, d = 0.5 * t3 - 0.5 * t2;
        int o = l * 3;
        return new Vector3f(
                (float) (p0[o] * a + p1[o] * b + p2[o] * cc + p3[o] * d - cam.x),
                (float) (p0[o + 1] * a + p1[o + 1] * b + p2[o + 1] * cc + p3[o + 1] * d - cam.y),
                (float) (p0[o + 2] * a + p1[o + 2] * b + p2[o + 2] * cc + p3[o + 2] * d - cam.z));
    }

    private static Vector3f rel(double[] bones, int b, Vec3 cam) {
        return new Vector3f((float) (bones[b * 3] - cam.x), (float) (bones[b * 3 + 1] - cam.y), (float) (bones[b * 3 + 2] - cam.z));
    }

    private static double sq(double v) {
        return v * v;
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
