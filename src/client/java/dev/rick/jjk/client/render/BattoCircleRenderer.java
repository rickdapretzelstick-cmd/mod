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
        long since, last, stored = -100, shutUntil = -1;
        float dim = 1;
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

    /** Whether the ultimate's cuts are already on their way (its ring is gone, though the stance isn't over yet). */
    public static boolean spent(int id) {
        Absolute a = ABSOLUTE.get(id);
        return a != null && a.gone;
    }

    /** How far the circle she has up reaches now (0 without one). */
    public static float reach(int id) {
        Absolute a = ABSOLUTE.get(id);
        if (a != null && !a.gone) return a.radius;
        State s = UP.get(id);
        return s == null ? 0 : s.radius;
    }

    /** Her eyes are shut until then: the ring sinks to an ember, which tells whoever is watching. */
    public static void shut(int id, long until) {
        Absolute a = ABSOLUTE.get(id);
        if (a != null) a.shutUntil = until;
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
            // (For her own eyes, in the dark she stands in, it is the one thing lit.)
            boolean own = e == mc.player && BattoDark.on();
            Glow.key(own);
            float ease = 1 - (1 - etch) * (1 - etch);
            float r = Mth.lerp(ease, radius * 0.55f, radius);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y + 0.03, at.z - cam.z);
            Absolute abs = up ? ABSOLUTE.get(e.getId()) : null;
            if (abs != null) {
                if (!abs.gone) absolute(c, ps, abs, lit, now, partial);
                ps.popPose();
                Glow.key(false);
                continue;
            }
            float a = alpha * ease;
            // The soft glow under the line, the line itself (brighter, a little wider, when someone crosses), the inner line.
            Glow.ring(c, ps, r, 0.55f, 0.55f, 0.75f, 1f, 0.14f * a + 0.25f * lit * a);
            Glow.ring(c, ps, r, 0.07f + 0.05f * lit, 0.92f, 0.96f, 1f, 0.9f * a);
            Glow.ring(c, ps, r * 0.93f, 0.03f, 0.6f, 0.78f, 1f, 0.4f * a);
            ps.popPose();
            Glow.key(false);
        }
    }

    /**
     * The ultimate's ring: two hard white lines (the outer one is exactly where it hits) with a turning scale between them, a
     * blade-like mark across them for every cut stored, waves running out under it, all of it gold once the release would break a guard, and the inner line running out with its time.
     */
    private static void absolute(SubmitNodeCollector c, PoseStack ps, Absolute s, float lit, long now, float partial) {
        float r = Mth.lerp(Mth.clamp((now - s.last + partial) / 4f, 0, 1), s.was, s.radius);
        float open = Mth.clamp((now - s.since + partial) / 5f, 0, 1);
        open = 1 - (1 - open) * (1 - open);
        r *= 0.3f + 0.7f * open;
        boolean gold = s.cuts >= breakAt();
        float cr = 1f, cg = gold ? 0.84f : 0.97f, cb = gold ? 0.45f : 1f;
        float since = now - s.stored + partial, fresh = since < 0 ? 0 : Mth.clamp(1 - since / 8f, 0, 1);
        // Her eyes shut: it sinks to an ember.
        s.dim += ((now < s.shutUntil ? 0.22f : 1f) - s.dim) * 0.12f;
        float k = s.dim, time = now - s.since + partial;
        float gr = gold ? 1f : 0.45f, gg = gold ? 0.66f : 0.7f, gb = gold ? 0.22f : 1f;
        // It breathes: every two seconds a wave runs out over the ground from under her feet and breaks on the ring.
        float wave = (time % 40) / 26f;
        if (wave < 1 && open >= 1) Glow.ring(c, ps, r * (0.12f + 0.88f * wave), 0.5f + 0.9f * wave, gr, gg, gb, 0.3f * k * (1 - wave) + 0.1f * k);
        float swell = wave < 1 ? Math.max(0, 1 - Math.abs(wave - 1) * 4) : Math.max(0, 1 - (time % 40 - 26) / 8f);
        // The ring: a deep band of light, two hard lines on it.
        Glow.ring(c, ps, r, 1.9f, gr, gg, gb, k * (0.16f + 0.16f * swell + 0.2f * Math.max(lit, fresh)));
        Glow.ring(c, ps, r, 0.8f, gr, gg, gb, k * (0.3f + 0.25f * Math.max(swell, Math.max(lit, fresh))));
        Glow.ring(c, ps, r, 0.13f + 0.07f * Math.max(lit, fresh), cr, cg, cb, k);
        Glow.ring(c, ps, r - 0.5f, 0.05f, cr, cg, cb, 0.8f * k);
        // Between them a scale, turning slowly; inside, two broken circles going round against each other.
        ps.pushPose();
        ps.rotate(new org.joml.Quaternionf().rotateY(time * 0.012f));
        for (int i = 0; i < 72; i++) {
            float a = Mth.TWO_PI * i / 72, x = Mth.cos(a), z = Mth.sin(a), in = r - (i % 6 == 0 ? 0.42f : 0.26f), out = r - 0.12f;
            Glow.quad(c, ps, x * in, z * in, x * out, z * out, i % 6 == 0 ? 0.022f : 0.011f, cr, cg, cb, (i % 6 == 0 ? 0.85f : 0.5f) * k);
        }
        ps.popPose();
        for (int layer = 0; layer < 2; layer++) {
            float rad = r * (layer == 0 ? 0.68f : 0.6f);
            for (int i = 0; i < 3; i++) {
                ps.pushPose();
                ps.rotate(new org.joml.Quaternionf().rotateY((layer == 0 ? 1 : -1) * time * 0.03f + Mth.TWO_PI * i / 3));
                Glow.arc(c, ps, rad, layer == 0 ? 0.07f : 0.13f, layer == 0 ? 0.24f : 0.13f, cr, cg, cb, 0.75f * k * open);
                ps.popPose();
            }
        }
        // Its time, running down round the inside.
        arc(c, ps, r - 0.72f, 0.1f, s.left, cr, cg, cb, 0.7f * k);
        for (int i = 0; i < s.max; i++) {
            float a = Mth.TWO_PI * i / s.max - Mth.HALF_PI, x = Mth.cos(a), z = Mth.sin(a);
            boolean on = i < s.cuts && !s.taken;
            // A stroke across both lines for each cut she holds, long and drawn to a point outside like a blade.
            float in = r - 0.62f, out = r + 0.3f;
            if (!on) Glow.quad(c, ps, x * in, z * in, x * (r + 0.1f), z * (r + 0.1f), 0.02f, cr, cg, cb, 0.3f * k);
            else {
                float len = 0.55f + 0.35f * (i == s.cuts - 1 ? fresh : 0);
                Glow.quad(c, ps, x * (in - 0.25f), z * (in - 0.25f), x * out, z * out, 0.16f, gr, gg, gb, 0.35f * k);
                Glow.quad(c, ps, x * (in - 0.25f), z * (in - 0.25f), x * out, z * out, 0.05f, cr, cg, cb, k);
                Glow.quad(c, ps, x * out, z * out, x * (out + len), z * (out + len), 0.02f, cr, cg, cb, 0.9f * k);
            }
        }
        // Slivers of light lifting off the ground all over it, slow, as though nothing here had weight.
        java.util.Random rnd = new java.util.Random(s.since);
        for (int i = 0; i < 34; i++) {
            float ang = rnd.nextFloat() * Mth.TWO_PI, rad = r * (0.35f + 0.65f * Mth.sqrt(rnd.nextFloat())), off = rnd.nextFloat(), speed = 0.012f + 0.014f * rnd.nextFloat();
            float u = (time * speed + off) % 1f, y = u * (1.3f + 1.2f * rnd.nextFloat()), len = 0.12f + 0.22f * rnd.nextFloat();
            float al = Mth.sin(Mth.PI * u) * 0.8f * k * open;
            float x = Mth.cos(ang + time * 0.004f) * rad, z = Mth.sin(ang + time * 0.004f) * rad;
            Glow.ribbon(c, ps, new org.joml.Vector3f[] {new org.joml.Vector3f(x, y, z), new org.joml.Vector3f(x, y + len / 2, z), new org.joml.Vector3f(x, y + len, z)},
                    new float[] {0.004f, 0.022f, 0.004f}, new float[] {0, al, 0}, cr, cg, cb);
        }
    }

    private static void arc(SubmitNodeCollector c, PoseStack ps, float radius, float width, float part, float r, float g, float b, float a) {
        Glow.arc(c, ps, radius, width, Mth.clamp(part, 0, 1), r, g, b, a);
    }
}
