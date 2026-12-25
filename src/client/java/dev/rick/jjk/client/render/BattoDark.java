package dev.rick.jjk.client.render;

import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.Priority;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What Miwa sees with either circle up: nothing, but what moves. Her own screen goes black (nobody else's), her circle stays
 * lit on the ground, and a body shows as a dark shape with a faint rim for as long as it moves or attacks, the more the
 * faster, and is gone half a second after it holds still; inside her circle it shows even standing still. Nothing shows through walls. In Absolute Batto Circle her eyes
 * also close now and then ({@link #shut}): then there is nothing to see at all.
 *
 * <p>How: moving bodies go into the game's silhouette buffer (mixin/ImpactMaskMixin), post effect {@code batto_mark} paints
 * them into the picture in a colour nothing else has, her circle is drawn in the same colour ({@link Glow#key}), and
 * {@code batto_dark} turns everything black but that.
 */
public final class BattoDark {
    private static final double RANGE = 64;

    private static final class Seen {
        Vec3 at;
        float heat;
    }

    private static final Map<Integer, Seen> SEEN = new HashMap<>();
    private static float dark;
    private static long liftUntil = -1, shutFrom = -1, shutTo = -1;

    private BattoDark() {}

    public static void clear() {
        SEEN.clear();
        dark = 0;
        liftUntil = shutFrom = shutTo = -1;
    }

    /** She has to see for a moment (a beam on her blade). */
    public static void lift(long until) {
        liftUntil = until;
    }

    /** Her eyes close for {@code ticks}. */
    public static void shut(long now, int ticks) {
        shutFrom = now;
        shutTo = now + ticks;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        long now = mc.level.getGameTime();
        int me = mc.player.getId();
        boolean on = mc.player.isAlive() && Combat.has(mc.player, CombatStatus.BATTO) && !BattoCircleRenderer.spent(me) && (now >= liftUntil || liftUntil > now + 100);
        dark = Mth.clamp(dark + (on ? 0.2f : -0.34f), 0, 1);
        if (!on || shutTo > now + 200) shutFrom = shutTo = -1;
        if (dark <= 0) {
            SEEN.clear();
            return;
        }
        float reach = BattoCircleRenderer.reach(me);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || e.distanceToSqr(mc.player) > RANGE * RANGE) continue;
            Seen s = SEEN.computeIfAbsent(e.getId(), k -> new Seen());
            double v = s.at == null ? 0 : e.position().distanceTo(s.at);
            s.at = e.position();
            float move = (float) Mth.clamp((v - 0.012) / 0.14, 0, 1);
            if (e instanceof LivingEntity le && (le.isSwinging() || attacking(le.getId()))) move = 1;
            // Inside her circle she feels them whether they move or not.
            if (e instanceof LivingEntity && e.position().subtract(mc.player.position()).horizontalDistance() <= reach && Math.abs(e.getY() - mc.player.getY()) < 4) move = Math.max(move, 0.7f);
            if (move > 0 && !mc.player.hasLineOfSight(e)) move = 0;
            s.heat = move > s.heat ? move : Math.max(0, s.heat - 0.09f);
        }
        SEEN.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    private static boolean attacking(int id) {
        var p = dev.rick.jjk.client.anim.ClientAnimations.player(id);
        var top = p == null ? null : p.top();
        return top != null && !top.stopping && !top.clip.loop && top.clip.priority == Priority.ATTACK;
    }

    public static boolean on() {
        return dark > 0.01f;
    }

    /** The colour this entity goes into the silhouette buffer in, or 0 for one she can't make out. */
    public static int color(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        if (e == mc.player) return 0xFF480000;
        Seen s = SEEN.get(e.getId());
        return s == null || s.heat < 0.03f || e.isInvisible() ? 0 : 0xFF000000 | Math.round(255 * (0.2f + 0.8f * s.heat)) << 16;
    }

    /** The post effect over the finished picture, or null. */
    @Nullable
    public static Identifier effect() {
        if (!on()) return null;
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        return JJK.id("batto_dark_" + (first ? "fp" : "tp") + "_" + Mth.clamp(Mth.ceil(dark * 4), 1, 4));
    }

    /** The one that marks what moves, in place of the glowing outline. */
    @Nullable
    public static Identifier mark() {
        return on() ? JJK.id("batto_mark") : null;
    }

    /** How far her eyelids are down, 0..1. */
    public static float lids(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || shutTo < 0) return 0;
        float t = mc.level.getGameTime() + partial, k = Math.min((t - shutFrom) / 3f, (shutTo - t) / 3f);
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }
}
