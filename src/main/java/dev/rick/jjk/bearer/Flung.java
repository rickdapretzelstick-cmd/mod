package dev.rick.jjk.bearer;

import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.BlackFlash;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.fx.Impact;
import dev.rick.jjk.util.Crater;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Whoever the Finger Bearer has sent flying: for an instant both hang there and the picture stops and judders; then they go; and where they come down, or whatever
 * they are stopped by, has a hole in it (it mends, like everything that is broken: {@link Crater}).
 */
public final class Flung {
    /** What its breakage is known by. */
    public static final String SOURCE = "finger_bearer";
    private static final int LONGEST = 80;
    private static final float HARDEST = 6;

    private static final class Flight {
        final LivingEntity who;
        final Vec3 way;
        final float weight;
        final long off;
        Vec3 was;
        boolean up;

        Flight(LivingEntity who, Vec3 way, float weight, long off) {
            this.who = who;
            this.way = way;
            this.weight = weight;
            this.off = off;
            this.was = who.position();
        }
    }

    private static final List<Flight> FLIGHTS = new ArrayList<>();

    private Flung() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(s -> tick());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> FLIGHTS.clear());
    }

    /** The moment of it. {@code weight}: 0.5 a flick, 1 a fist, 2 all it has. */
    static void frame(LivingEntity who, float weight) {
        if (who instanceof ServerPlayer p) Impact.freeze(p, weight);
    }

    /** It has just been struck, and is going that way ({@code way}: what the blow gave it). */
    static void off(ServerLevel level, LivingEntity by, LivingEntity who, Vec3 way, float weight) {
        frame(who, weight);
        int hang = weight < 0.8f ? 3 : weight < 1.5f ? 4 : 6;
        BlackFlash.hold(level, by, who, hang);
        // (Off their feet, and no hand of theirs to do with it: a dash gets them out of it early.)
        if (weight >= 0.5f) Statuses.apply(who, CombatStatus.LAUNCHED, weight >= 0.9f ? 26 : 15);
        FLIGHTS.removeIf(f -> f.who == who);
        FLIGHTS.add(new Flight(who, way.multiply(1, 0, 1), weight, level.getGameTime() + hang));
    }

    /** Whether somebody is on their way through the air (tests). */
    public static boolean flying(LivingEntity who) {
        return FLIGHTS.stream().anyMatch(f -> f.who == who);
    }

    private static void tick() {
        for (Flight f : List.copyOf(FLIGHTS)) {
            LivingEntity e = f.who;
            if (e.isRemoved() || !e.isAlive() || !(e.level() instanceof ServerLevel level)) {
                FLIGHTS.remove(f);
                continue;
            }
            long t = level.getGameTime() - f.off;
            Vec3 at = e.position(), step = at.subtract(f.was);
            f.was = at;
            if (t < 1) continue;
            if (t > LONGEST || step.lengthSqr() > 36 || e.isInWater() || Combat.state(e).has(CombatStatus.GRABBED)) {
                FLIGHTS.remove(f);
                continue;
            }
            if (!e.onGround()) {
                // (Held there for the blow, they were still on the ground, and that ends it; and then it lasts until they are down again,
                // unless they get themselves out of it.)
                int left = Combat.state(e).get(CombatStatus.LAUNCHED);
                if (f.weight >= 0.5f && (!f.up && left == 0 || left > 0 && left < 3)) Statuses.apply(e, CombatStatus.LAUNCHED, 6);
                f.up = true;
            }
            // (Something was in the way: that takes it.)
            double fast = f.way.length();
            if (f.up && t > 1 && fast > 0.6 && step.horizontalDistance() < 0.25 * fast) {
                Vec3 way = f.way.scale(1 / fast);
                if (!level.noCollision(e, e.getBoundingBox().move(way.scale(0.45)).inflate(0, -0.2, 0))) {
                    FLIGHTS.remove(f);
                    wall(level, e, e.getBoundingBox().getCenter().add(way.scale(0.7)), way, f.weight);
                    continue;
                }
            }
            if (e.onGround() && (f.up && t > 2 || t > 8)) {
                FLIGHTS.remove(f);
                if (f.up) ground(level, e, at, f.way, f.weight);
            }
        }
    }

    /** How much smaller the second hole is, a little further on; and how far over the floor the middle of the first is. */
    public static final double SKID = 0.72, RAISED = 0.42;

    /** The middle of that second one: they don't come down like a stone, they come in from the side. */
    public static Vec3 skids(Vec3 at, Vec3 way, float weight) {
        return at.add(way.scale(wide(weight) * 0.85)).add(0, wide(weight) * SKID * 0.5, 0);
    }

    public static double wide(float weight) {
        return 1.35 + 0.6 * weight;
    }

    /** They come down: a dish in the floor as wide as they were hit hard. */
    static void ground(ServerLevel level, LivingEntity e, Vec3 at, Vec3 way, float weight) {
        double r = wide(weight);
        Crater.start(level, e, at.add(0, r * RAISED, 0), r, HARDEST, 90, SOURCE);
        boolean skids = weight >= 0.9f && way.horizontalDistance() > 0.5;
        Vec3 on = skids ? way.multiply(1, 0, 1).normalize() : Vec3.ZERO;
        if (skids) Crater.start(level, e, skids(at, on, weight), r * SKID, HARDEST, 50, SOURCE);
        // (What is left of the floor all round it: client/bearer/Craters.)
        told(level, e, at, new Vec3(0, 1, 0).add(on.scale(0.5)), weight);
        if (weight >= 0.5f) Statuses.apply(e, CombatStatus.KNOCKDOWN, Math.round(7 * weight));
    }

    /** They don't get as far as that: the wall has them. */
    static void wall(ServerLevel level, LivingEntity e, Vec3 at, Vec3 way, float weight) {
        double r = wide(weight);
        dev.rick.jjk.util.Destruction.sphere(level, at, r, HARDEST, 70, e, s -> true, SOURCE);
        told(level, e, at, way.scale(-1), weight);
        dev.rick.jjk.util.Motion.set(e, way.scale(-0.12).add(0, 0.05, 0));
    }

    private static void told(ServerLevel level, LivingEntity e, Vec3 at, Vec3 out, float weight) {
        Fx.play(level, "bearer_crater", at, out, weight, e.getId());
        Fx.shake(level, at, 18, 0.35f + 0.45f * weight, 9);
    }

}
