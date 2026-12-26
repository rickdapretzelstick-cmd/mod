package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Short-lived geometric effects drawn with additive light. These are the building blocks each technique composes into
 * its own visual language:
 * <ul>
 *   <li>FLASH: camera-facing glow that shrinks and fades (impact light).</li>
 *   <li>RING: camera-facing shockwave ring.</li>
 *   <li>RIPPLE: ring in a plane facing a direction (Infinity's spatial ripple, bow shocks).</li>
 *   <li>GROUND: flat horizontal shockwave rolling along the ground.</li>
 *   <li>LENS: a shock shell, crisp at its silhouette, that grows or collapses (space distorting: teleport, Awakening).</li>
 *   <li>BEAM: glowing line between two points (teleport streaks, the Awakening pillar, swing trails).</li>
 *   <li>BOLT: lightning between two points, re-forking every tick so it crackles.</li>
 *   <li>SWIRL: a comet-tailed arc whipping round a point (wind and energy wrapping a charge).</li>
 *   <li>INK: an alpha-blended blot of dark energy or smoke that swells and thins away.</li>
 * </ul>
 * Every effect can start after a delay, so impacts can be sequenced (compression → release → aftershock).
 */
public final class Flashes {
    public enum Type { FLASH, RING, RIPPLE, GROUND, LENS, BEAM, DARK_BEAM, BOLT, SWIRL, INK, BLACK_BOLT, SHOCK, SPIKE, AIR_RING }

    private static final List<Effect> ACTIVE = new ArrayList<>();
    private static final int MAX = 320;

    /** {@code color2}: a second colour some types use (a bolt's core, a shock ring's edge); null for their default. */
    private record Effect(Type type, Vec3 pos, Vec3 dir, float[] color, float from, float to, float alpha, int life, long start, float width,
                          float spin, int seed, float[] color2) {
        Effect(Type type, Vec3 pos, Vec3 dir, float[] color, float from, float to, float alpha, int life, long start, float width) {
            this(type, pos, dir, color, from, to, alpha, life, start, width, 0, SEEDS.nextInt(), null);
        }

        Effect(Type type, Vec3 pos, Vec3 dir, float[] color, float from, float to, float alpha, int life, long start, float width,
               float spin, int seed) {
            this(type, pos, dir, color, from, to, alpha, life, start, width, spin, seed, null);
        }
    }

    private static final java.util.Random SEEDS = new java.util.Random();

    private Flashes() {}

    private static void add(Effect e) {
        if (ACTIVE.size() >= MAX) ACTIVE.removeFirst();
        ACTIVE.add(e);
    }

    public static void flash(Vec3 pos, float size, float[] c, int life, long now) {
        add(new Effect(Type.FLASH, pos, Vec3.ZERO, c, size, size * 0.25f, 0.9f, life, now, 0));
    }

    public static void flash(Vec3 pos, float from, float to, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.FLASH, pos, Vec3.ZERO, c, from, to, alpha, life, start, 0));
    }

    public static void ring(Vec3 pos, float from, float to, float[] c, float alpha, int life, long now) {
        add(new Effect(Type.RING, pos, Vec3.ZERO, c, from, to, alpha, life, now, 0));
    }

    public static void ripple(Vec3 pos, Vec3 normal, float from, float to, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.RIPPLE, pos, normal, c, from, to, alpha, life, start, 0));
    }

    public static void ground(Vec3 pos, float from, float to, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.GROUND, pos, new Vec3(0, 1, 0), c, from, to, alpha, life, start, 0));
    }

    public static void lens(Vec3 pos, float from, float to, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.LENS, pos, Vec3.ZERO, c, from, to, alpha, life, start, 0));
    }

    /** Beam from {@code a} to {@code b}. */
    public static void beam(Vec3 a, Vec3 b, float width, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.BEAM, a, b.subtract(a), c, 1, 1, alpha, life, start, width));
    }

    /** A dark (alpha-blended, not additive) beam: the black cores of Sukuna's slashes, visible against anything. */
    public static void darkBeam(Vec3 a, Vec3 b, float width, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.DARK_BEAM, a, b.subtract(a), c, 1, 1, alpha, life, start, width));
    }

    /** Lightning from {@code a} to {@code b}: it re-forks every tick, so it crackles for its whole life. */
    public static void bolt(Vec3 a, Vec3 b, float width, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.BOLT, a, b.subtract(a), c, 1, 1, alpha, life, start, width));
    }

    /**
     * An arc whipping round {@code pos} in the plane facing {@code normal}: its radius runs {@code from} to {@code to} while
     * its head turns {@code spin} radians a tick (negative the other way), trailing a tail {@code sweep} radians long.
     */
    public static void swirl(Vec3 pos, Vec3 normal, float from, float to, float sweep, float spin, float width, float[] c, float alpha, int life,
                             long start) {
        add(new Effect(Type.SWIRL, pos, normal, c, from, to, alpha, life, start, width, spin, Float.floatToIntBits(sweep)));
    }

    /** A blot of dark energy or smoke (drawn darker than what's behind it) swelling from {@code from} to {@code to}. */
    public static void ink(Vec3 pos, float from, float to, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.INK, pos, Vec3.ZERO, c, from, to, alpha, life, start, 0));
    }

    /** Black Flash crimson: the rim of its black lightning and the edge of its pressure rings. */
    private static final float[] BF_RIM = {0.85f, 0.02f, 0.06f};
    private static final float[] BF_CORE = {0.01f, 0.0f, 0.01f};

    /**
     * Black lightning from {@code a} to {@code b}: a hard black core with a thin crimson rim, re-jagged every tick so it
     * crackles, with {@code forks} branches. {@code jag} is how far it zigzags (a share of its length; 0 a straight streak).
     */
    public static void blackBolt(Vec3 a, Vec3 b, float width, float jag, int forks, float alpha, int life, long start) {
        add(new Effect(Type.BLACK_BOLT, a, b.subtract(a), BF_RIM, jag, forks, alpha, life, start, width));
    }

    /** As {@link #blackBolt}, in any colours: a {@code core} with a {@code rim} (null: a rimless streak). */
    public static void bolt(Vec3 a, Vec3 b, float width, float jag, int forks, float[] core, float[] rim, float alpha, int life, long start) {
        add(new Effect(Type.BLACK_BOLT, a, b.subtract(a), rim, jag, forks, alpha, life, start, width, 0, SEEDS.nextInt(), core));
    }

    /** As {@link #shock}, with its edge in {@code edge} instead of Black Flash crimson. */
    public static void shock(Vec3 pos, Vec3 normal, float from, float to, float width, float[] c, float[] edge, float alpha, float speed, int life,
                             long start) {
        add(new Effect(Type.SHOCK, pos, normal, c, from, to, alpha, life, start, width, speed, SEEDS.nextInt(), edge));
    }

    /**
     * A ring of pushed air at {@code pos} facing along {@code axis} (the impact kit's shockwave): it widens from
     * {@code from} to {@code to} while it travels {@code speed} blocks a tick along the axis, fading as it goes.
     */
    public static void airRing(Vec3 pos, Vec3 axis, float from, float to, float width, float[] c, float alpha, float speed, int life, long start) {
        add(new Effect(Type.AIR_RING, pos, axis, c, from, to, alpha, life, start, width, speed, SEEDS.nextInt()));
    }

    /**
     * A sharp spike from {@code a} to a point at {@code b}, alpha-blended and camera-facing: full {@code width} at its root
     * with a hard edge, tapering to nothing. An impact star's ray, a burst of grit drawn as a line.
     */
    public static void spike(Vec3 a, Vec3 b, float width, float[] c, float alpha, int life, long start) {
        add(new Effect(Type.SPIKE, a, b.subtract(a), c, 1, 1, alpha, life, start, width));
    }

    /**
     * A thin, sharp pressure ring facing {@code normal}, alpha-blended so it can be dark: radius {@code from} to {@code to},
     * travelling {@code speed} blocks a tick along its normal. The air a punch shoves out of its way.
     */
    public static void shock(Vec3 pos, Vec3 normal, float from, float to, float width, float[] c, float alpha, float speed, int life, long start) {
        add(new Effect(Type.SHOCK, pos, normal, c, from, to, alpha, life, start, width, speed, SEEDS.nextInt()));
    }

    public static void clear() {
        ACTIVE.clear();
        BlackFlashFracture.clear();
        MotionBlur.clear();
        LoveBeams.clear();
        RyuBeams.clear();
        RifleBeams.clear();
        BattoCircleRenderer.clear();
        MiwaDeflects.clear();
        MiwaSpectacle.clear();
        MiwaStalk.clear();
        NeverStill.clear();
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, long now, float partial) {
        // Motion blur first: smears sit under every flash and impact.
        MotionBlur.render(c, ps, cam, now, partial);
        BladeTrail.render(c, ps, cam, now, partial);
        BattoCircleRenderer.render(c, ps, cam, now, partial);
        BlackFlashFracture.render(c, ps, cam, camRot, now, partial);
        Glow.lightOnTop(true);
        LoveBeams.render(c, ps, cam, camRot, now, partial);
        RyuBeams.render(c, ps, cam, camRot, now, partial);
        RifleBeams.render(c, ps, cam, camRot, now, partial);
        MiwaDeflects.render(c, ps, cam, camRot, now, partial);
        MiwaSpectacle.render(c, ps, cam, now, partial);
        MiwaStalk.render(c, ps, cam, camRot, now, partial);
        BeamClashVisuals.render(c, ps, cam, camRot, now, partial);
        Glow.lightOnTop(false);
        Iterator<Effect> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Effect f = it.next();
            float age = now - f.start + partial;
            if (age < 0) continue;
            float t = age / f.life;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float ease = 1 - (1 - t) * (1 - t);
            float size = Mth.lerp(ease, f.from, f.to);
            // A flash holds full strength for its first moments, so even a three-tick hit flash is seen, then goes fast.
            float hold = t < 0.2f ? 1f : (1 - t) / 0.8f;
            float a = f.type == Type.FLASH ? f.alpha * hold * hold : f.alpha * (1 - t);
            if (f.type == Type.FLASH || f.type == Type.LENS || f.type == Type.RING) {
                // Seen from inside, a flash covers the whole screen: keep a hint of it, not a white-out.
                double d = cam.distanceTo(f.pos);
                if (d < size) a *= (float) Math.max(0.2, d / size);
                // During a clash, nothing may tint the whole view over the lanes.
                a *= dev.rick.jjk.client.clash.ClashFocus.world(cam, f.pos, size);
            }
            float[] col = f.color;
            ps.pushPose();
            ps.translate(f.pos.x - cam.x, f.pos.y - cam.y, f.pos.z - cam.z);
            switch (f.type) {
                case FLASH -> {
                    Glow.halo(c, ps, camRot, size, col[0], col[1], col[2], a);
                    Glow.halo(c, ps, camRot, size * 0.35f, 1f, 1f, 1f, a);
                }
                case BOLT -> {
                    Vec3 d = f.dir;
                    Glow.bolt(c, ps, new Vector3f(), new Vector3f((float) d.x, (float) d.y, (float) d.z), f.width, col[0], col[1], col[2],
                            f.alpha * (1 - t * t), f.seed * 31L + (long) age);
                }
                case SWIRL -> {
                    orientY(ps, f.dir);
                    float sweep = Float.intBitsToFloat(f.seed);
                    float fade = Math.min(1f, age / 2f) * (1 - t);
                    Glow.swirl(c, ps, size, (f.seed & 7) + f.spin * age, sweep, f.width, col[0], col[1], col[2], f.alpha * fade, 0);
                }
                case INK -> Glow.inkBlob(c, ps, camRot, size, col[0], col[1], col[2], Math.min(1f, f.alpha * (1 - t) * Math.min(1f, age / 1.5f)),
                        f.seed, age);
                case RING -> {
                    ps.rotate(camRot);
                    ps.rotate(Axis.XP.rotationDegrees(90));
                    Glow.ring(c, ps, size, Math.max(0.12f, size * 0.16f), col[0], col[1], col[2], a);
                }
                case RIPPLE, GROUND -> {
                    orientY(ps, f.dir);
                    Glow.ring(c, ps, size, Math.max(0.08f, size * (f.type == Type.GROUND ? 0.22f : 0.12f)), col[0], col[1], col[2], a);
                }
                case LENS -> {
                    Vector3f toCam = new Vector3f((float) (cam.x - f.pos.x), (float) (cam.y - f.pos.y), (float) (cam.z - f.pos.z));
                    // A huge shell filling the view reads as a bubble, not a shockwave: the bigger, the fainter.
                    float big = Mth.clamp(5f / Math.max(0.1f, size), 0.35f, 1f);
                    Glow.shell(c, ps, Math.max(0.05f, size), col[0], col[1], col[2], Math.min(1f, a * 1.3f * big), toCam);
                }
                case DARK_BEAM -> {
                    Vec3 d = f.dir;
                    float len = (float) d.length();
                    if (len > 1e-3) {
                        Vec3 n = d.scale(1 / len);
                        ps.rotate(Axis.YP.rotation((float) Math.atan2(n.x, n.z)));
                        ps.rotate(Axis.XP.rotation((float) Math.asin(Mth.clamp(-n.y, -1, 1))));
                        Glow.darkBeam(c, ps, len, f.width * (1 - t * 0.4f), col[0], col[1], col[2], Math.min(1f, f.alpha * (1 - t * t)));
                    }
                }
                case BLACK_BOLT -> {
                    Vec3 d = f.dir;
                    // Holds full strength for most of its life, then snaps out.
                    float fade = t < 0.55f ? 1f : (1 - t) / 0.45f;
                    Glow.blackBolt(c, ps, new Vector3f(), new Vector3f((float) d.x, (float) d.y, (float) d.z), f.width * (1 - t * 0.35f), f.from,
                            Math.round(f.to), f.color2 != null ? f.color2 : BF_CORE, col, f.alpha * fade, f.seed * 31L + (long) age);
                }
                case SHOCK -> {
                    Vec3 n = f.dir.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : f.dir.normalize();
                    ps.translate(n.x * f.spin * age, n.y * f.spin * age, n.z * f.spin * age);
                    orientY(ps, n);
                    float w = f.width * (1 - t * 0.5f);
                    float[] edge = f.color2 != null ? f.color2 : BF_RIM;
                    Glow.inkRing(c, ps, size, w * 1.8f, edge[0], edge[1], edge[2], a * 0.8f);
                    Glow.inkRing(c, ps, size, w, col[0], col[1], col[2], a);
                }
                case AIR_RING -> {
                    Vec3 n = f.dir.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : f.dir.normalize();
                    float travel = f.spin * age * (1.1f - 0.4f * t);
                    ps.translate(n.x * travel, n.y * travel, n.z * travel);
                    orientY(ps, n);
                    // Snaps to full strength, holds, then thins away.
                    float fa = Math.min(1f, age / 0.8f) * (t < 0.35f ? 1f : (1 - t) / 0.65f);
                    Glow.airRing(c, ps, size, f.width * (1 - t * 0.4f), col[0], col[1], col[2], Math.min(1f, f.alpha * fa), f.seed);
                }
                case SPIKE -> {
                    Vec3 d = f.dir;
                    // Out to full length at once, then it thins away.
                    float w = f.width * (1 - t);
                    Vector3f tip = new Vector3f((float) d.x, (float) d.y, (float) d.z);
                    Vector3f[] pts = {new Vector3f(), new Vector3f(tip).mul(0.45f), tip};
                    float aa = Math.min(1f, f.alpha * (1 - t * t));
                    Glow.inkBand(c, ps, pts, new float[] {w, w * 0.55f, 0}, 0.7f, col[0], col[1], col[2], new float[] {aa, aa, aa * 0.6f});
                }
                case BEAM -> {
                    Vec3 d = f.dir;
                    float len = (float) d.length();
                    if (len > 1e-3) {
                        Vec3 n = d.scale(1 / len);
                        ps.rotate(Axis.YP.rotation((float) Math.atan2(n.x, n.z)));
                        ps.rotate(Axis.XP.rotation((float) Math.asin(Mth.clamp(-n.y, -1, 1))));
                        float w = f.width * (1 - t * 0.6f);
                        Glow.beam(c, ps, len, w, col[0], col[1], col[2], a);
                        Glow.beam(c, ps, len, w * 0.35f, 1f, 1f, 1f, a);
                    }
                }
            }
            ps.popPose();
        }
    }

    /** Rotates the pose so its +Y axis points along {@code normal} (rings are drawn in the XZ plane). */
    static void orientY(PoseStack ps, Vec3 normal) {
        if (normal.lengthSqr() < 1e-6) return;
        Vector3f n = new Vector3f((float) normal.x, (float) normal.y, (float) normal.z).normalize();
        ps.rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), n));
    }
}
