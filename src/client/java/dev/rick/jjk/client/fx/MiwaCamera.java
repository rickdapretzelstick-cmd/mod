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
 * Miwa's two short cinematics, on her own screen only, and only once the server has resolved a hit (the
 * {@code miwa_rush_confirm} / {@code miwa_perfect_confirm} effects are sent from the connected HitResult, never from the
 * press):
 * <ul>
 *   <li>Batto Rush: from the first cut that connects, a side-on shot drifting round the target while she passes it;
 *       when the finisher connects, a low wide shot holds on the two of them through the hit-stop and the beat before
 *       the cuts open. If the finisher never connects, the shot ends where the rush broke off.</li>
 *   <li>A true Perfect Draw: a brief low side shot on the cut as it snaps.</li>
 * </ul>
 * Short (under two seconds), eased within, never through a wall (Shots clips every frame), and it gives the view back at
 * once if she is hit, dies, or the target is gone. With Reduced Camera Motion there is no cinematic.
 */
public final class MiwaCamera {
    private static long since;
    private static double lengthMs;
    private static int targetId = -1;
    private static Vec3 anchor = Vec3.ZERO, side = new Vec3(1, 0, 0), along = new Vec3(0, 0, 1);
    @Nullable private static Vec3 lastTarget;
    @Nullable private static ShotSequence seq;
    /** Which cinematic is running: 0 none, 1 the rush's passes, 2 the rush's finisher, 3 the Perfect Draw. */
    private static int kind;

    private MiwaCamera() {}

    /** The rush's first connected cut (finisher = false), or its connected finisher (true), at {@code at}. */
    static void rush(Vec3 at, boolean finisher) {
        Minecraft mc = Minecraft.getInstance();
        if (CameraDirector.reducedMotion() || mc.player == null || mc.level == null) return;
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
        if (kind != 0) return;
        begin(at, mc);
        kind = 1;
        lengthMs = 750;
        seq = new ShotSequence().then(k -> {
            double a = Math.atan2(side.x, side.z) + Math.toRadians(-25 + 70 * Shots.ease(k));
            return Shots.orbit(target(), 3.6 - 0.5 * k, 0.6, a);
        }, 750);
        restart();
    }

    /** A true Perfect Draw's cut snapping at {@code at}. */
    static void perfect(Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        if (CameraDirector.reducedMotion() || mc.player == null || mc.level == null || kind != 0) return;
        begin(at, mc);
        kind = 3;
        lengthMs = 650;
        seq = new ShotSequence().then(k -> Shots.place(target(), anchor.add(side.scale(3.0 + 0.5 * k)).add(0, -0.5 + 0.2 * k, 0)
                .subtract(along.scale(0.4 + 0.3 * k))), 650);
        restart();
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
        since = System.nanoTime();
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
        return since != 0 && !CameraDirector.reducedMotion();
    }

    /** Ends it (its time is up, or it was interrupted: she was hit, died, or the target is gone). */
    public static void tick(Minecraft mc) {
        if (since == 0) return;
        double ms = (System.nanoTime() - since) / 1e6;
        Entity t = mc.level == null ? null : mc.level.getEntity(targetId);
        boolean targetGone = targetId >= 0 && (t == null || t.isRemoved()) && kind != 2;
        boolean hurt = mc.player != null && mc.player.hurtTime > 0 && ms > 60;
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
        Frame f = seq.at((System.nanoTime() - since) / 1e6);
        return f == null ? null : f.array();
    }

    /** Tests: which cinematic is running (0 none). */
    public static int running() {
        return since == 0 ? 0 : kind;
    }
}
