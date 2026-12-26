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

    /** Never Again, while she waits: the ring she stands in, how much of the wait is behind her, and the line it would take. */
    private static final class Vow {
        final float radius;
        final long since;
        long last;
        float power;
        /** It has gone off, or something is on her blade: no line, no ring. */
        boolean gone;
        long walked = -1;
        java.util.List<Vec3> path = java.util.List.of();

        Vow(float radius, long since) {
            this.radius = radius;
            this.since = last = since;
        }

        float power(float now) {
            return gone || power < 0 ? Math.max(0, power) : Mth.clamp(power + (now - last) / Math.max(1, dev.rick.jjk.config.JJKConfig.get().miwa.absTicks), 0, 1);
        }
    }

    private static final Map<Integer, Vow> VOWS = new HashMap<>();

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

    /** The vow is made. */
    public static void vow(int id, float radius, long now) {
        Vow v = new Vow(radius, now);
        v.power = -1;
        VOWS.put(id, v);
        ENDED.remove(id);
        UP.put(id, new State(now - 20, (float) dev.rick.jjk.config.JJKConfig.get().miwa.battoRadius));
    }

    /** The server's word on the wait, every few ticks. */
    public static void waiting(int id, float power, float radius, long now) {
        Vow v = VOWS.get(id);
        if (v == null) VOWS.put(id, v = new Vow(radius, now - 20));
        v.gone = false;
        v.power = power;
        v.last = now;
    }

    /** How much of the wait she has behind her (0..1). */
    public static float patience(int id) {
        Vow v = VOWS.get(id);
        Minecraft mc = Minecraft.getInstance();
        return v == null || mc.level == null ? 0 : v.power(mc.level.getGameTime());
    }

    /** Whether she is waiting (or on her way there). */
    public static boolean waits(int id) {
        return VOWS.containsKey(id);
    }

    /** Her hands are on something else: the ring and the line go. */
    public static void letGo(int id) {
        Vow v = VOWS.get(id);
        if (v != null) v.gone = true;
    }

    /** How far the circle she has up reaches now (0 without one). */
    public static float reach(int id) {
        State s = UP.get(id);
        return s == null ? 0 : s.radius;
    }

    public static void vowEnded(int id) {
        if (VOWS.remove(id) != null) QUIET.add(id);
    }

    /** Whose circle has already gone with the swing: the stance ending with it leaves no ring behind. */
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
        VOWS.clear();
        QUIET.clear();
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
            Vow vow = up ? VOWS.get(e.getId()) : null;
            if (vow != null) {
                if (!vow.gone) waiting(c, ps, vow, le, at, now, partial);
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
     * The vow's ring, thin and dead still; and on the ground ahead of her the line the swing would take from where she is
     * looking, longer the longer she waits, with a stroke across its end as wide as it cuts. Gold once no guard would hold it.
     */
    private static void waiting(SubmitNodeCollector c, PoseStack ps, Vow v, LivingEntity her, Vec3 at, long now, float partial) {
        float open = Mth.clamp((now - v.since + partial - VOW_OPENS) / 9f, 0, 1);
        if (open <= 0) return;
        open = 1 - (1 - open) * (1 - open) * (1 - open);
        float r = v.radius * open;
        Glow.ring(c, ps, r, 0.34f, 0.55f, 0.72f, 1f, 0.1f);
        Glow.ring(c, ps, r, 0.045f, 1f, 1f, 1f, 0.95f);
        if (v.power < 0 || her.level() == null) return;
        float p = v.power(now + partial);
        var cfg = dev.rick.jjk.config.JJKConfig.get().miwa;
        if (v.walked != now) {
            v.walked = now;
            Vec3 look = her.getViewVector(1f).multiply(1, 0, 1);
            if (look.lengthSqr() > 1e-6) v.path = dev.rick.jjk.miwa.NeverAgain.path(her.level(), her, look.normalize(), dev.rick.jjk.miwa.NeverAgain.reach(p));
        }
        int n = v.path.size();
        if (n < 2) return;
        boolean gold = p >= cfg.neverBreak;
        float cr = 1f, cg = gold ? 0.82f : 1f, cb = gold ? 0.4f : 1f;
        org.joml.Vector3f[] pts = new org.joml.Vector3f[n];
        float[] core = new float[n], soft = new float[n], a = new float[n], sa = new float[n];
        for (int i = 0; i < n; i++) {
            pts[i] = on(v.path.get(i), at);
            float out = Mth.clamp((i * 0.5f - 0.8f) / 1.5f, 0, 1), far = (i + 1f) / n;
            core[i] = 0.035f + 0.02f * p;
            soft[i] = 0.3f;
            a[i] = out * (0.75f + 0.25f * far);
            sa[i] = out * (0.1f + 0.2f * p * far);
        }
        Glow.groundBand(c, ps, pts, soft, 0.15f, gold ? 1f : 0.55f, gold ? 0.6f : 0.72f, gold ? 0.2f : 1f, sa, true);
        Glow.groundBand(c, ps, pts, core, 0.6f, cr, cg, cb, a, true);
        Vec3 end = v.path.get(n - 1), way = end.subtract(v.path.get(n - 2)).multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x).scale(cfg.neverHalfWidth);
        org.joml.Vector3f[] across = {on(end.subtract(side), at), on(end, at), on(end.add(side), at)};
        Glow.groundBand(c, ps, across, new float[] {0.012f, 0.05f, 0.012f}, 0.6f, cr, cg, cb, new float[] {0.3f, 1f, 0.3f}, true);
    }

    /** The ring opens on the click (AbsoluteBattoAbility.VOW_CLICK). */
    private static final int VOW_OPENS = 20;

    private static org.joml.Vector3f on(Vec3 p, Vec3 at) {
        return new org.joml.Vector3f((float) (p.x - at.x), (float) (p.y - at.y) + 0.02f, (float) (p.z - at.z));
    }
}
