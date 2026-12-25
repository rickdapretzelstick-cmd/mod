package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Miwa's big moments, drawn every frame (not stepped by the tick): the force of a blocked hit streaking into the ring as
 * a stored cut, the Perfect Draw's line across the world and the flurry behind it, and the slash that carries another
 * ultimate back to its sender; and the sparks thrown off her steel in burst after burst. Everything is a solid shape in
 * its own colour with a white-hot edge, then a glow, so it reads against a bright sky as well as in the dark (no black
 * shapes, no lightning); gold only once her cuts would break a guard. Client-side only.
 */
public final class MiwaSpectacle {
    private static final float[] WHITE = {1f, 1f, 1f}, PALE = {0.5f, 0.74f, 1f}, GOLD = {1f, 0.78f, 0.28f};
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int MAX = 220;
    /** Ticks a blocked hit's force takes to reach its place in the ring. */
    public static final int FLIGHT = 5;

    /** Where this frame is being drawn from. */
    private record Frame(OrderedSubmitNodeCollector dark, OrderedSubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        /** The solid colour goes down first and the light over it (within one order the game draws a whole kind at a time). */
        Frame(SubmitNodeCollector all, PoseStack ps, Vec3 cam, float partial) {
            this(all.order(1), all.order(2), ps, cam, partial);
        }

        Vector3f local(Vec3 p) {
            return new Vector3f((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
        }
    }

    private interface Draw {
        /** {@code t} 0..1 through its life, {@code age} in ticks. */
        void draw(Frame f, float t, float age);
    }

    private record Piece(float start, float life, Draw draw) {}

    /** A returned ultimate in flight. */
    private static final class Flight {
        Vec3 was, now, dir;
        long first, last;
        int cuts;
        final List<Vec3> path = new ArrayList<>();
    }

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final Map<Integer, Flight> FLIGHTS = new HashMap<>();

    private MiwaSpectacle() {}

    public static void clear() {
        PIECES.clear();
        FLIGHTS.clear();
    }

    private static void add(float start, float life, Draw d) {
        if (PIECES.size() >= MAX) PIECES.removeFirst();
        PIECES.add(new Piece(start, life, d));
    }

    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, long now, float partial) {
        float time = now + partial;
        Frame f = new Frame(c, ps, cam, partial);
        for (Iterator<Piece> it = PIECES.iterator(); it.hasNext(); ) {
            Piece p = it.next();
            float age = time - p.start;
            if (age >= p.life || age < -40) it.remove();
            else if (age >= 0) p.draw.draw(f, age / p.life, age);
        }
        FLIGHTS.values().removeIf(s -> now - s.last > 3 || now < s.first);
        for (Flight s : FLIGHTS.values()) flight(f, s, now, partial);
    }

    // ---- Stored cuts --------------------------------------------------------------------------------------------

    /** The force of a hit she turned aside, off her blade at {@code from} and round into place {@code slot} in the ring. */
    public static void store(int id, Vec3 from, int slot, boolean gold, long now) {
        float[] col = gold ? GOLD : PALE;
        add(now, FLIGHT + 3, (f, t, age) -> {
            Vec3 to = BattoCircleRenderer.slot(id, slot, now + age, f.partial);
            if (to == null) return;
            to = to.add(0, 0.7, 0);
            Vec3 mid = from.lerp(to, 0.45).add(0, 2.1, 0).add(to.subtract(from).cross(UP).scale(0.35));
            float head = Mth.clamp(age / FLIGHT, 0, 1), tail = Mth.clamp((age - 2.6f) / FLIGHT, 0, 1);
            head = head * head * (3 - 2 * head);
            int n = 12;
            Vec3[] pts = new Vec3[n];
            for (int i = 0; i < n; i++) {
                double u = Mth.lerp(i / (n - 1f), tail, head);
                pts[i] = from.scale((1 - u) * (1 - u)).add(mid.scale(2 * u * (1 - u))).add(to.scale(u * u));
            }
            if (head - tail > 0.02f) stroke(f, pts, 0.17f, col, 1f, true, 0);
        });
    }

    /** One stored cut standing in the ring at {@code at} (feet of it): a sword of light, white-hot along its middle. */
    static void sword(SubmitNodeCollector c, PoseStack ps, Vec3 at, Vec3 cam, float grown, float fresh, boolean gold, float phase) {
        if (grown <= 0.01f) return;
        Frame f = new Frame(c, ps, cam, 0);
        float[] col = gold ? GOLD : PALE;
        double hover = 0.12 + 0.07 * Math.sin(phase * 0.16), h = (1.35 + 0.9 * fresh) * grown;
        Vec3 out = new Vec3(Math.cos(phase), 0, Math.sin(phase)).scale(0.05);
        int n = 6;
        Vec3[] pts = new Vec3[n];
        for (int i = 0; i < n; i++) {
            double u = i / (n - 1.0);
            pts[i] = at.add(out.scale(u * u * 3)).add(0, hover + h * u, 0);
        }
        Vector3f[] v = locals(f, pts);
        float[] w = {0.03f, 0.075f, 0.075f, 0.065f, 0.05f, 0f}, dark = new float[n], glow = new float[n], a = new float[n], ga = new float[n], ink = new float[n];
        for (int i = 0; i < n; i++) {
            dark[i] = w[i] * 1.6f;
            glow[i] = w[i] * (4.5f + 4 * fresh);
            a[i] = 1f;
            ink[i] = 0.85f;
            ga[i] = 0.4f + 0.5f * fresh;
        }
        Glow.inkBand(f.dark, ps, v, dark, 0.6f, col[0], col[1], col[2], ink);
        Glow.ribbon(f.c, ps, v, glow, ga, col[0], col[1], col[2]);
        Glow.ribbon(f.c, ps, v, w, a, 1f, 1f, 1f);
    }

    /** The stored cuts leaving the ring for her sword: each lifts, tips over and pours in along its own curve. */
    static void gather(int id, List<Vec3> from, boolean gold, long now, float ticks) {
        float[] col = gold ? GOLD : PALE;
        for (int i = 0; i < from.size(); i++) {
            Vec3 a = from.get(i).add(0, 0.8, 0);
            float wait = ticks * 0.35f * i / Math.max(1, from.size());
            add(now + wait, ticks - wait + 1.5f, (f, t, age) -> {
                Minecraft mc = Minecraft.getInstance();
                Entity e = mc.level == null ? null : mc.level.getEntity(id);
                if (e == null) return;
                Vec3 to = e.getPosition(f.partial).add(0, 0.95, 0);
                Vec3 mid = a.lerp(to, 0.4).add(0, 1.5, 0).add(a.subtract(to).cross(UP).scale(0.5));
                float head = t * t, tail = Math.max(0, t * t * 1.3f - 0.34f);
                Vec3[] pts = new Vec3[9];
                for (int k = 0; k < pts.length; k++) {
                    double u = Mth.lerp(k / 8f, Math.min(tail, head), head);
                    pts[k] = a.scale((1 - u) * (1 - u)).add(mid.scale(2 * u * (1 - u))).add(to.scale(u * u));
                }
                stroke(f, pts, 0.12f, col, 1, true, 0);
            });
        }
    }

    // ---- Slashes ------------------------------------------------------------------------------------------------

    /**
     * A draw-cut through the air round {@code at}: a crescent with a white-hot edge, {@code reach} out, wiped across in
     * a tick and left thinning behind the blade. {@code tilt} leans it (radians).
     */
    public static void drawCut(Vec3 at, Vec3 facing, float reach, double tilt, boolean gold, long now, float life) {
        Vec3 fwd = flat(facing), side = fwd.cross(UP).normalize();
        Vec3 lean = side.scale(Math.cos(tilt)).add(UP.scale(Math.sin(tilt)));
        float[] col = gold ? GOLD : PALE;
        add(now, life, (f, t, age) -> {
            float head = Mth.clamp(age / 1.2f, 0, 1), fade = 1 - Mth.clamp((age - 1.5f) / (life - 1.5f), 0, 1);
            float tail = Mth.clamp((age - 1.5f) / life, 0, 1);
            int n = 22;
            Vec3[] edge = new Vec3[n], in = new Vec3[n];
            float[] th = new float[n];
            for (int i = 0; i < n; i++) {
                float u = i / (n - 1f), s = Mth.lerp(u, tail, head);
                double a = Mth.lerp(s, -1.95, 1.95);
                th[i] = Mth.sin(Mth.PI * Mth.clamp(u, 0, 1)) * fade;
                Vec3 ray = fwd.scale(Math.cos(a)).add(lean.scale(Math.sin(a)));
                double r = reach * (1 + 0.1 * t);
                edge[i] = at.add(ray.scale(r));
                in[i] = at.add(ray.scale(r * (1 - 0.3 * th[i])));
            }
            slab(f, edge, in, th, 0.07f, reach * 0.09f, col, fade);
        });
    }

    /**
     * The Perfect Draw through someone: one white line right across the scene, held dead still; at
     * {@code splits} ticks the world slips along it, the two halves parting, and it closes.
     */
    public static void worldCut(Vec3 at, Vec3 along, float half, float splits, boolean gold, long now) {
        Vec3 d = along.normalize();
        Vec3 up = d.cross(new Vec3(-d.z, 0, d.x)).normalize();
        float[] col = gold ? GOLD : PALE;
        add(now, splits + 13, (f, t, age) -> {
            float open = Mth.clamp((age - splits) / 5f, 0, 1), fade = 1 - Mth.clamp((age - splits - 3) / 10f, 0, 1);
            open = 1 - (1 - open) * (1 - open);
            float out = Mth.clamp(0.35f + age * 0.65f, 0, 1);
            float hw = half * out * (1 + 0.25f * open);
            if (open <= 0) {
                stroke(f, line(at, d, hw, 0), 0.15f, col, 1, true, 2);
                return;
            }
            // The gap itself: white, widest where it went through them.
            float gap = 0.26f * open;
            Vector3f[] mid = locals(f, line(at, d, hw, 0));
            float[] w = new float[mid.length], a = new float[mid.length];
            for (int i = 0; i < w.length; i++) {
                w[i] = gap * 1.25f * Mth.sin(Mth.PI * i / (w.length - 1f)) * fade;
                a[i] = fade;
            }
            Glow.inkBand(f.dark, f.ps, mid, w, 0.7f, 1f, 1f, 1f, a);
            for (int s = -1; s <= 1; s += 2) {
                Vec3[] p = line(at.add(up.scale(0)), d, hw, 0);
                for (int i = 0; i < p.length; i++) p[i] = p[i].add(up.scale(s * gap * Math.sin(Math.PI * i / (p.length - 1.0)))).add(d.scale(s * 0.5 * open));
                stroke(f, p, 0.085f * fade, col, fade, false, 2);
            }
        });
    }

    /** {@code n} cuts landing on someone one after another, from every side, each gone almost before the next. */
    public static void flurry(Vec3 at, int n, float size, boolean gold, long start, float gap) {
        Random r = new Random(start * 31 + n);
        float[] col = gold ? GOLD : PALE;
        double turn = r.nextDouble() * Math.PI;
        for (int i = 0; i < n; i++) {
            // Turned most of a right angle each time, so they cross instead of bunching up.
            double yaw = turn + i * 1.9 + r.nextDouble() * 0.5, pitch = (r.nextDouble() - 0.5) * 1.7;
            Vec3 d = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
            Vec3 c = at.add((r.nextDouble() - 0.5) * 0.7, (r.nextDouble() - 0.5) * 0.9, (r.nextDouble() - 0.5) * 0.7);
            Vec3 bow = d.cross(UP).normalize().scale(size * 0.16);
            float half = size * (0.8f + r.nextFloat() * 0.5f);
            add(start + i * gap, 5.5f, (f, t, age) -> {
                float head = Mth.clamp(age / 0.8f, 0, 1), fade = 1 - t * t;
                Vec3[] p = new Vec3[11];
                for (int k = 0; k < p.length; k++) {
                    double u = Mth.lerp(k / 10f, -1f, -1 + 2 * head);
                    p[k] = c.add(d.scale(u * half)).add(bow.scale(1 - u * u));
                }
                stroke(f, p, 0.12f * fade, col, fade, true, 2);
            });
        }
    }

    /**
     * Steel stopping something at {@code at}: a white flare, and {@code bursts} showers of sparks off it one after another,
     * every other tick, each a little thinner than the last. {@code dir} is where they are thrown (null: everywhere).
     */
    public static void grind(Vec3 at, @Nullable Vec3 dir, int sparks, double speed, int bursts, long now) {
        add(now, 5, (f, t, age) -> {
            Random r = new Random(now * 7919 + sparks);
            Vector3f c = f.local(at);
            float out = 1 - (1 - t) * (1 - t), size = (float) speed * 2.2f;
            for (int i = 0; i < 6; i++) {
                Vector3f d = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian()).normalize().mul(size * (0.5f + r.nextFloat() * 0.6f));
                Vector3f[] p = {new Vector3f(d).mul(out * 0.35f).add(c), new Vector3f(d).mul(out * 0.7f).add(c), new Vector3f(d).mul(out).add(c)};
                float w = 0.06f * size * (1 - t);
                Glow.ribbon(f.c, f.ps, p, new float[] {w, w * 0.7f, 0}, new float[] {1 - t, 1 - t, 1 - t}, 1f, 0.95f, 0.85f);
            }
        });
        for (int b = 0; b < bursts; b++) shower(at, dir, Math.max(4, Math.round(sparks * (1 - 0.6f * b / Math.max(1, bursts)))), speed * (1 - 0.08 * b), 0.55, now + b * 2L);
    }

    /**
     * One burst of {@code n} sparks: they fly at up to {@code speed} blocks a tick round {@code dir} ({@code spread} 0 a
     * jet, 1 and up a fan), drag, fall, skip once off the ground under them, and cool from white through gold to a dull
     * orange.
     */
    public static void shower(Vec3 at, @Nullable Vec3 dir, int n, double speed, double spread, long now) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        int count = dev.rick.jjk.client.fx.ClientFx.q(n);
        if (count <= 0) return;
        var below = mc.level.clip(new net.minecraft.world.level.ClipContext(at, at.add(0, -6, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        double floor = below.getLocation().y + 0.03;
        Random r = new Random();
        Vec3 d = dir == null || dir.lengthSqr() < 1e-6 ? null : dir.normalize();
        double[][] v = new double[count][];
        float[] life = new float[count], wide = new float[count], late = new float[count];
        float longest = 0;
        for (int i = 0; i < count; i++) {
            Vec3 g = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            Vec3 k = (d == null ? g.add(0, 0.35, 0) : d.add(g.scale(spread))).normalize().scale(speed * (0.35 + 0.65 * r.nextDouble()));
            v[i] = new double[] {k.x, k.y, k.z};
            life[i] = 6 + r.nextFloat() * 9;
            wide[i] = 0.018f + r.nextFloat() * 0.022f;
            late[i] = r.nextFloat() * 1.6f;
            longest = Math.max(longest, life[i] + late[i]);
        }
        add(now, longest, (f, t, age) -> {
            Vector3f[] a = new Vector3f[count], b = new Vector3f[count];
            float[] w = new float[count];
            float[][] col = new float[count][];
            for (int i = 0; i < count; i++) {
                float mine = age - late[i], u = mine / life[i];
                b[i] = f.local(spark(at, v[i], Math.max(0, mine), floor));
                a[i] = f.local(spark(at, v[i], Math.max(0, mine - 0.9f), floor));
                // (Never more than a sliver on screen, however close to the eye it flies.)
                w[i] = u <= 0 || u >= 1 ? 0 : Math.min(wide[i], b[i].length() * 0.004f) * (1 - 0.6f * u);
                // White hot, then gold, then orange going out.
                float x = Mth.clamp(u * 1.6f, 0, 1);
                col[i] = new float[] {1f, Mth.lerp(x, 0.97f, 0.5f), Mth.lerp(x, 0.82f, 0.12f), u > 0.7f ? (1 - u) / 0.3f : 1f};
            }
            Glow.streaks(f.dark, f.ps, a, b, w, col, true);
            Glow.streaks(f.c, f.ps, a, b, scaled(w, 3.2f), col, false);
        });
    }

    /** Where a spark thrown from {@code at} is after {@code t} ticks: drag, gravity, and one skip off the floor. */
    private static Vec3 spark(Vec3 at, double[] v, float t, double floor) {
        double drag = (1 - Math.pow(0.86, t)) / 0.151;
        double y = at.y + v[1] * drag - 0.022 * t * t;
        if (y < floor) y = floor + Math.min(0.35, (floor - y) * 0.3) * Math.max(0, 1 - (floor - y) * 0.8);
        return new Vec3(at.x + v[0] * drag, y, at.z + v[2] * drag);
    }

    /** Something small batted straight back from {@code a} to {@code b}: a streak with a white core. */
    public static void streak(Vec3 a, Vec3 b, float width, long now, float life) {
        add(now, life, (f, t, age) -> {
            float head = Mth.clamp((age + 0.6f) / 1.6f, 0, 1), fade = 1 - t * t;
            Vec3[] p = new Vec3[9];
            for (int i = 0; i < p.length; i++) p[i] = a.lerp(b, head * i / 8.0);
            stroke(f, p, width * fade, PALE, fade, true, 2);
        });
    }

    /** The ground scored along {@code a} to {@code b}: a thin red-hot line, cooling. */
    public static void gash(Vec3 a, Vec3 b, float width, boolean gold, long now, float life) {
        long seed = Double.doubleToLongBits(a.x * 31 + a.z);
        float[] col = gold ? GOLD : PALE;
        add(now, life, (f, t, age) -> {
            Random r = new Random(seed);
            Vec3 side = b.subtract(a).cross(UP).normalize();
            Vector3f[] p = new Vector3f[7];
            float[] w = new float[7], wl = new float[7], la = new float[7];
            float hot = (1 - t) * (1 - t);
            for (int i = 0; i < 7; i++) {
                double off = i == 0 || i == 6 ? 0 : (r.nextDouble() - 0.5) * width * 1.6;
                p[i] = f.local(a.lerp(b, i / 6.0).add(side.scale(off)));
                float point = Mth.sin(Mth.PI * (0.06f + 0.88f * i / 6f));
                w[i] = width * 0.75f * (0.6f + r.nextFloat() * 0.7f) * point;
                wl[i] = w[i] * 0.6f;
                la[i] = hot;
            }
            if (hot > 0.01f) {
                Glow.ribbon(f.c, f.ps, p, scaled(w, 2.6f), la, col[0], col[1], col[2]);
                Glow.ribbon(f.c, f.ps, p, wl, la, 1f, 1f, 1f);
            }
        });
    }

    // ---- The return ---------------------------------------------------------------------------------------------

    /** The server's word on where a returned ultimate is this tick. Its first call answers true. */
    public static boolean returning(int id, Vec3 at, Vec3 dir, int cuts, long now) {
        Flight s = FLIGHTS.get(id);
        boolean first = s == null || now - s.last > 3;
        if (first) {
            s = new Flight();
            s.was = at.subtract(dir.scale(2.2));
            s.first = now;
            s.cuts = cuts;
            FLIGHTS.put(id, s);
        } else {
            s.was = s.now;
        }
        s.now = at;
        s.dir = dir;
        s.last = now;
        s.path.add(at);
        return first;
    }

    /** If a returned ultimate has just reached {@code at}: it is over, and how many cuts it carried; -1 if none did. */
    public static int arrived(Vec3 at) {
        for (Iterator<Flight> it = FLIGHTS.values().iterator(); it.hasNext(); ) {
            Flight s = it.next();
            if (s.now.distanceTo(at) > 5) continue;
            it.remove();
            return s.cuts;
        }
        return -1;
    }

    private static void flight(Frame f, Flight s, long now, float partial) {
        float time = now + partial, u = Mth.clamp(time - s.last, 0, 1), age = time - s.first;
        Vec3 at = s.was.lerp(s.now, u), d = s.dir;
        float grow = 0.55f + 0.45f * Mth.clamp(age / 3f, 0, 1), gone = 1 - Mth.clamp((time - s.last - 1) / 2f, 0, 1);
        Vec3 side = d.cross(UP).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.cross(UP).normalize();
        Vec3 up = side.cross(d).normalize();
        // Leaning, so it reads as a crescent from behind her as well as from the side.
        Vec3 span = up.scale(Math.cos(0.5)).add(side.scale(Math.sin(0.5)));
        float size = 7.5f * grow;
        for (int g = 3; g >= 0; g--) {
            float a = gone * (g == 0 ? 1f : 0.42f - 0.1f * g);
            crescent(f, at.subtract(d.scale(g * 1.15)), d, span, size * (1 - g * 0.1f), g == 0, a);
        }
        // The cuts it carries, wound round it like a drill.
        int n = Math.min(12, s.cuts);
        for (int i = 0; i < n; i++) {
            double base = Mth.TWO_PI * i / n + age * 0.9;
            Vec3[] p = new Vec3[8];
            for (int k = 0; k < p.length; k++) {
                double b = base - k * 0.17, rad = 1.7 * grow + 0.05 * k;
                p[k] = at.subtract(d.scale(0.3 + k * 0.5)).add(side.scale(Math.cos(b) * rad)).add(up.scale(Math.sin(b) * rad));
            }
            stroke(f, p, 0.09f, i % 2 == 0 ? GOLD : PALE, gone, true, 1);
        }
    }

    private static void crescent(Frame f, Vec3 at, Vec3 d, Vec3 span, float size, boolean solid, float alpha) {
        int n = 23;
        Vec3[] edge = new Vec3[n], in = new Vec3[n];
        float[] th = new float[n];
        for (int i = 0; i < n; i++) {
            double s = i / (n - 1.0) * 2 - 1;
            th[i] = (float) Math.pow(1 - s * s, 0.8);
            edge[i] = at.add(span.scale(s * size * 0.5)).subtract(d.scale(0.34 * size * s * s));
            in[i] = edge[i].subtract(d.scale(0.2 * size * th[i]));
        }
        if (solid) slab(f, edge, in, th, 0.14f, 0.55f, GOLD, alpha);
        else {
            float[] a = new float[n];
            for (int i = 0; i < n; i++) a[i] = th[i] * alpha;
            Glow.sweep(f.c, f.ps, locals(f, in), locals(f, edge), a, 0f, PALE[0], PALE[1], PALE[2]);
            Glow.ribbon(f.c, f.ps, locals(f, edge), scaled(th, 0.1f), a, 1f, 1f, 1f);
        }
    }

    // ---- Shapes -------------------------------------------------------------------------------------------------

    /**
     * A blade of light between its cutting edge and its back: a body in its colour, light swept into it from the edge, a coloured
     * glow and a hard white line along the edge itself. {@code th} is its thickness along its length, 0..1.
     */
    private static void slab(Frame f, Vec3[] edge, Vec3[] in, float[] th, float line, float glow, float[] col, float alpha) {
        int n = edge.length;
        Vector3f[] e = locals(f, edge), b = locals(f, in), mid = new Vector3f[n];
        float[] ink = new float[n], a = new float[n], ga = new float[n], w = new float[n];
        for (int i = 0; i < n; i++) {
            mid[i] = new Vector3f(e[i]).lerp(b[i], 0.5f);
            w[i] = Math.max(line * 1.5f * th[i], e[i].distance(b[i]) * 0.55f);
            ink[i] = 0.55f * alpha;
            a[i] = alpha * Math.min(1, th[i] * 3);
            ga[i] = a[i] * 0.55f;
        }
        Glow.inkBand(f.dark, f.ps, mid, w, 0.6f, col[0], col[1], col[2], ink);
        Glow.sweep(f.c, f.ps, b, e, a, 0f, col[0], col[1], col[2]);
        Glow.ribbon(f.c, f.ps, e, scaled(th, glow), ga, col[0], col[1], col[2]);
        Glow.ribbon(f.c, f.ps, e, scaled(th, line), a, 1f, 1f, 1f);
        Glow.ribbon(f.c, f.ps, e, scaled(th, line * 0.5f), a, 1f, 1f, 1f);
    }

    /** A single stroke of light: {@code taper} 0 thick at its head, 1 thick at its root, 2 thick in the middle. */
    private static void stroke(Frame f, Vec3[] pts, float width, float[] col, float alpha, boolean dark, int taper) {
        if (alpha <= 0.01f || width <= 0.002f) return;
        int n = pts.length;
        Vector3f[] v = locals(f, pts);
        float[] th = new float[n], a = new float[n], ga = new float[n], ia = new float[n];
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f);
            th[i] = taper == 0 ? (float) Math.pow(u, 0.8) : taper == 1 ? 1 - u : (float) Math.sqrt(Math.max(0, Mth.sin(Mth.PI * u)));
            a[i] = alpha;
            ga[i] = alpha * 0.5f;
            ia[i] = alpha * 0.7f;
        }
        if (dark) Glow.inkBand(f.dark, f.ps, v, scaled(th, width * 1.7f), 0.6f, col[0], col[1], col[2], ia);
        Glow.ribbon(f.c, f.ps, v, scaled(th, width * 4f), ga, col[0], col[1], col[2]);
        Glow.ribbon(f.c, f.ps, v, scaled(th, width), a, 1f, 1f, 1f);
        Glow.ribbon(f.c, f.ps, v, scaled(th, width * 0.5f), a, 1f, 1f, 1f);
    }

    private static Vec3[] line(Vec3 at, Vec3 d, float half, float lift) {
        Vec3[] p = new Vec3[17];
        for (int i = 0; i < p.length; i++) p[i] = at.add(d.scale((i / 8.0 - 1) * half)).add(0, lift, 0);
        return p;
    }

    private static Vector3f[] locals(Frame f, Vec3[] p) {
        Vector3f[] out = new Vector3f[p.length];
        for (int i = 0; i < p.length; i++) out[i] = f.local(p[i]);
        return out;
    }

    private static float[] scaled(float[] v, float k) {
        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i] * k;
        return out;
    }

    private static Vec3 flat(@Nullable Vec3 v) {
        Vec3 h = v == null ? Vec3.ZERO : v.multiply(1, 0, 1);
        return h.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : h.normalize();
    }
}
