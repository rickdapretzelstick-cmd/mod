package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.anim.rig.Bone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Miwa walking someone down (AbsoluteDraw): the light that runs along her raised blade, her eyes coming up behind it and
 * burning until the cut lands (trailing a little light as she walks), and the line her sword's point carves in the ground.
 */
public final class MiwaStalk {
    private static final float[] PALE = {0.42f, 0.72f, 1f};
    /** When the light runs along the blade and when the eyes come up (ticks into the glare). */
    private static final float RUN = 11, RUN_LASTS = 9, EYES = 16;
    /** How long the line in the ground stays, and how long it glows. */
    private static final float SCAR = 110, HOT = 26;

    /** A point of the cut: {@code width} 0 where it breaks off or starts again, {@code chip} a crack off one side (blocks). */
    private record Mark(Vec3 at, float time, float width, float chip) {}

    private record Look(Vec3 left, Vec3 right, float time) {}

    private static final class Stalk {
        long since, eyesEnd = Long.MAX_VALUE / 2;
        long dragFrom = Long.MAX_VALUE, dragEnd = Long.MAX_VALUE, windFrom = Long.MAX_VALUE / 2;
        final ArrayDeque<Look> looks = new ArrayDeque<>();
        final List<Mark> marks = new ArrayList<>();
    }

    private static final Map<Integer, Stalk> STALKS = new HashMap<>();
    private static final Random RNG = new Random();

    private MiwaStalk() {}

    public static void begin(int id, long now) {
        Stalk s = new Stalk();
        s.since = now;
        STALKS.put(id, s);
    }

    /** The point is down from {@code from} on. */
    public static void drag(int id, long from) {
        Stalk s = STALKS.get(id);
        if (s != null) s.dragFrom = from;
    }

    /** She sets herself for the heavy cut, the point still in the ground until it is ripped up out of it; the eyes go out a little after it has landed. */
    public static void lift(int id, long now, int wind) {
        Stalk s = STALKS.get(id);
        if (s == null) return;
        s.windFrom = now;
        s.dragEnd = now + wind;
        s.eyesEnd = now + wind + 10;
    }

    /** It is over (however it ended): what she left in the ground fades by itself. */
    public static void end(int id, long now) {
        Stalk s = STALKS.get(id);
        if (s == null) return;
        s.dragEnd = Math.min(s.dragEnd, now);
        s.eyesEnd = Math.min(s.eyesEnd, now + 4);
    }

    public static void clear() {
        STALKS.clear();
    }

    /**
     * Where the point is cutting the ground this tick, or null when it isn't (she isn't walking, or it has skipped into the
     * air).
     */
    @Nullable
    public static Vec3 carve(int id, long now) {
        Stalk s = STALKS.get(id);
        double[] depth = new double[1];
        return s == null || now < s.dragFrom || now >= s.dragEnd ? null : ground(id, depth);
    }

    /** The ground at the sword's point, exactly where it is drawn, or null when it isn't in it. {@code depth}: how far in. */
    @Nullable
    private static Vec3 ground(int id, double[] depth) {
        Minecraft mc = Minecraft.getInstance();
        Vec3[] steel = BladeTrail.edge(id);
        if (steel == null || mc.level == null) return null;
        Vec3 tip = steel[steel.length - 1];
        // (Let fall, it swings down past the front of her first: it is down once it is out behind her.)
        if (!(mc.level.getEntity(id) instanceof LivingEntity her) || tip.subtract(her.position()).dot(Vec3.directionFromRotation(0, her.yBodyRot)) > -0.2) return null;
        var hit = mc.level.clip(new ClipContext(tip.add(0, 0.6, 0), tip.add(0, -0.9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.MISS) return null;
        depth[0] = hit.getLocation().y - tip.y;
        if (depth[0] < -0.03) return null;
        // (Where the steel goes into the ground, not where its point is under it.)
        Vec3 above = steel[steel.length - 2], at = tip;
        if (above.y > hit.getLocation().y && tip.y < hit.getLocation().y) at = tip.lerp(above, (hit.getLocation().y - tip.y) / (above.y - tip.y));
        return new Vec3(at.x, hit.getLocation().y + 0.02, at.z);
    }

    /** Every frame: the cut carried on to where the point is now, as wide as it is deep, broken wherever it has skipped out. */
    private static void score(int id, Stalk s, float time) {
        if (time < s.dragFrom || time >= s.dragEnd) return;
        double[] depth = new double[1];
        Vec3 at = ground(id, depth);
        Mark last = s.marks.isEmpty() ? null : s.marks.getLast();
        if (at == null) {
            if (last != null && last.width > 0) s.marks.add(new Mark(last.at, time, 0, 0));
            return;
        }
        if (last != null && last.at.distanceTo(at) < 0.02) return;
        if (last != null && last.width > 0 && last.at.distanceTo(at) > 0.4) {
            // (Swung across to there, not dragged.)
            s.marks.add(last = new Mark(last.at, time, 0, 0));
        }
        if (last == null || last.width == 0) s.marks.add(new Mark(at, time, 0, 0));
        float wide = Mth.clamp(0.45f + (float) depth[0] * 9, 0.4f, 1.7f) * (0.8f + 0.4f * RNG.nextFloat());
        float chip = RNG.nextFloat() < 0.45f ? (RNG.nextBoolean() ? 1 : -1) * (0.05f + 0.1f * RNG.nextFloat()) : 0;
        s.marks.add(new Mark(at.add(0, 0.001, 0), time, wide, chip));
    }

    /** When the {@code i}th catch comes (ticks into the drag): uneven, never the same twice. */
    private static float gap(long seed, int i) {
        return 3f + 3.6f * hash(seed, i);
    }

    private static float hash(long seed, int i) {
        long h = (seed * 31 + i) * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return ((h >>> 40) & 0xFFFF) / 65536f;
    }

    /** {ticks since the last catch, which catch it was}, or null before the first or when nothing is being dragged. */
    private static float @Nullable [] caught(Stalk s, float now) {
        float t = now - s.dragFrom, at = 1.5f;
        if (t < at || now >= s.dragEnd) return null;
        int i = 0;
        while (t - at >= gap(s.since, i)) at += gap(s.since, i++);
        return new float[] {t - at, i};
    }

    /**
     * How the sword is thrown about by the ground at this moment: {its point up out of the clip's line, aside (model pixels),
     * the tug on her arm 0..1}, or null when it isn't in the ground. It bites in, skips clear, drops back and settles.
     */
    public static float @Nullable [] chatter(int id, float now) {
        Stalk s = STALKS.get(id);
        if (s == null || now < s.dragFrom || now >= s.dragEnd) return null;
        float in = Mth.clamp((now - s.dragFrom) / 1.5f, 0, 1);
        // (Wound up for the cut she leans on it: no more skipping, only deeper.)
        float loose = 1 - Mth.clamp((now - s.windFrom) / 2f, 0, 1), up = -1.9f - 0.9f * (1 - loose), aside = 0, tug = 0;
        float[] c = caught(s, now);
        if (c != null) {
            float u = c[0], hard = 0.45f + 0.55f * hash(s.since, 100 + (int) c[1]);
            if (u < 0.9f) {
                float k = Mth.sin(Mth.PI * u / 0.9f * 0.5f);
                up -= 0.9f * hard * k * loose;
                tug = k * hard;
            } else if (u < 2.5f) {
                float k = (u - 0.9f) / 1.6f;
                up += (4.4f * hard * Mth.sin(Mth.PI * k) - 0.9f * hard * (1 - k)) * loose;
                tug = hard * (1 - k);
            } else if (u < 3.5f) {
                up += 0.8f * hard * Mth.sin(Mth.PI * (u - 2.5f)) * loose;
            }
            aside = (hash(s.since, 200 + (int) c[1]) - 0.5f) * 2.4f * (float) Math.exp(-u / 1.4f) * loose;
        }
        up += (0.22f * Mth.sin(now * 5.1f) + 0.16f * Mth.sin(now * 8.7f + 1)) * loose;
        return new float[] {up * in, aside * in, tug * loose};
    }

    /** How hard the point was thrown out of the ground in the tick before {@code now} (0 when it wasn't). */
    public static float skipped(int id, long now) {
        Stalk s = STALKS.get(id);
        float[] c = s == null || now >= s.windFrom ? null : caught(s, now);
        return c == null || c[0] < 0.9f || c[0] >= 1.9f ? 0 : 0.45f + 0.55f * hash(s.since, 100 + (int) c[1]);
    }

    public static List<Integer> ids() {
        return List.copyOf(STALKS.keySet());
    }

    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, long now, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (STALKS.isEmpty() || mc.level == null) return;
        float time = now + partial;
        STALKS.entrySet().removeIf(e -> time - e.getValue().since > 260 || time < e.getValue().since - 5);
        for (Map.Entry<Integer, Stalk> e : STALKS.entrySet()) {
            Stalk s = e.getValue();
            score(e.getKey(), s, time);
            scar(c, ps, cam, s, time);
            float age = time - s.since;
            if (age >= RUN && age < RUN + RUN_LASTS + 3) glare(c, ps, cam, camRot, e.getKey(), (age - RUN) / RUN_LASTS);
            if (age >= EYES && time < s.eyesEnd + 5 && mc.level.getEntity(e.getKey()) instanceof LivingEntity her && her.isAlive())
                eyes(c, ps, cam, camRot, s, her, time, partial, age - EYES);
        }
    }

    /** A star of light running from the guard to the point. */
    private static void glare(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, int id, float k) {
        Vec3[] steel = BladeTrail.edge(id);
        if (steel == null) return;
        float u = Mth.clamp(k, 0, 1), at = u * u * (3 - 2 * u) * (steel.length - 1);
        int i = Math.min(steel.length - 2, (int) at);
        Vec3 p = steel[i].lerp(steel[i + 1], at - i);
        float a = Mth.sin(Mth.PI * Mth.clamp(k / 1.33f, 0.04f, 1)), size = 0.25f + 0.55f * a;
        // The edge itself catches along its whole length as it passes.
        Vector3f[] line = new Vector3f[steel.length];
        float[] w = new float[line.length], la = new float[line.length], wide = new float[line.length];
        for (int j = 0; j < line.length; j++) {
            line[j] = local(steel[j], cam);
            float near = (float) Math.exp(-Mth.square((j - at) / (0.28f * line.length)));
            w[j] = 0.016f * (0.3f + near);
            wide[j] = w[j] * 5;
            la[j] = a * near;
        }
        Glow.ribbon(c.order(2), ps, line, wide, scaled(la, 0.6f), PALE[0], PALE[1], PALE[2]);
        Glow.ribbon(c.order(2), ps, line, w, la, 1f, 1f, 1f);
        star(c, ps, cam, camRot, p, size, 0.028f * (0.4f + a), a);
    }

    /** A four-pointed glint square to the view, its long arms across. */
    private static void star(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, Vec3 p, float size, float width, float a) {
        Vector3f at = local(p, cam);
        // (Toward the eye a little, so what it sits on doesn't cut it in half.)
        at.mul(Math.max(0.5f, 1 - 0.06f / Math.max(0.12f, at.length())));
        for (int k = 0; k < 2; k++) {
            Vector3f d = (k == 0 ? new Vector3f(1, 0.12f, 0) : new Vector3f(-0.12f, 1, 0)).normalize().rotate(camRot).mul(size * (k == 0 ? 1 : 0.6f));
            Vector3f[] l = {new Vector3f(at).sub(d), new Vector3f(d).mul(-0.4f).add(at), new Vector3f(at), new Vector3f(d).mul(0.4f).add(at), new Vector3f(at).add(d)};
            float[] w = {0, width * 0.45f, width, width * 0.45f, 0}, al = {0, a, a, a, 0};
            Glow.ribbon(c.order(2), ps, l, scaled(w, 3.5f), scaled(al, 0.45f), PALE[0], PALE[1], PALE[2]);
            Glow.ribbon(c.order(2), ps, l, w, al, 1f, 1f, 1f);
        }
        halo(c, ps, camRot, at, size * 0.34f, PALE, 0.55f * a);
        halo(c, ps, camRot, at, size * 0.12f, new float[] {1, 1, 1}, a);
    }

    private static void eyes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, Stalk s, LivingEntity her, float time, float partial, float age) {
        Vec3[] bones = HandPos.bones(her, partial), ax = HandPos.axes(her, partial, Bone.HEAD, 1 / 16f);
        if (bones == null || ax == null) return;
        Vec3 head = bones[Bone.HEAD.ordinal()].add(ax[1].scale(3.6)).add(ax[2].scale(4.6));
        Vec3[] eye = {head.subtract(ax[0].scale(2)), head.add(ax[0].scale(2))};
        float in = Mth.clamp(age / 2.5f, 0, 1), out = (float) Mth.clamp((s.eyesEnd + 5 - (double) time) / 5, 0, 1), on = in * out;
        // They come up in a blaze, then burn low and unsteady.
        float blaze = (float) Math.exp(-Math.max(0, age - 1.5f) / 5f) * in;
        float live = on * (0.86f + 0.1f * Mth.sin(time * 0.9f) + 0.06f * Mth.sin(time * 2.3f + 1));
        Look was = s.looks.peekLast();
        if (was == null || time - was.time > 0.24f) s.looks.addLast(new Look(eye[0], eye[1], time));
        while (!s.looks.isEmpty() && time - s.looks.peekFirst().time > 9) s.looks.removeFirst();
        // Only from where her face can be seen.
        double facing = ax[2].normalize().dot(cam.subtract(head).normalize());
        float seen = (float) Mth.clamp((facing + 0.05) * 5, 0, 1);
        for (int i = 0; i < 2; i++) {
            trail(c, ps, cam, s, i, eye[i], time, live * 0.8f);
            if (seen <= 0) continue;
            Vector3f at = local(eye[i], cam);
            halo(c, ps, camRot, at, 0.17f + 0.2f * blaze, PALE, 0.5f * live * seen);
            // The eye itself: a slit of light lying on the face, wider than it is tall.
            Vector3f across = local(ax[0].scale(1.0), Vec3.ZERO);
            Vector3f slant = local(ax[1].scale(i == 0 ? -0.22 : 0.22), Vec3.ZERO);
            Vector3f reach = new Vector3f(across).add(slant);
            float h = 0.03f + 0.012f * blaze, a = live * seen;
            Vector3f[] slit = {new Vector3f(at).sub(reach), new Vector3f(reach).mul(-0.5f).add(at), new Vector3f(at), new Vector3f(reach).mul(0.5f).add(at), new Vector3f(at).add(reach)};
            float[] w = {h * 0.35f, h * 0.9f, h, h * 0.9f, h * 0.35f}, al = {a, a, a, a, a};
            Glow.ribbon(c.order(2), ps, slit, scaled(w, 2.4f), scaled(al, 0.8f), PALE[0], PALE[1], PALE[2]);
            Glow.ribbon(c.order(2), ps, slit, w, al, 1f, 1f, 1f);
            Glow.ribbon(c.order(2), ps, slit, scaled(w, 0.6f), al, 1f, 1f, 1f);
            if (blaze > 0.03f) star(c, ps, cam, camRot, eye[i], 0.62f * blaze + 0.08f, 0.016f * (0.4f + blaze), blaze * seen);
        }
    }

    /** The light an eye leaves behind it as she moves. */
    private static void trail(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stalk s, int side, Vec3 now, float time, float alpha) {
        int n = s.looks.size() + 1;
        if (n < 4 || alpha <= 0.02f) return;
        Vector3f[] p = new Vector3f[n];
        float[] w = new float[n], a = new float[n];
        int i = 0;
        Vec3 prev = null;
        for (Look l : s.looks) {
            Vec3 at = side == 0 ? l.left : l.right;
            // (Brought nearer in one instant, she leaves nothing across the gap.)
            if (prev != null && prev.distanceTo(at) > 0.7) for (int k = 0; k < i; k++) a[k] = 0;
            float u = 1 - (time - l.time) / 9f;
            p[i] = local(at, cam);
            w[i] = 0.03f * u;
            a[i] = alpha * u * u;
            prev = at;
            i++;
        }
        if (prev != null && prev.distanceTo(now) > 0.7) return;
        p[i] = local(now, cam);
        w[i] = 0.03f;
        a[i] = alpha;
        Glow.ribbon(c.order(2), ps, p, scaled(w, 2.6f), scaled(a, 0.5f), PALE[0], PALE[1], PALE[2]);
        Glow.ribbon(c.order(2), ps, p, w, a, 0.8f, 0.92f, 1f);
    }

    /** The line in the ground: a dark cut, white-hot where the point is and cooling behind it. */
    private static void scar(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stalk s, float time) {
        int n = s.marks.size();
        if (n < 2) return;
        Vector3f[] p = new Vector3f[n];
        float[] w = new float[n], earth = new float[n], dark = new float[n], hot = new float[n], glow = new float[n];
        boolean any = false;
        for (int i = 0; i < n; i++) {
            Mark m = s.marks.get(i);
            float age = time - m.time;
            p[i] = local(m.at, cam);
            w[i] = 0.034f * m.width;
            earth[i] = m.width == 0 ? 0 : 0.05f + 0.045f * Math.abs(Mth.sin(i * 2.7f)) + 0.03f * m.width;
            dark[i] = 0.9f * Mth.clamp((SCAR - age) / 30f, 0, 1);
            float heat = Mth.clamp(1 - age / HOT, 0, 1);
            hot[i] = heat * heat;
            glow[i] = 0.1f * Mth.clamp((SCAR - age) / 60f, 0, 1) + 0.5f * heat * heat;
            any |= dark[i] > 0;
        }
        if (!any) return;
        // The turned earth either side of it, ragged; the cut itself, exactly where the point went; the cracks off it.
        Glow.groundBand(c.order(1), ps, p, earth, 0.7f, 0.25f, 0.16f, 0.1f, dark, false);
        for (int i = 1; i < n; i++) {
            Mark m = s.marks.get(i), b = s.marks.get(i - 1);
            Vec3 along = m.at.subtract(b.at);
            if (m.chip == 0 || dark[i] <= 0 || along.lengthSqr() < 1e-6) continue;
            along = along.normalize();
            Vec3 out = new Vec3(-along.z, 0, along.x).scale(m.chip * 1.4).subtract(along.scale(Math.abs(m.chip) * 0.8));
            float[] a = {dark[i], dark[i], dark[i]};
            Glow.groundBand(c.order(1), ps, new Vector3f[] {p[i], local(m.at.add(out.scale(0.5)), cam), local(m.at.add(out), cam)},
                    new float[] {0.03f, 0.02f, 0}, 0.7f, 0.07f, 0.05f, 0.04f, a, false);
        }
        Vector3f[] over = new Vector3f[n];
        for (int i = 0; i < n; i++) over[i] = new Vector3f(p[i]).add(0, 0.006f, 0);
        Glow.groundBand(c.order(2), ps, over, scaled(w, 1.5f), 0.7f, 0.03f, 0.028f, 0.03f, dark, false);
        Glow.groundBand(c.order(3), ps, over, scaled(w, 3.2f), 0.2f, PALE[0], PALE[1], PALE[2], scaled(glow, 0.5f), true);
        Glow.groundBand(c.order(3), ps, over, scaled(w, 0.8f), 0.5f, 1f, 1f, 1f, hot, true);
    }

    private static void halo(SubmitNodeCollector c, PoseStack ps, Quaternionf camRot, Vector3f at, float radius, float[] col, float a) {
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        Glow.halo(c, ps, camRot, radius, col[0], col[1], col[2], a);
        ps.popPose();
    }

    private static Vector3f local(Vec3 p, Vec3 cam) {
        return new Vector3f((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
    }

    private static float[] scaled(float[] v, float k) {
        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i] * k;
        return out;
    }
}
