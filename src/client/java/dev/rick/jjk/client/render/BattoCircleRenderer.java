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
        /** When each stored cut reaches its place. */
        final long[] lands = new long[32];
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
        a.stored = now + MiwaSpectacle.FLIGHT;
        a.taken = false;
        if (cuts > 0 && cuts <= a.lands.length) a.lands[cuts - 1] = now + MiwaSpectacle.FLIGHT;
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

    private static float radius(Absolute a, float time) {
        float open = Mth.clamp((time - a.since) / 5f, 0, 1);
        return Mth.lerp(Mth.clamp((time - a.last) / 4f, 0, 1), a.was, a.radius) * (0.3f + 0.7f * (1 - (1 - open) * (1 - open)));
    }

    /** Where stored cut {@code i} stands (the ground under it), or null once the ring is gone. */
    @org.jetbrains.annotations.Nullable
    static Vec3 slot(int id, int i, float time, float partial) {
        Absolute a = ABSOLUTE.get(id);
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(id);
        if (a == null || a.gone || e == null) return null;
        float r = radius(a, time) - 0.16f, ang = Mth.TWO_PI * i / a.max - Mth.HALF_PI;
        return e.getPosition(partial).add(Mth.cos(ang) * r, 0.03, Mth.sin(ang) * r);
    }

    /** Her stored cuts pour out of the ring into her sword over {@code ticks}; how many there were (0 if already taken). */
    public static int takeCuts(int id, long now, float ticks) {
        Absolute a = ABSOLUTE.get(id);
        if (a == null || a.taken || a.gone || a.cuts <= 0) return 0;
        java.util.List<Vec3> from = new java.util.ArrayList<>();
        for (int i = 0; i < a.cuts; i++) {
            Vec3 at = slot(id, i, now, 1);
            if (at != null) from.add(at);
        }
        a.taken = true;
        MiwaSpectacle.gather(id, from, a.cuts >= breakAt(), now, ticks);
        return a.cuts;
    }

    /** Whether her ultimate's ring is up. */
    public static boolean absolute(int id) {
        return ABSOLUTE.containsKey(id);
    }

    public static void absoluteEnded(int id) {
        ABSOLUTE.remove(id);
    }

    /** Someone crossed into the circle. */
    public static void crossed(int entityId, long now) {
        CROSSED.put(entityId, now);
    }

    /** The stance ended (fades over a few ticks). */
    public static void ended(int entityId, long now) {
        State s = UP.remove(entityId);
        if (s != null) ENDED.put(entityId, new long[] {now, Float.floatToIntBits(s.radius)});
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
                if (!abs.gone && !abs.taken) swords(c, ps, cam, e.getId(), abs, now, partial);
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
     * The ultimate's ring: two hard white lines (the outer one is exactly where it hits), a mark standing on them for every
     * cut stored, all of it gold once the release would break a guard, and the inner line running out with its time.
     */
    private static void absolute(SubmitNodeCollector c, PoseStack ps, Absolute s, float lit, long now, float partial) {
        float r = radius(s, now + partial);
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
            boolean on = i < s.cuts && !s.taken && now + partial >= s.lands[i];
            float al = on ? 1f : 0.3f;
            // A stroke across both lines (the cut itself stands on it: swords()).
            float in = r - 0.5f, out = r + 0.2f, w = on ? 0.09f : 0.03f;
            Glow.quad(c, ps, x * in, z * in, x * out, z * out, w, cr, cg, cb, al);
        }
    }

    /** Every stored cut a sword of light standing in the ring. */
    private static void swords(SubmitNodeCollector c, PoseStack ps, Vec3 cam, int id, Absolute s, long now, float partial) {
        float time = now + partial;
        boolean gold = s.cuts >= breakAt();
        for (int i = 0; i < Math.min(s.cuts, s.lands.length); i++) {
            float age = time - s.lands[i];
            Vec3 at = slot(id, i, time, partial);
            if (at == null) return;
            float up = Mth.clamp(age / 2f, 0, 1), fresh = age < 0 ? 0 : Mth.clamp(1 - age / 8f, 0, 1);
            MiwaSpectacle.sword(c, ps, at, cam, up, fresh, gold, time * 0.5f + i * 1.3f);
        }
    }

    /** A stored cut somewhere in each ring spits a few sparks, more often the more of them there are. */
    private static long ticked;

    public static void tick(net.minecraft.client.multiplayer.ClientLevel level, long now) {
        // (Once a game tick, even while the game is frozen.)
        if (now == ticked) return;
        ticked = now;
        for (var e : ABSOLUTE.entrySet()) {
            Absolute a = e.getValue();
            if (a.cuts <= 0 || a.gone || a.taken || now % Math.max(2, 7 - a.cuts / 2) != 0) continue;
            int i = level.getRandom().nextInt(a.cuts);
            Vec3 at = slot(e.getKey(), i, now, 1);
            if (at != null && now >= a.lands[Math.min(i, a.lands.length - 1)]) MiwaSpectacle.shower(at.add(0, 0.5 + level.getRandom().nextDouble() * 0.8, 0), new Vec3(0, 1, 0), 6, 0.22, 0.9, now);
        }
    }

    private static void arc(SubmitNodeCollector c, PoseStack ps, float radius, float width, float part, float r, float g, float b, float a) {
        Glow.arc(c, ps, radius, width, Mth.clamp(part, 0, 1), r, g, b, a);
    }
}
