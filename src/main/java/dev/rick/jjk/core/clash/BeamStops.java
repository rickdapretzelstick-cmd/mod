package dev.rick.jjk.core.clash;

import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Beams stopped short by something standing in them (a blade that catches them): how far along itself each caster's beam
 * gets for now. The beams ask {@link #cap} next to their clash cap. A stop lapses on its own unless it is renewed.
 */
public final class BeamStops {
    private record Stop(double distance, long until) {}

    private static final Map<LivingEntity, Stop> STOPS = new WeakHashMap<>();

    private BeamStops() {}

    /** Stops {@code owner}'s beam {@code distance} blocks along it for the next {@code ticks}. */
    public static void stop(LivingEntity owner, double distance, int ticks) {
        STOPS.put(owner, new Stop(distance, owner.level().getGameTime() + ticks));
    }

    public static void clear(LivingEntity owner) {
        STOPS.remove(owner);
    }

    /** Whoever {@code beam} may strike this tick, nearest first: one who stops it does so before it reaches those behind. */
    public static java.util.List<LivingEntity> nearestFirst(java.util.List<LivingEntity> targets, net.minecraft.world.phys.Vec3 origin, net.minecraft.world.phys.Vec3 dir) {
        java.util.List<LivingEntity> out = new java.util.ArrayList<>(targets);
        out.sort(java.util.Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().subtract(origin).dot(dir)));
        return out;
    }

    /** {@code front}, or as far as the beam gets if something is holding it. */
    public static double cap(LivingEntity owner, double front) {
        if (STOPS.isEmpty()) return front;
        Stop s = STOPS.get(owner);
        if (s == null) return front;
        if (owner.level().getGameTime() > s.until) {
            STOPS.remove(owner);
            return front;
        }
        return Math.min(front, s.distance);
    }
}
