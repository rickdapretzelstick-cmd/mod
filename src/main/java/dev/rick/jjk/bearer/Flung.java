package dev.rick.jjk.bearer;

import dev.rick.jjk.JJK;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.BlackFlash;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.fx.Impact;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.util.Crater;
import dev.rick.jjk.util.Motion;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Whoever the Finger Bearer has sent flying: for an instant both hang there and the picture stops and judders; then they go, flat and fast. Where they come
 * down there is a hole, and they go on from there, on their back, till that is used up. Behind a guard they stay on their feet and go back on their heels;
 * walking against it or ducking stops them sooner. A wall in the way of any of that is struck as hard as they were still going.
 * (All of it mends, like everything that is broken: {@link Crater}.)
 */
public final class Flung {
    /** What its breakage is known by. */
    public static final String SOURCE = "finger_bearer";
    private static final int LONGEST = 80;
    private static final float HARDEST = 6;

    /** In the air; down, on their back; or still on their feet, behind their guard. */
    private enum Goes { AIR, BACK, FEET }

    /** What is left of their speed each tick, in the air, on their back, on their feet, and on their feet when they fight it. */
    private static final double FLIES = 0.985, SCRAPES = 0.84, HEELS = 0.90, BRAKES = 0.79;
    /** Slower than this (blocks a tick) a wall just stops them; and slower than that they have stopped by themselves. */
    public static final double HARMLESS = 0.6, STOPPED = 0.2;
    private static final Identifier DRAG = JJK.id("flung_drag"), GRIP = JJK.id("flung_grip");

    private static final class Flight {
        final LivingEntity who;
        final LivingEntity by;
        final float weight;
        Vec3 way, was;
        Goes goes;
        /** When this part of it began; how fast they have just been going; from what height; how often they have come down. */
        long off;
        double fast, from;
        int downs;
        boolean up;

        Flight(LivingEntity who, LivingEntity by, Vec3 way, double fast, float weight, long off, Goes goes) {
            this.who = who;
            this.by = by;
            this.way = way;
            this.fast = fast;
            this.weight = weight;
            this.off = off;
            this.goes = goes;
            this.was = who.position();
            this.from = was.y;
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

    /** How fast a blow with that push sends them off (blocks a tick). */
    public static double speed(double push, float weight) {
        return push * (0.95 + 0.3 * Math.min(1.5, weight));
    }

    /** It has just been struck, and is going that way ({@code way}: what the blow gave it). */
    public static void off(ServerLevel level, LivingEntity by, LivingEntity who, Vec3 way, float weight) {
        frame(who, weight);
        Vec3 flat = way.multiply(1, 0, 1);
        double fast = speed(flat.length(), weight);
        flat = flat.normalize();
        begin(level, by, who, flat, fast, 0.26 + 0.05 * weight, weight, weight < 0.8f ? 3 : weight < 1.5f ? 4 : 6, Goes.AIR);
        // (Off their feet, and no hand of theirs to do with it: a dash gets them out of it early.)
        Statuses.apply(who, CombatStatus.LAUNCHED, 15);
        Statuses.apply(who, CombatStatus.FLUNG, 15);
        slides(who, FLIES, SCRAPES);
    }

    /** They had their guard up, and it held: they stay on their feet, and go back on their heels all the same. */
    public static void braces(ServerLevel level, LivingEntity by, LivingEntity who, Vec3 way, float weight) {
        frame(who, weight * 0.55f);
        Vec3 flat = way.multiply(1, 0, 1);
        begin(level, by, who, flat.normalize(), speed(flat.length(), weight) * 0.85, 0, weight, weight < 1.5f ? 2 : 4, Goes.FEET);
        Statuses.apply(who, CombatStatus.BRACED, 8);
        slides(who, 0.91, HEELS);
    }

    private static void begin(ServerLevel level, LivingEntity by, LivingEntity who, Vec3 way, double fast, double up, float weight, int hang, Goes goes) {
        for (Flight f : List.copyOf(FLIGHTS)) if (f.who == who) drop(f);
        Motion.set(who, way.scale(fast).add(0, up, 0));
        BlackFlash.hold(level, by, who, hang);
        FLIGHTS.add(new Flight(who, by, way, fast, weight, level.getGameTime() + hang, goes));
    }

    /** Lets them keep {@code air} of their speed a tick in the air and {@code ground} on an ordinary floor: their own game does the moving. */
    private static void slides(LivingEntity who, double air, double ground) {
        double drag = (1 - air) / 0.09;
        mod(who, Attributes.AIR_DRAG_MODIFIER, DRAG, drag);
        mod(who, Attributes.FRICTION_MODIFIER, GRIP, Math.max(0, (1 - ground / air) / 0.4));
    }

    private static void mod(LivingEntity who, Holder<Attribute> what, Identifier id, double to) {
        var a = who.getAttribute(what);
        if (a == null) return;
        var is = a.getModifier(id);
        if (is != null && Math.abs(is.amount() - (to - 1)) < 1e-4) return;
        a.removeModifier(id);
        if (Math.abs(to - 1) > 1e-4) a.addTransientModifier(new AttributeModifier(id, to - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** That is the end of it, however it ended: they move like anybody again. */
    private static void drop(Flight f) {
        FLIGHTS.remove(f);
        mod(f.who, Attributes.AIR_DRAG_MODIFIER, DRAG, 1);
        mod(f.who, Attributes.FRICTION_MODIFIER, GRIP, 1);
        for (CombatStatus s : new CombatStatus[] {CombatStatus.FLUNG, CombatStatus.SKIDDING, CombatStatus.BRACED}) Statuses.remove(f.who, s);
    }

    /** Whether somebody is on their way through the air (tests). */
    public static boolean flying(LivingEntity who) {
        return FLIGHTS.stream().anyMatch(f -> f.who == who && f.goes == Goes.AIR);
    }

    /** On their back along the floor; on their feet along the floor (tests). */
    public static boolean skidding(LivingEntity who) {
        return FLIGHTS.stream().anyMatch(f -> f.who == who && f.goes == Goes.BACK);
    }

    public static boolean braced(LivingEntity who) {
        return FLIGHTS.stream().anyMatch(f -> f.who == who && f.goes == Goes.FEET);
    }

    /** Whether they are doing something about it: walking against it, or down low. */
    private static boolean brakes(Flight f) {
        if (!(f.who instanceof ServerPlayer p)) return false;
        var in = p.getLastClientInput();
        if (in.shift()) return true;
        double ahead = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0), left = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
        Vec3 face = Vec3.directionFromRotation(0, p.getYRot()), go = face.scale(ahead).add(new Vec3(face.z, 0, -face.x).scale(left));
        return go.lengthSqr() > 0.1 && go.normalize().dot(f.way) < -0.4;
    }

    private static void tick() {
        for (Flight f : List.copyOf(FLIGHTS)) {
            LivingEntity e = f.who;
            if (e.isRemoved() || !e.isAlive() || !(e.level() instanceof ServerLevel level)) {
                drop(f);
                continue;
            }
            long now = level.getGameTime(), t = now - f.off;
            Vec3 at = e.position(), step = at.subtract(f.was);
            f.was = at;
            if (t < 1) continue;
            var state = Combat.state(e);
            // (A dash is the way out of it.)
            if (t > LONGEST || step.lengthSqr() > 36 || e.isInWater() || state.has(CombatStatus.GRABBED) || state.isEvading()) {
                drop(f);
                continue;
            }
            double went = step.horizontalDistance();
            // (Something was in the way: that takes it, as hard as they were going.)
            if (t > 1 && f.fast > 0.35 && went < 0.4 * f.fast && blocked(level, e, f.way)) {
                slam(level, f);
                continue;
            }
            boolean brakes = f.goes == Goes.FEET && brakes(f);
            // (What a client tells of itself comes two at a time and then not at all: it isn't taken at its word at once.)
            f.fast = Math.max(went, f.fast * (f.goes == Goes.AIR ? 0.97 : f.goes == Goes.BACK ? SCRAPES : brakes ? BRAKES : HEELS));
            switch (f.goes) {
                case AIR -> {
                    Statuses.apply(e, CombatStatus.LAUNCHED, 6);
                    Statuses.apply(e, CombatStatus.FLUNG, 6);
                    f.up |= Math.abs(at.y - f.from) > 0.12;
                    if (e.onGround() && (f.up && t > 1 || t > 8)) down(level, f, at, now);
                }
                case BACK -> {
                    if (t > 2 && went < STOPPED && f.fast < STOPPED * 2) {
                        drop(f);
                        Statuses.apply(e, CombatStatus.KNOCKDOWN, Math.round(7 * f.weight));
                    } else lies(e);
                }
                case FEET -> {
                    slides(e, 0.91, brakes ? BRAKES : HEELS);
                    if (t > 2 && went < STOPPED && f.fast < STOPPED * 2) drop(f);
                    else Statuses.apply(e, CombatStatus.BRACED, 6);
                }
            }
        }
    }

    private static boolean blocked(ServerLevel level, LivingEntity e, Vec3 way) {
        return !level.noCollision(e, e.getBoundingBox().move(way.scale(0.45)).inflate(0, -0.2, 0));
    }

    private static void lies(LivingEntity e) {
        Statuses.apply(e, CombatStatus.KNOCKDOWN, 6);
        Statuses.apply(e, CombatStatus.SKIDDING, 6);
    }

    /** They come down: the first time that leaves a hole, and throws them on; the next time they stay down, and slide. */
    private static void down(ServerLevel level, Flight f, Vec3 at, long now) {
        LivingEntity e = f.who;
        if (f.downs++ == 0) {
            ground(level, e, at, f.way.scale(f.fast), f.weight);
            if (f.fast > 0.8) {
                f.fast *= 0.6;
                f.off = now;
                f.from = at.y;
                f.up = false;
                Motion.set(e, f.way.scale(f.fast).add(0, 0.2 + 0.03 * f.weight, 0));
                Statuses.apply(e, CombatStatus.LAUNCHED, 6);
                return;
            }
        }
        Statuses.remove(e, CombatStatus.FLUNG);
        Statuses.remove(e, CombatStatus.LAUNCHED);
        f.goes = Goes.BACK;
        f.off = now;
        lies(e);
    }

    /** What a wall does to somebody going that fast. */
    public static float power(double fast) {
        return (float) Math.clamp(fast * 0.8, 0.45, 2.2);
    }

    private static void slam(ServerLevel level, Flight f) {
        LivingEntity e = f.who;
        drop(f);
        float power = power(f.fast);
        if (f.fast < HARMLESS) {
            if (f.goes != Goes.FEET) Statuses.apply(e, CombatStatus.KNOCKDOWN, Math.round(7 * f.weight));
            return;
        }
        Statuses.remove(e, CombatStatus.LAUNCHED);
        frame(e, power * 0.8f);
        wall(level, e, e.getBoundingBox().getCenter().add(f.way.scale(0.7)), f.way, power);
        if (f.goes == Goes.FEET) {
            // (Their guard took the blow. It doesn't take the wall.)
            Combat.state(e).stopGuard();
            Statuses.apply(e, CombatStatus.HITSTUN, 8 + Math.round(6 * power));
            if (f.by instanceof FingerBearer b) e.hurtServer(level, ModDamageTypes.source(level, ModDamageTypes.MELEE, b, b), b.pulls(e, 1.2f * power));
        } else Statuses.apply(e, CombatStatus.KNOCKDOWN, 8 + Math.round(8 * power));
    }

    /** How much smaller the second hole is, a little further on; and how far over the floor the middle of the first is. */
    public static final double SKID = 0.72, RAISED = 0.42;

    /** The middle of that second one: they don't come down like a stone, they come in from the side. */
    public static Vec3 skids(Vec3 at, Vec3 way, float weight) {
        return at.add(way.scale(wide(weight) * 0.85)).add(0, wide(weight) * SKID * 0.5, 0);
    }

    public static double wide(float weight) {
        return weight < 0.9f ? 0.9 + 1.1 * weight : 1.35 + 0.6 * weight;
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
