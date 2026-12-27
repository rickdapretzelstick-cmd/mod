package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.sanctum.SanctumClient;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The slash a katana cuts through the air (New Shadow Style), traced off the real cutting edge.
 *
 * <p>Most of her cuts are baked with their clip and drawn as one crescent (SlashArc). The parry and Piercing Advance are
 * followed as they happen instead: every frame, points along the drawn blade's curved edge (client/render/YutaGear.miwaEdge,
 * through the same hand transform the sword is drawn with, client/anim/HandPos) are recorded, and while the clip is inside
 * its cutting window ({@link #cutWindow}) the same crescent, or a lance of light for a thrust, is drawn along their path.
 */
public final class BladeTrail {
    private static final int STATIONS = 7;

    /**
     * One sample of the blade: when, the edge points (habaki to point, world), and whether a cut was in
     * progress (only cuts leave a trail).
     */
    private record Sample(float time, Vec3[] edge, boolean cutting) {
        Vec3 tip() {
            return edge[STATIONS - 1];
        }
    }

    private static final Map<Integer, ArrayDeque<Sample>> TRAILS = new HashMap<>();
    /** How long the blade's positions are kept, and a baked slash counts as where the blade is (ticks). */
    private static final float LIFE = 4f;
    /** The edge station the trail's band starts from (it spans from here out to the point). */
    private static final int BAND_FROM = 3;
    private static final float GRIP_Y = 2f, GRIP_Z = -0.2f;
    /** What a cut is made of behind its white edge. */
    private static final float[] STEEL = {0.5f, 0.76f, 1f};
    /** Subdivisions between two samples when the path is rebuilt. */
    private static final int SUB = 4;

    private BladeTrail() {}

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, long now, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = now + partial;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > 64 * 64) continue;
            if (!SanctumClient.sword(le) || !Combat.has(le, CombatStatus.KATANA) && !SanctumClient.cast(le.getId())) {
                TRAILS.remove(e.getId());
                continue;
            }
            Matrix4f hand = HandPos.handWorld(le, partial, true);
            if (hand == null) continue;
            Vec3[] edge = new Vec3[STATIONS];
            for (int i = 0; i < STATIONS; i++) {
                Vector3f v = YutaGear.miwaEdge(0.08f + 0.92f * i / (STATIONS - 1)).add(0, GRIP_Y, GRIP_Z);
                edge[i] = vec(hand.transformPosition(v));
            }
            ArrayDeque<Sample> q = TRAILS.computeIfAbsent(e.getId(), k -> new ArrayDeque<>());
            Sample last = q.peekLast();
            // Frames drawn at the same moment (a paused game, a second pass) add nothing.
            if (last == null || time - last.time > 1e-3f) {
                Sample s = new Sample(time, edge, cutting(le.getId()));
                follow(le.getId(), last, s);
                q.addLast(s);
            }
            while (!q.isEmpty() && time - q.peekFirst().time > LIFE) q.removeFirst();
        }
        TRAILS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        drawLive(c, ps, cam, time);
        emitSlashes(mc, time, partial);
        drawSlashes(c, ps, cam, time);
    }

    // ---- Baked slashes (Miwa's and Yuta's cuts) --------------------------------------------------------------------------------

    /** A slash drawn whole: the inner-edge and point paths of the cut (world), and when it appeared (ticks). */
    private record Slash(int id, Vec3[] base, Vec3[] tip, float start, float[] col) {}

    /** How long a cut hangs in the air, running out and tearing apart (ticks). */
    private static final float SLASH_LIFE = 6.5f;
    private static float slashTime;

    private static final List<Slash> SLASHES = new ArrayList<>();
    /** The clip instances whose slashes have been drawn, and which of them (a bit each). */
    private static final java.util.Map<dev.rick.jjk.client.anim.AnimPlayer.Instance, Integer> EMITTED = new java.util.WeakHashMap<>();
    /** Yuta's cuts: pink. */
    public static final float[] ROSE = {1f, 0.45f, 0.82f};

    /** Whether the move this entity is playing draws its own slashes (then no effect should lay another over them). */
    public static boolean baked(int id) {
        dev.rick.jjk.client.anim.AnimPlayer p = dev.rick.jjk.client.anim.ClientAnimations.player(id);
        if (p == null) return false;
        for (dev.rick.jjk.client.anim.AnimPlayer.Instance i : p.ordered()) if (!i.stopping && !i.clip.cuts.isEmpty()) return true;
        return false;
    }

    /** Whether her clip has the sword back in its scabbard right now (hand on the hilt, or sliding along it). */
    public static boolean sheathedPose(int id) {
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = topOf(id);
        return top != null && within(top.clip.sheathedSpans, Math.min(top.time, top.clip.duration));
    }

    /** Whether only the handle shows in her hand (the blade is passing the scabbard's mouth). */
    public static boolean bladeBare(int id) {
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = topOf(id);
        return top != null && within(top.clip.bareSpans, Math.min(top.time, top.clip.duration));
    }

    /** How far her sheathed sword is slid out of the scabbard, 0..1 (only means something in {@link #sheathedPose}). */
    public static float slide(int id) {
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = topOf(id);
        if (top == null || top.clip.slideT == null) return 0;
        float[] t = top.clip.slideT, f = top.clip.slideF;
        if (top.time <= t[0]) return f[0];
        for (int k = 1; k < t.length; k++) {
            if (top.time <= t[k]) return f[k - 1] + (f[k] - f[k - 1]) * (top.time - t[k - 1]) / Math.max(1e-3f, t[k] - t[k - 1]);
        }
        return f[f.length - 1];
    }

    @Nullable
    private static dev.rick.jjk.client.anim.AnimPlayer.Instance topOf(int id) {
        dev.rick.jjk.client.anim.AnimPlayer p = dev.rick.jjk.client.anim.ClientAnimations.player(id);
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = p == null ? null : p.top();
        return top == null || top.stopping ? null : top;
    }

    private static boolean within(float @Nullable [] spans, float time) {
        if (spans == null) return false;
        for (int k = 0; k + 1 < spans.length; k += 2) if (time >= spans[k] && time <= spans[k + 1]) return true;
        return false;
    }

    /** Her sword shut in its sheath: whether she has it in her fist (swinging it, or up in her guard) rather than at her hip. */
    public static boolean sheathInHand(int id) {
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = topOf(id);
        if (top == null || top.stopping || top.clip.name.startsWith("miwa_never") || top.clip.name.equals("miwa_unseal")) return false;
        return top.clip.name.startsWith("miwa_guard") || !top.clip.cuts.isEmpty() && !within(top.clip.sheathedSpans, Math.min(top.time, top.clip.duration));
    }

    /** Whether her drawn sword is mid-cut on this entity (too fast to see: not drawn, only its slash). */
    public static boolean bladeHidden(int id) {
        dev.rick.jjk.client.anim.AnimPlayer p = dev.rick.jjk.client.anim.ClientAnimations.player(id);
        if (p == null) return false;
        for (dev.rick.jjk.client.anim.AnimPlayer.Instance i : p.ordered()) {
            if (!i.stopping && i.clip.hideFrom >= 0 && i.time >= i.clip.hideFrom && i.time <= i.clip.hideTo) return true;
        }
        return false;
    }

    /**
     * Any of her clips with a baked slash that has reached its strike draws it, whole and at once, where her body is now
     * (the model-space arc the generator solved, through the renderer's own model-to-world transform).
     */
    private static void emitSlashes(Minecraft mc, float time, float partial) {
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || !SanctumClient.sword(le) && !Combat.has(le, CombatStatus.CURSED_PARTNERS)) continue;
            dev.rick.jjk.client.anim.AnimPlayer p = dev.rick.jjk.client.anim.ClientAnimations.player(le.getId());
            if (p == null || Combat.has(le, CombatStatus.SWORD_SEALED)) continue;
            for (dev.rick.jjk.client.anim.AnimPlayer.Instance i : p.ordered()) {
                for (int c = 0; c < i.clip.cuts.size(); c++) {
                    dev.rick.jjk.client.anim.Clip.Cut cut = i.clip.cuts.get(c);
                    float[] t = cut.t();
                    if (i.stopping || i.time < t[0] || i.time > t[t.length - 1] + 120) continue;
                    int done = EMITTED.getOrDefault(i, 0);
                    if ((done & 1 << c) != 0) continue;
                    EMITTED.put(i, done | 1 << c);
                    Matrix4f m = HandPos.modelToWorld(le, partial);
                    int n = t.length;
                    Vec3[] base = new Vec3[n], tip = new Vec3[n];
                    for (int k = 0; k < n; k++) {
                        float[] b = cut.base()[k], q = cut.tip()[k];
                        base[k] = vec(m.transformPosition(new Vector3f(b[0], b[1], b[2])));
                        tip[k] = vec(m.transformPosition(new Vector3f(q[0], q[1], q[2])));
                    }
                    SLASHES.add(new Slash(le.getId(), base, tip, time, i.clip.name.startsWith("yuta_") ? ROSE : STEEL));
                }
            }
        }
        slashTime = time;
        SLASHES.removeIf(sl -> time - sl.start > SLASH_LIFE);
    }

    private static void drawSlashes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float time) {
        if (SLASHES.isEmpty()) return;
        ps.pushPose();
        for (Slash sl : SLASHES) {
            int n = sl.base.length;
            Vector3f[] base = new Vector3f[n], tip = new Vector3f[n];
            for (int k = 0; k < n; k++) {
                base[k] = rel(sl.base[k], cam);
                tip[k] = rel(sl.tip[k], cam);
            }
            SlashArc.cut(c.order(1), c.order(2), ps, tip, base, time - sl.start, SLASH_LIFE, sl.col, 0.62f, sl.id * 7919L + (long) (sl.start * 16));
        }
        ps.popPose();
    }

    /**
     * Whether a cut is in progress on this entity: one of her attack clips is playing and inside its cutting window
     * (clip ms). Drawing, holding, walking with the sword out, the stance and the recovery back to guard leave no trail.
     */
    private static boolean cutting(int id) {
        dev.rick.jjk.client.anim.AnimPlayer p = dev.rick.jjk.client.anim.ClientAnimations.player(id);
        if (p == null) return false;
        for (dev.rick.jjk.client.anim.AnimPlayer.Instance i : p.ordered()) {
            if (i.stopping) continue;
            float[] w = cutWindow(i.clip.name);
            if (w != null && i.time >= w[0] && i.time <= w[1]) return true;
        }
        return false;
    }

    /** The span of each of her attack clips (ms) in which the blade is cutting, or null for a clip that never cuts. */
    @Nullable
    static float[] cutWindow(String clip) {
        return switch (clip) {
            // (Every other cut of hers has its slash baked in: see emitSlashes. These are followed live: the parry's block
            // and Piercing Advance's thrust, its lunge only; the coil before it doesn't cut.)
            case "miwa_parry" -> new float[] {30, 150};
            case "miwa_advance" -> new float[] {280, 380};
            default -> null;
        };
    }

    /**
     * Which way the blade nearest {@code pos} is cutting right now (its point's direction of travel), or null if no
     * katana is swinging near there: hit effects lay their cut lines along the blade's real path.
     */
    @Nullable
    public static Vec3 cutDirection(Vec3 pos, double within) {
        Vec3 best = null;
        double bd = within * within;
        for (ArrayDeque<Sample> q : TRAILS.values()) {
            if (q.size() < 2) continue;
            Sample a = null, b = q.peekLast();
            for (Iterator<Sample> it = q.descendingIterator(); it.hasNext(); ) {
                Sample s = it.next();
                if (s != b && b.tip().distanceTo(s.tip()) > 0.05) {
                    a = s;
                    break;
                }
            }
            if (a == null) continue;
            double d = b.tip().distanceToSqr(pos);
            if (d < bd) {
                bd = d;
                best = b.tip().subtract(a.tip()).normalize();
            }
        }
        return best;
    }

    /**
     * Where her blade would touch {@code thing}: the nearest point of the drawn sword, or, in a cut too fast to see, of the
     * arc its point is sweeping; and with it in its scabbard, as far toward it as she can reach. Null if she isn't there.
     */
    @Nullable
    public static Vec3 steel(int id, Vec3 thing) {
        Minecraft mc = Minecraft.getInstance();
        Entity her = mc.level == null ? null : mc.level.getEntity(id);
        if (her == null) return null;
        for (int k = SLASHES.size() - 1; k >= 0; k--) {
            Slash sl = SLASHES.get(k);
            if (sl.id == id && slashTime - sl.start <= LIFE) return nearest(sl.tip, thing);
        }
        ArrayDeque<Sample> q = TRAILS.get(id);
        Sample s = q == null || sheathedPose(id) || bladeHidden(id) ? null : q.peekLast();
        if (s != null) return nearest(s.edge, thing);
        Vec3 chest = her.position().add(0, her.getBbHeight() * 0.68, 0), to = thing.subtract(chest);
        return to.lengthSqr() < 1e-4 ? chest : chest.add(to.normalize().scale(Math.min(1.5, to.length() * 0.6)));
    }

    /** Her drawn blade's edge as it was last drawn, guard to point, or null when it isn't out to be seen. */
    @Nullable
    public static Vec3[] edge(int id) {
        ArrayDeque<Sample> q = TRAILS.get(id);
        return q == null || q.isEmpty() || sheathedPose(id) || bladeHidden(id) ? null : q.peekLast().edge;
    }

    private static Vec3 nearest(Vec3[] line, Vec3 thing) {
        Vec3 best = line[0];
        for (int i = 0; i + 1 < line.length; i++) {
            Vec3 a = line[i], ab = line[i + 1].subtract(a);
            Vec3 p = a.add(ab.scale(Mth.clamp(thing.subtract(a).dot(ab) / Math.max(1e-9, ab.lengthSqr()), 0, 1)));
            if (p.distanceToSqr(thing) < best.distanceToSqr(thing)) best = p;
        }
        return best;
    }

    // ---- Cuts followed as they happen (the parry, Piercing Advance) ----------------------------------------------

    /** A cut drawn along the blade as it goes: the paths of its two ends so far (world), and when the blade last moved on. */
    private static final class Live {
        final int id;
        final float start;
        final List<Vec3> base = new ArrayList<>(), tip = new ArrayList<>();
        float last;
        boolean open = true;

        Live(int id, float start) {
            this.id = id;
            this.start = start;
        }

        void add(Sample s) {
            // (A blade all but still adds no point: two in one place would kink the curve.)
            if (!tip.isEmpty() && tip.getLast().distanceTo(s.tip()) < 0.04) return;
            base.add(s.edge[BAND_FROM]);
            tip.add(s.tip());
            last = s.time;
        }
    }

    private static final List<Live> LIVE = new ArrayList<>();
    /** Half the width of a thrust's lance of light (blocks). */
    private static final double LANCE = 0.16;

    private static void follow(int id, @Nullable Sample before, Sample s) {
        Live live = null;
        for (Live l : LIVE) if (l.id == id && l.open) live = l;
        if (!s.cutting) {
            if (live != null) live.open = false;
            return;
        }
        if (live == null) {
            LIVE.add(live = new Live(id, s.time));
            // From where the blade was as the cut began.
            if (before != null && s.time - before.time < 1.5f && before.tip().distanceTo(s.tip()) < 2.6) live.add(before);
        }
        live.add(s);
    }

    private static void drawLive(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float time) {
        LIVE.removeIf(l -> time - l.last > SLASH_LIFE || time < l.start);
        ps.pushPose();
        for (Live l : LIVE) {
            int n = l.tip.size();
            if (n < 2) continue;
            Vec3 along = l.tip.getLast().subtract(l.tip.getFirst());
            if (along.length() < 0.4) continue;
            int rows = (n - 1) * SUB + 1;
            Vector3f[] tip = new Vector3f[rows], base = new Vector3f[rows];
            for (int r = 0; r < rows; r++) {
                int i = Math.min(n - 2, r / SUB), i0 = Math.max(0, i - 1), i3 = Math.min(n - 1, i + 2);
                float u = (r - i * SUB) / (float) SUB;
                tip[r] = rel(catmull(l.tip.get(i0), l.tip.get(i), l.tip.get(i + 1), l.tip.get(i3), u), cam);
                base[r] = rel(catmull(l.base.get(i0), l.base.get(i), l.base.get(i + 1), l.base.get(i3), u), cam);
            }
            // Whole while the blade is still going; then it runs out and tears like every other cut.
            float age = l.open ? 1.1f : Math.max(1.1f, time - l.last);
            long seed = l.id * 7919L + (long) (l.start * 16);
            Vec3 blade = l.tip.getLast().subtract(l.base.getLast()).normalize();
            if (Math.abs(blade.dot(along.normalize())) < 0.85) {
                SlashArc.cut(c.order(1), c.order(2), ps, tip, base, age, SLASH_LIFE, STEEL, 0.62f, seed);
                continue;
            }
            // A thrust: the point goes where the blade points, so there is no arc. A lance of light instead, both sides of its line.
            Vec3 side = along.cross(cam.subtract(l.tip.getLast()));
            side = side.lengthSqr() < 1e-6 ? new Vec3(0, LANCE, 0) : side.normalize().scale(LANCE);
            for (int k = -1; k <= 1; k += 2) {
                Vector3f off = vec3f(side.scale(k));
                Vector3f[] out = new Vector3f[rows];
                for (int r = 0; r < rows; r++) out[r] = new Vector3f(tip[r]).add(off);
                SlashArc.cut(c.order(1), c.order(2), ps, tip, out, age, SLASH_LIFE, STEEL, 1f, seed + k);
            }
        }
        ps.popPose();
    }

    private static Vector3f vec3f(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z);
    }

    private static Vec3 catmull(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
        double t2 = t * t, t3 = t2 * t;
        return p0.scale(-0.5 * t3 + t2 - 0.5 * t).add(p1.scale(1.5 * t3 - 2.5 * t2 + 1))
                .add(p2.scale(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(p3.scale(0.5 * t3 - 0.5 * t2));
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static Vec3 vec(Vector3f v) {
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vector3f rel(Vec3 p, Vec3 cam) {
        return new Vector3f((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
    }
}
