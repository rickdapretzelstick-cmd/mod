package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.HandPos;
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
 * <p>Every frame, seven points along the drawn blade's curved edge (client/render/YutaGear.miwaEdge, through the same
 * hand transform the sword is drawn with, client/anim/HandPos) are recorded. The surface they swept over the last couple of
 * ticks is rebuilt smoothly between frames (Catmull-Rom through the samples, so a cut is an arc, not a fan of flat
 * facets). Only a cut leaves a trail (one of her attack clips, inside its cutting window: {@link #cutWindow}). The slash is the band the outer half of the blade swept, clear toward the hilt and white at the edge, with
 * the edge's own line along it; it fades evenly to fully transparent 0.2 s behind the blade. It is lit only while the blade is moving fast and only
 * as much as the edge leads the motion: a real cut, edge first, flares; the flat of a blade being repositioned doesn't.
 * The steel itself glints along its edge while it cuts.
 */
public final class BladeTrail {
    private static final int STATIONS = 7;

    /**
     * One sample of the blade: when, the edge points (habaki to point, world), the edge's facing at the point, and
     * whether a cut was in progress (only cuts leave a trail).
     */
    private record Sample(float time, Vec3[] edge, Vec3 facing, boolean cutting) {
        Vec3 tip() {
            return edge[STATIONS - 1];
        }
    }

    private static final Map<Integer, ArrayDeque<Sample>> TRAILS = new HashMap<>();
    /** How long the slash lingers (ticks): 0.2 s, fading evenly to clear. */
    private static final float LIFE = 4f;
    /** Tip speed (blocks a tick) below which the blade leaves no trail, and at which it is full. */
    private static final float SLOW = 0.2f, FAST = 0.9f;
    /** The edge station the trail's band starts from (it spans from here out to the point). */
    private static final int BAND_FROM = 3;
    private static final float GRIP_Y = 2f, GRIP_Z = -0.2f;
    private static final float[] HOT = {1f, 1f, 1f};
    /** Subdivisions between two samples when the surface is rebuilt. */
    private static final int SUB = 4;

    private BladeTrail() {}

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, long now, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = now + partial;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > 64 * 64) continue;
            if (!Combat.has(le, CombatStatus.NEW_SHADOW) || !Combat.has(le, CombatStatus.KATANA)) {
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
            Vector3f f = hand.transformDirection(new Vector3f(0, 1, 0));
            ArrayDeque<Sample> q = TRAILS.computeIfAbsent(e.getId(), k -> new ArrayDeque<>());
            Sample last = q.peekLast();
            // Frames drawn at the same moment (a paused game, a second pass) add nothing.
            if (last == null || time - last.time > 1e-3f) q.addLast(new Sample(time, edge, new Vec3(f.x, f.y, f.z).normalize(), cutting(le.getId())));
            while (!q.isEmpty() && time - q.peekFirst().time > LIFE) q.removeFirst();
        }
        TRAILS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        for (ArrayDeque<Sample> q : TRAILS.values()) draw(c, ps, cam, q, time);
        emitSlashes(mc, time, partial);
        drawSlashes(c, ps, cam, time);
    }

    // ---- Baked slashes (her M1s) --------------------------------------------------------------------------------

    /** A slash drawn whole: the inner-edge and point paths of the cut (world), and when it appeared (ticks). */
    private record Slash(int id, Vec3[] base, Vec3[] tip, float start) {}

    private static final List<Slash> SLASHES = new ArrayList<>();
    /** The clip instances whose slash has already been drawn. */
    private static final java.util.Set<dev.rick.jjk.client.anim.AnimPlayer.Instance> EMITTED =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** Whether her clip has the sword back in its scabbard right now (hand on the hilt, or sliding along it). */
    public static boolean sheathedPose(int id) {
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = topOf(id);
        return top != null && within(top.clip.sheathedSpans, top.time);
    }

    /** Whether only the handle shows in her hand (the blade is passing the scabbard's mouth). */
    public static boolean bladeBare(int id) {
        dev.rick.jjk.client.anim.AnimPlayer.Instance top = topOf(id);
        return top != null && within(top.clip.bareSpans, top.time);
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
            if (!(e instanceof LivingEntity le) || !Combat.has(le, CombatStatus.NEW_SHADOW)) continue;
            dev.rick.jjk.client.anim.AnimPlayer p = dev.rick.jjk.client.anim.ClientAnimations.player(le.getId());
            if (p == null) continue;
            for (dev.rick.jjk.client.anim.AnimPlayer.Instance i : p.ordered()) {
                float[] t = i.clip.slashT;
                if (t == null || i.stopping || i.time < t[0] || i.time > t[t.length - 1] + 120 || !EMITTED.add(i)) continue;
                Matrix4f m = HandPos.modelToWorld(le, partial);
                int n = t.length;
                Vec3[] base = new Vec3[n], tip = new Vec3[n];
                for (int k = 0; k < n; k++) {
                    float[] b = i.clip.slashBase[k], q = i.clip.slashTip[k];
                    base[k] = vec(m.transformPosition(new Vector3f(b[0], b[1], b[2])));
                    tip[k] = vec(m.transformPosition(new Vector3f(q[0], q[1], q[2])));
                }
                SLASHES.add(new Slash(le.getId(), base, tip, time));
            }
        }
        SLASHES.removeIf(sl -> time - sl.start > LIFE);
    }

    private static void drawSlashes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float time) {
        if (SLASHES.isEmpty()) return;
        ps.pushPose();
        for (Slash sl : SLASHES) {
            float fade = clamp(1 - (time - sl.start) / LIFE);
            if (fade <= 0) continue;
            int n = sl.base.length;
            int rows = (n - 1) * SUB + 1;
            Vector3f[] base = new Vector3f[rows], tip = new Vector3f[rows];
            float[] a = new float[rows], w = new float[rows], ea = new float[rows];
            for (int r = 0; r < rows; r++) {
                int i = Math.min(n - 2, r / SUB);
                float u = r == rows - 1 ? 1 : (r - i * SUB) / (float) SUB;
                if (r == rows - 1) i = n - 2;
                int i0 = Math.max(0, i - 1), i3 = Math.min(n - 1, i + 2);
                base[r] = rel(catmull(sl.base[i0], sl.base[i], sl.base[i + 1], sl.base[i3], u), cam);
                tip[r] = rel(catmull(sl.tip[i0], sl.tip[i], sl.tip[i + 1], sl.tip[i3], u), cam);
                // Along the arc: thin at its start, full through the middle, tapering off at the far end.
                float v = r / (float) (rows - 1);
                float shape = (float) Math.pow(Math.sin(Math.PI * Math.min(1, v * 1.15)), 0.5) * (0.55f + 0.45f * v);
                a[r] = 0.85f * fade * shape;
                w[r] = 0.035f * (0.4f + 0.6f * shape);
                ea[r] = Math.min(1f, 1.2f * fade * shape);
            }
            Glow.sweep(c, ps, base, tip, a, 0.0f, HOT[0], HOT[1], HOT[2]);
            Glow.ribbon(c, ps, tip, w, ea, HOT[0], HOT[1], HOT[2]);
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
            // (Every cut of hers draws its baked slash instead: see emitSlashes. These have none: the parry's block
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
            if (sl.id == id) return nearest(sl.tip, thing);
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

    private static void draw(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ArrayDeque<Sample> q, float time) {
        if (q.size() < 2) return;
        List<Sample> list = new ArrayList<>(q);
        int n = list.size();
        // Light per recorded sample: fast, edge-first, and fading with age.
        float[] light = new float[n];
        boolean any = false;
        for (int i = 1; i < n; i++) {
            Sample s = list.get(i), p = list.get(i - 1);
            Vec3 move = s.tip().subtract(p.tip());
            double step = move.length();
            float speed = step > 2.6 ? 0 : (float) (step / Math.max(0.05, s.time - p.time));
            float k = clamp((speed - SLOW) / (FAST - SLOW));
            float lead = step > 1e-4 ? (float) Math.max(0, s.facing.dot(move.scale(1 / step))) : 0;
            light[i] = s.cutting ? k * (0.45f + 0.55f * lead) : 0;
            any |= light[i] > 0.01f;
        }
        if (!any) return;
        light[0] = light[1] * 0.6f;
        // Rebuild the surface between samples, smoothly.
        int rows = (n - 1) * SUB + 1;
        Vector3f[][] grid = new Vector3f[STATIONS][rows];
        float[] a = new float[rows];
        float[] age = new float[rows];
        for (int r = 0; r < rows; r++) {
            int i = Math.min(n - 2, r / SUB);
            float u = (r - i * SUB) / (float) SUB;
            if (r == rows - 1) {
                i = n - 2;
                u = 1;
            }
            Sample p0 = list.get(Math.max(0, i - 1)), p1 = list.get(i), p2 = list.get(i + 1), p3 = list.get(Math.min(n - 1, i + 2));
            for (int st = 0; st < STATIONS; st++) grid[st][r] = rel(catmull(p0.edge[st], p1.edge[st], p2.edge[st], p3.edge[st], u), cam);
            a[r] = light[i] + (light[i + 1] - light[i]) * u;
            age[r] = (time - (p1.time + (p2.time - p1.time) * u)) / LIFE;
        }
        ps.pushPose();
        // The slash: the band the outer half of the blade swept, clear toward the hilt and brightest at the edge, fading
        // evenly from where the blade is now to fully transparent 0.2 s behind it.
        float[] band = new float[rows];
        for (int r = 0; r < rows; r++) band[r] = a[r] * 0.75f * clamp(1 - age[r]);
        Glow.sweep(c, ps, grid[BAND_FROM], grid[STATIONS - 1], band, 0.0f, HOT[0], HOT[1], HOT[2]);
        // The edge's own line along the outside of it.
        float[] width = new float[rows], arc = new float[rows];
        for (int r = 0; r < rows; r++) {
            width[r] = 0.03f * (0.4f + 0.6f * clamp(1 - age[r]));
            arc[r] = Math.min(1f, a[r] * 1.3f) * clamp(1 - age[r]);
        }
        Glow.ribbon(c, ps, grid[STATIONS - 1], width, arc, HOT[0], HOT[1], HOT[2]);
        // The steel glinting along its edge while it cuts.
        float now = a[rows - 1];
        if (now > 0.15f) {
            Vector3f[] edge = new Vector3f[STATIONS];
            float[] ew = new float[STATIONS], ea = new float[STATIONS];
            for (int st = 0; st < STATIONS; st++) {
                edge[st] = grid[st][rows - 1];
                ew[st] = 0.025f + 0.02f * st / (STATIONS - 1f);
                ea[st] = now * (0.3f + 0.7f * st / (STATIONS - 1f));
            }
            Glow.ribbon(c, ps, edge, ew, ea, HOT[0], HOT[1], HOT[2]);
        }
        ps.popPose();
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
