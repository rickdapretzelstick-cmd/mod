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
            float a = alpha * ease;
            // The soft glow under the line, the line itself (brighter, a little wider, when someone crosses), the inner line.
            Glow.ring(c, ps, r, 0.55f, 0.55f, 0.75f, 1f, 0.14f * a + 0.25f * lit * a);
            Glow.ring(c, ps, r, 0.07f + 0.05f * lit, 0.92f, 0.96f, 1f, 0.9f * a);
            Glow.ring(c, ps, r * 0.93f, 0.03f, 0.6f, 0.78f, 1f, 0.4f * a);
            ps.popPose();
        }
    }
}
