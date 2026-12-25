package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.ShotSequence;
import dev.rick.jjk.client.camera.Shots;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Miwa's short cinematics, on her own screen only, and only once the server has resolved a hit (the
 * {@code miwa_rush_confirm} / {@code miwa_perfect_confirm} effects are sent from the connected HitResult, never from the
 * press):
 * <ul>
 *   <li>Batto Rush: from the first cut that connects, a side-on shot drifting round the target while she passes it;
 *       when the finisher connects, a low wide shot holds on the two of them through the hit-stop and the beat before
 *       the cuts open. If the finisher never connects, the shot ends where the rush broke off.</li>
 *   <li>A true Perfect Draw: a brief low side shot on the cut as it snaps (longer from the ultimate).</li>
 *   <li>The ultimate's slow Perfect Draw: her own face as the light runs along the blade and it catches in her eye, the point
 *       striking the ground, then the walk (low beside the dragging blade, over their shoulder, her face again), and wide
 *       for the wind-up.</li>
 *   <li>Another ultimate sent back: low on her as she stops it, then chasing the slash to its sender.</li>
 * </ul>
 * Short (under two seconds), eased within, never through a wall (Shots clips every frame), and it gives the view back at
 * once if she is hit (but not by the ultimate she is sending back, nor as she walks someone down), dies, or the target is gone. With Reduced Camera Motion there is no cinematic.
 */
public final class MiwaCamera {
    private static long since;
    private static double lengthMs;
    private static int targetId = -1;
    private static Vec3 anchor = Vec3.ZERO, side = new Vec3(1, 0, 0), along = new Vec3(0, 0, 1);
    @Nullable private static Vec3 lastTarget;
    @Nullable private static ShotSequence seq;
    /** Which cinematic is running: 0 none, 1 the rush's passes, 2 the rush's finisher, 3 the Perfect Draw, 4 the return, 5 the walk. */
    private static int kind;

    private MiwaCamera() {}

    /** The rush's first connected cut (finisher = false), or its connected finisher (true), at {@code at}. */
    static void rush(Vec3 at, boolean finisher) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null) return;
        if (finisher) {
            // Only as the end of a rush this screen is already framing (no cold start on the last beat).
            if (kind != 1) return;
            begin(at, mc);
            kind = 2;
            lengthMs = 900;
            seq = new ShotSequence()
                    .then(k -> Shots.place(target(), anchor.add(side.scale(4.2 + 0.4 * k)).add(0, -0.3 + 0.2 * k, 0).subtract(along.scale(1.2))), 350,
                            ShotSequence.Join.MOVE, 120)
                    .then(k -> Shots.place(target(), anchor.add(side.scale(4.6 + 1.2 * k)).add(0, -0.1 + 0.6 * k, 0).subtract(along.scale(1.2 + 0.8 * k))), 550,
                            ShotSequence.Join.MOVE, 160);
            restart();
            return;
        }
        if (kind != 0 || !mayFinish(mc, at)) return;
        begin(at, mc);
        kind = 1;
        lengthMs = 750;
        seq = new ShotSequence().then(k -> {
            double a = Math.atan2(side.x, side.z) + Math.toRadians(-25 + 58 * Shots.ease(k));
            return Shots.orbit(target(), 3.6 - 0.5 * k, 0.6, a);
        }, 750);
        restart();
    }

    /** A true Perfect Draw's cut snapping at {@code at}; from the ultimate it holds through the cuts that follow. */
    static void perfect(Vec3 at, boolean ultimate, double ms) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null || kind != 0 && kind != 5) return;
        // (From the ultimate it is one shot with the walk before it.)
        if (ultimate || kind == 5) CameraDirector.takeUltimateShot();
        else if (!mayFinish(mc, at)) return;
        begin(at, mc);
        kind = 3;
        if (ultimate) {
            // The line across the whole view first, from low down; then back and round as the rest land.
            lengthMs = Math.max(900, ms);
            seq = new ShotSequence()
                    .then(k -> Shots.place(target(), anchor.subtract(along.scale(3.6 + 0.3 * k)).add(side.scale(1.8)).add(0, -0.7, 0)), 260)
                    .then(k -> Shots.place(target(), anchor.subtract(along.scale(5.0 + 1.4 * k)).add(side.scale(2.6 - 1.2 * k)).add(0, 0.2 + 0.9 * k, 0)), lengthMs - 260,
                            ShotSequence.Join.MOVE, 160);
            restart();
            return;
        }
        lengthMs = 650;
        seq = new ShotSequence().then(k -> Shots.place(target(), anchor.add(side.scale(2.0 - 0.3 * k)).add(0, -0.5 + 0.2 * k, 0)
                .subtract(along.scale(3.4 + 0.6 * k))), 650);
        restart();
    }

    /**
     * Another ultimate stopped on her sword at {@code feet} and about to go back along {@code dir}: low in front of her
     * while she holds it, then behind it all the way to whoever sent it. She is rooted for the whole of it on the server.
     */
    static void returned(Vec3 feet, Vec3 dir) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null) return;
        LivingEntity sender = null;
        double best = 0.9;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive() || e.distanceTo(mc.player) > 60) continue;
            double dot = Shots.flatDir(feet, e.position()).dot(Shots.flatDir(Vec3.ZERO, dir));
            if (dot > best) {
                best = dot;
                sender = le;
            }
        }
        if (sender == null) return;
        CameraDirector.takeUltimateShot();
        anchor = feet.add(0, 1.1, 0);
        lastTarget = null;
        targetId = sender.getId();
        along = Shots.flatDir(feet, sender.position());
        side = Shots.perpendicular(along, 1);
        double far = Math.min(24, sender.position().distanceTo(feet));
        kind = 4;
        lengthMs = 1150;
        seq = new ShotSequence()
                .then(k -> Shots.place(anchor, anchor.add(along.scale(2.9 - 0.4 * k)).add(side.scale(1.5)).add(0, -0.75, 0)), 270)
                .then(k -> {
                    // From over her shoulder, chasing it, and pulled up short of them as it lands.
                    double run = Shots.ease(k) * Math.max(0, far - 7.5);
                    Vec3 from = Shots.clip(anchor, anchor.add(along.scale(run - 3.4)).add(side.scale(2.6)).add(0, 0.7 + 0.5 * k, 0));
                    return new Frame(from, target());
                }, 880);
        restart();
    }

    // ---- The walk (kind 5): each part is told by the server as it happens --------------------------------------------

    /** Locked on: in on her own face, over the raised blade, until her eyes fill the view. */
    static void stare(Vec3 reach) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraDirector.shots() || mc.player == null || mc.level == null) return;
        CameraDirector.takeUltimateShot();
        begin(mc.player.position().add(reach).add(0, 1, 0), mc);
        stalk(new ShotSequence()
                .then(k -> face(3.0 - 0.7 * Shots.ease(k), 0.9 - 0.25 * k, -0.35), 420)
                .then(k -> face(1.3 - 0.45 * Shots.ease(k), 0.3 - 0.22 * k, -0.05), 900), 1420);
    }

    /** The point let fall: low on the ground beside it. */
    static void drop() {
        if (kind != 5) return;
        stalk(new ShotSequence().then(k -> {
            Vec3 f = feet(), tip = f.subtract(along.scale(1.1)).add(side.scale(1.15)).add(0, 0.25, 0);
            return Shots.place(tip, tip.add(side.scale(1.5)).subtract(along.scale(1.1 - 0.2 * k)).add(0, 0.12, 0));
        }, 440), 560);
    }

    /** The walk, {@code ticks} long: beside the dragging point, over their shoulder, then her face coming on. */
    static void walk(float ticks) {
        if (kind != 5) return;
        double ms = Math.max(8, ticks) * 50;
        ShotSequence s = new ShotSequence();
        if (ms > 1100) {
            s.then(k -> {
                // Low behind the point, the line running back past the camera, whoever it is ahead of her.
                Vec3 f = feet();
                Vec3 from = f.subtract(along.scale(2.9 - 0.3 * k)).add(side.scale(1.75)).add(0, 0.34 + 0.1 * k, 0);
                return new Frame(Shots.clip(f.add(0, 0.8, 0), from), f.add(along.scale(1.6)).add(0, 0.85, 0));
            }, ms * 0.36);
            s.then(k -> {
                Vec3 t = target().add(0, 0.55, 0);
                Vec3 from = t.add(along.scale(1.5)).add(side.scale(1.05)).add(0, 0.3, 0);
                return new Frame(Shots.clip(t, from), feet().add(0, 1.3, 0));
            }, ms * 0.32);
        }
        s.then(k -> face(2.1 - 1.0 * Shots.ease(k), -0.5 + 0.35 * k, 0.12), ms > 1100 ? ms * 0.32 : ms);
        stalk(s, ms + 400);
    }

    /** In front of them: the two of them from the side as she winds it up. */
    static void wind() {
        if (kind != 5) return;
        stalk(new ShotSequence().then(k -> {
            Vec3 mid = feet().add(0, 1.15, 0).lerp(target(), 0.45);
            return Shots.place(mid, mid.subtract(side.scale(-3.6 + 0.5 * k)).subtract(along.scale(0.9)).add(0, -0.55, 0));
        }, 560), 700);
    }

    private static void stalk(ShotSequence s, double ms) {
        kind = 5;
        seq = s;
        lengthMs = ms;
        restart();
    }

    private static Vec3 feet() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? anchor : mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    /** Her face from {@code away} blocks in front of it, {@code up} above it and {@code aside} to her right. */
    private static Frame face(double away, double up, double aside) {
        Vec3 eyes = feet().add(0, 1.56, 0).add(along.scale(0.25));
        return Shots.place(eyes, eyes.add(along.scale(away)).add(side.scale(aside)).add(0, up * 0.5, 0));
    }

    /** Nobody else in the fight, and long enough since the last shot. */
    private static boolean mayFinish(Minecraft mc, Vec3 at) {
        LivingEntity t = nearestLiving(mc, at);
        return !CameraDirector.crowded(t == null ? -1 : t.getId()) && CameraDirector.takeShot();
    }

    private static void begin(Vec3 at, Minecraft mc) {
        anchor = at;
        lastTarget = null;
        LivingEntity t = nearestLiving(mc, at);
        targetId = t != null ? t.getId() : -1;
        along = Shots.flatDir(mc.player.position(), at);
        side = Shots.perpendicular(along, 1);
    }

    private static void restart() {
        since = FxClock.nanos();
    }

    @Nullable
    private static LivingEntity nearestLiving(Minecraft mc, Vec3 at) {
        LivingEntity best = null;
        double bd = 4.0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e == mc.player || !le.isAlive()) continue;
            double d = e.getBoundingBox().getCenter().distanceToSqr(at);
            if (d < bd) {
                bd = d;
                best = le;
            }
        }
        return best;
    }

    private static Vec3 target() {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(targetId);
        if (e != null && !e.isRemoved()) {
            lastTarget = e.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0, e.getBbHeight() * 0.55, 0);
        }
        return lastTarget != null ? lastTarget : anchor;
    }

    public static boolean active() {
        return since != 0 && CameraDirector.shots();
    }

    /** Ends it (its time is up, or it was interrupted: she was hit, died, or the target is gone). */
    public static void tick(Minecraft mc) {
        if (since == 0) return;
        double ms = (FxClock.nanos() - since) / 1e6;
        Entity t = mc.level == null ? null : mc.level.getEntity(targetId);
        boolean targetGone = targetId >= 0 && (t == null || t.isRemoved()) && kind != 2 && kind != 4;
        boolean hurt = mc.player != null && mc.player.hurtTime > 0 && ms > 60 && kind < 4;
        if (ms > lengthMs || mc.player == null || !mc.player.isAlive() || hurt || targetGone) stop();
    }

    public static void stop() {
        since = 0;
        kind = 0;
        seq = null;
    }

    /** {x, y, z, yaw, pitch}, or null when not in use. */
    @Nullable
    public static double[] apply(Vec3 vanillaPos, float vanillaYaw, float vanillaPitch) {
        if (!active() || seq == null) return null;
        Frame f = seq.at((FxClock.nanos() - since) / 1e6);
        return f == null ? null : f.array();
    }

    /** Tests: which cinematic is running (0 none). */
    public static int running() {
        return since == 0 ? 0 : kind;
    }
}
