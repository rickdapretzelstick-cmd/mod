package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Batto Circle on the ground round Miwa, drawn every frame from the synced {@link CombatStatus#BATTO} status (so every
 * client sees the same circle, and it follows her as she walks in the stance). A fine etched ring, not a dome: a hard
 * white line with a faint inner line and a soft glow along it. It is etched in from a smaller radius as she plants her
 * feet, brightens for a moment when someone crosses it (the timing for a true Perfect Draw), and fades when the stance
 * ends. Purely visual and client-side; at most a few draw calls per Miwa in range.
 */
public final class BattoCircleRenderer {
    private record State(long since, float radius) {}

    /** Absolute Batto Circle: the cuts stored, the ring's real radius (last and now: it shrinks inside a domain), its time. */
    private static final class Absolute {
        int cuts, max = 12;
        float was, radius, left = 1;
        long since, last, stored = -100;
        /** Its cuts are on their way: nothing is drawn while she spends them. */
        boolean gone;
        /** Its stored cuts have been drawn into her sword (the ring itself still shows where it hits). */
        boolean taken;
    }

    private static final Map<Integer, Absolute> ABSOLUTE = new HashMap<>();
    /** From this many cuts the release breaks a guard: the marks turn gold. */
    private static int breakAt() {
        return dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts;
    }

    private static final Map<Integer, State> UP = new HashMap<>();
    private static final Map<Integer, Long> CROSSED = new HashMap<>();
    private static final Map<Integer, long[]> ENDED = new HashMap<>();
    private static final double RANGE = 64;

    private BattoCircleRenderer() {}

    /** The stance came up on {@code entityId} (radius from the server's config). */
    public static void started(int entityId, float radius, long now) {
        UP.put(entityId, new State(now, radius > 0.5f ? radius : 3.6f));
        ENDED.remove(entityId);
    }

    /** Absolute Batto Circle set. */
    public static void absolute(int id, float radius, long now) {
        Absolute a = new Absolute();
        a.was = a.radius = radius;
        a.since = a.last = now;
        ABSOLUTE.put(id, a);
        ENDED.remove(id);
        UP.put(id, new State(now - 20, (float) dev.rick.jjk.config.JJKConfig.get().miwa.battoRadius));
    }

    /** A cut stored. */
    public static void stored(int id, int cuts, int max, long now) {
        Absolute a = ABSOLUTE.get(id);
        if (a == null) return;
        a.cuts = cuts;
        a.max = Math.max(1, max);
        a.stored = now;
        a.taken = false;
    }

    /** The server's word on it, every few ticks. */
    public static void state(int id, int cuts, float radius, float left, long now) {
        Absolute a = ABSOLUTE.get(id);
        if (a == null) {
            absolute(id, radius, now - 20);
            a = ABSOLUTE.get(id);
        }
        a.gone = false;
        a.taken = false;
        a.was = a.radius;
        a.radius = radius;
        a.cuts = cuts;
        a.left = left;
        a.last = now;
    }

    /** The cuts have been let go: the ring goes with them. */
    public static void letGo(int id) {
        Absolute a = ABSOLUTE.get(id);
        if (a != null) a.gone = true;
    }

    /** Her stored cuts have gone into her sword; how many there were (0 if already taken). */
    public static int takeCuts(int id) {
        Absolute a = ABSOLUTE.get(id);
        if (a == null || a.taken || a.gone || a.cuts <= 0) return 0;
        a.taken = true;
        return a.cuts;
    }

    /** Whether her ultimate's ring is up. */
    public static boolean absolute(int id) {
        return ABSOLUTE.containsKey(id);
    }

    public static void absoluteEnded(int id) {
        Absolute a = ABSOLUTE.remove(id);
        if (a != null && a.gone) QUIET.add(id);
    }

    /** Whose circle has already gone into her sword: the stance ending with it leaves no ring behind. */
    private static final java.util.Set<Integer> QUIET = new java.util.HashSet<>();

    /** Someone crossed into the circle. */
    public static void crossed(int entityId, long now) {
        CROSSED.put(entityId, now);
    }

    /** The stance ended (fades over a few ticks). */
    public static void ended(int entityId, long now) {
        State s = UP.remove(entityId);
        if (!QUIET.remove(entityId) && s != null) ENDED.put(entityId, new long[] {now, Float.floatToIntBits(s.radius)});
    }

    public static void clear() {
        UP.clear();
        CROSSED.clear();
        ABSOLUTE.clear();
        ENDED.clear();
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, long now, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e.position().distanceToSqr(cam) > RANGE * RANGE) continue;
            boolean up = Combat.has(le, CombatStatus.BATTO);
            long[] end = ENDED.get(e.getId());
            if (!up && end == null) continue;
            State s = UP.get(e.getId());
            if (up && s == null) {
                // Joined while it was already up (or the start effect was missed): shown at once, fully etched.
                s = new State(now - 20, 3.6f);
                UP.put(e.getId(), s);
            }
            float radius;
            float alpha;
            float etch;
            if (up) {
                radius = s.radius;
                float age = now - s.since + partial;
                etch = Mth.clamp(age / 6f, 0f, 1f);
                alpha = 1f;
            } else {
                float age = now - end[0] + partial;
                if (age > 6) {
                    ENDED.remove(e.getId());
                    continue;
                }
                radius = Float.intBitsToFloat((int) end[1]);
                etch = 1f;
                alpha = 1f - age / 6f;
            }
            Long cross = CROSSED.get(e.getId());
            float lit = 0f;
            if (cross != null) {
                float ca = now - cross + partial;
                lit = ca < 8 ? 1f - ca / 8f : 0f;
            }
            Vec3 at = e.getPosition(partial);
            float ease = 1 - (1 - etch) * (1 - etch);
            float r = Mth.lerp(ease, radius * 0.55f, radius);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y + 0.03, at.z - cam.z);
            Absolute abs = up ? ABSOLUTE.get(e.getId()) : null;
            if (abs != null) {
                if (!abs.gone) absolute(c, ps, abs, lit, now, partial);
                ps.popPose();
                continue;
            }
            float a = alpha * ease;
            // The soft glow under the line, the line itself (brighter, a little wider, when someone crosses), the inner line.
            Glow.ring(c, ps, r, 0.55f, 0.55f, 0.75f, 1f, 0.14f * a + 0.25f * lit * a);
            Glow.ring(c, ps, r, 0.07f + 0.05f * lit, 0.92f, 0.96f, 1f, 0.9f * a);
            Glow.ring(c, ps, r * 0.93f, 0.03f, 0.6f, 0.78f, 1f, 0.4f * a);
            ps.popPose();
        }
    }

    /**
     * The ultimate's ring: two hard white lines (the outer one is exactly where it hits), a mark across them for every
     * cut stored, all of it gold once the release would break a guard, and the inner line running out with its time.
     */
    private static void absolute(SubmitNodeCollector c, PoseStack ps, Absolute s, float lit, long now, float partial) {
        float r = Mth.lerp(Mth.clamp((now - s.last + partial) / 4f, 0, 1), s.was, s.radius);
        float open = Mth.clamp((now - s.since + partial) / 5f, 0, 1);
        open = 1 - (1 - open) * (1 - open);
        r *= 0.3f + 0.7f * open;
        boolean gold = s.cuts >= breakAt();
        float cr = 1f, cg = gold ? 0.84f : 0.97f, cb = gold ? 0.45f : 1f;
        float since = now - s.stored + partial, fresh = since < 0 ? 0 : Mth.clamp(1 - since / 8f, 0, 1);
        Glow.ring(c, ps, r, 0.9f, gold ? 1f : 0.55f, gold ? 0.7f : 0.75f, gold ? 0.25f : 1f, 0.2f + 0.25f * Math.max(lit, fresh));
        Glow.ring(c, ps, r, 0.1f + 0.06f * lit, cr, cg, cb, 1f);
        Glow.ring(c, ps, r - 0.32f, 0.04f, cr, cg, cb, 0.75f);
        // Its time, running down round the inside.
        arc(c, ps, r - 0.55f, 0.09f, s.left, cr, cg, cb, 0.55f);
        for (int i = 0; i < s.max; i++) {
            float a = Mth.TWO_PI * i / s.max - Mth.HALF_PI, x = Mth.cos(a), z = Mth.sin(a);
            boolean on = i < s.cuts && !s.taken;
            float al = on ? 1f : 0.3f;
            // A stroke across both lines for each: how many she holds, and nothing more.
            float in = r - 0.5f, out = r + 0.2f, w = on ? 0.09f : 0.03f;
            Glow.quad(c, ps, x * in, z * in, x * out, z * out, w, cr, cg, cb, al);
        }
    }

    private static void arc(SubmitNodeCollector c, PoseStack ps, float radius, float width, float part, float r, float g, float b, float a) {
        Glow.arc(c, ps, radius, width, Mth.clamp(part, 0, 1), r, g, b, a);
    }
}
